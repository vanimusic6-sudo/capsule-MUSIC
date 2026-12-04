/*
 * Velune - by Nikhil
 * Nikhil
 * Licensed Under GPL-3.0
 */

package com.nikhil.yt.playback

import android.content.Context
import android.net.ConnectivityManager
import androidx.core.content.getSystemService
import androidx.media3.common.C
import androidx.media3.database.DatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DefaultDownloadIndex
import androidx.media3.exoplayer.offline.DownloaderFactory
import com.nikhil.yt.playback.audio.CapsuleAudioRequestInterceptor
import com.nikhil.yt.playback.audio.AudioCacheIdentity
import com.nikhil.yt.playback.audio.AudioAccessGate
import com.nikhil.yt.playback.audio.AudioAccessStopReason
import com.nikhil.yt.playback.audio.audioAccessStopOrNull
import com.nikhil.yt.playback.audio.AudioCdnHostHealth
import com.nikhil.yt.playback.audio.createDownloadAudioTransport
import com.nikhil.yt.playback.audio.AudioDownloadUrlPolicy
import com.nikhil.yt.playback.audio.isRecoverableOfflineCdnFailure
import com.nikhil.yt.playback.audio.AudioPlaybackContext
import com.nikhil.yt.playback.audio.ResolvingAudioDownloader
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadNotificationHelper
import com.nikhil.yt.playback.audio.AudioDownloadClientPolicy
import com.nikhil.yt.playback.audio.CapsuleInnerTubeXPlayer
import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import java.io.IOException
import com.nikhil.yt.constants.AudioStreamPolicy
import com.nikhil.yt.db.MusicDatabase
import com.nikhil.yt.db.entities.FormatEntity
import com.nikhil.yt.db.entities.SongEntity
import com.nikhil.yt.models.MediaMetadata
import com.nikhil.yt.di.DownloadCache
import com.nikhil.yt.di.PlayerCache
import com.nikhil.yt.innertube.YouTube
import com.nikhil.yt.playback.audio.CapsuleAudioEngine
import com.nikhil.yt.playback.audio.AudioCdnRedirectInterceptor
import com.nikhil.yt.playback.audio.CapsulePlaybackSafety
import com.nikhil.yt.utils.StreamClientUtils
import com.nikhil.yt.utils.dataStore
import com.nikhil.yt.playback.audio.effectiveAudioQuality
import kotlinx.coroutines.flow.first
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.time.LocalDateTime
import java.util.concurrent.atomic.AtomicInteger
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A genuine timed-out /player request can briefly fail at a bad network edge.
 * Never repeat an HTTP refusal, bot-check, explicit cancellation, or client
 * entitlement failure. Media3 owns the retry after the transfer releases its slot.
 */
internal fun isDownloadResolveTimeout(failure: Throwable): Boolean {
    val chain = generateSequence(failure as Throwable?) { it.cause }.take(8).toList()
    if (chain.any { it is CancellationException || it is InvalidResponseCodeException }) return false
    return chain.any {
        it is java.net.SocketTimeoutException ||
            it.javaClass.simpleName.endsWith("PlayerRequestTimeoutException")
    }
}

private val explicit429 = Regex("""(?:^429$|\b(?:http(?:/\d(?:\.\d)?)?|status(?: code)?|response code)[:=\s]+429\b)""")

internal fun isLikelyDownloadThrottleSignal(exception: Throwable): Boolean {
    val chain = generateSequence(exception as Throwable?) { it.cause }.take(8).toList()
    // Prefer the real HTTP response over misleading text. A signed URL or
    // range such as "4291024" is NOT a 429 response and must never pause the
    // rest of the download queue; a 403 may instead require account access.
    val responses = chain.filterIsInstance<InvalidResponseCodeException>()
    if (responses.isNotEmpty()) return responses.any { it.responseCode == 429 }
    val text = chain.mapNotNull { it.message }.joinToString(" ").lowercase()
    return explicit429.containsMatchIn(text) ||
        "rate limit" in text || "too many requests" in text || "quota exceeded" in text
}

/** One fresh signed URL after a network or account session switch, then fail
 * safely rather than retrying indefinitely on a flapping connection. */
internal fun canRetryDownloadAfterContextChange(attempt: Int, maxAttempts: Int): Boolean =
    attempt >= 0 && maxAttempts > 0 && attempt + 1 < maxAttempts

/**
 * Ignore stale completion callbacks after the same media ID was removed,
 * restarted or replaced while its Room write was queued on Dispatchers.IO.
 */
internal fun downloadMetadataCompletionIsCurrent(current: Download?, completed: Download): Boolean =
    completed.state == Download.STATE_COMPLETED &&
        current?.state == Download.STATE_COMPLETED &&
        current.updateTimeMs == completed.updateTimeMs &&
        current.request.id == completed.request.id

/** One DownloadManager and one queue per app process and download index. */
@Singleton
class DownloadUtil
@Inject
constructor(
    @ApplicationContext private val context: Context,
    val database: MusicDatabase,
    val databaseProvider: DatabaseProvider,
    @DownloadCache val downloadCache: Cache,
    @PlayerCache val playerCache: Cache,
) {
    private val scope = CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)
    private val artworkRepairs = kotlinx.coroutines.channels.Channel<String>(MAX_PENDING_ARTWORK_REPAIRS)
    private val artworkRepairIds = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val connectivityManager = context.getSystemService<ConnectivityManager>()!!
    private suspend fun playbackContext() = AudioPlaybackContext(
        context.dataStore.data.first().effectiveAudioQuality(), AudioStreamPolicy.VISIONOS, connectivityManager.isActiveNetworkMetered,
        clientOrder = AudioDownloadClientPolicy.orderForSession(YouTube.authState.hasLoginCookie),
    )

    // Download pressure protection. This reacts to transport failures without
    // cycling YouTube client identities or bypassing an explicit challenge.
    @Volatile private var cooldownUntilMs = 0L
    private val consecutiveThrottleSignals = AtomicInteger(0)
    // Dedicated download-only entries. Never consume the player's URLs, clients or tokens.
    // A short pause for a manual request should resume the same signed file without another /player.
    private val resumeUrls = com.nikhil.yt.playback.audio.PlaybackDataCache(
        capacity = 8, nowMs = android.os.SystemClock::elapsedRealtime,
    )
    // The offline CDN's health does not belong to the player. It is scoped
    // to this singleton manager and reset when the phone changes networks.
    private val downloadCdnHealth = AudioCdnHostHealth()
    private var downloadNetworkIdentity: Long? = null

    private fun refreshDownloadNetworkHealth() {
        val current = connectivityManager.activeNetwork?.networkHandle
        synchronized(downloadCdnHealth) {
            if (current != downloadNetworkIdentity) {
                downloadCdnHealth.forget()
                downloadNetworkIdentity = current
            }
        }
    }

    private val mediaOkHttpClient: OkHttpClient by lazy {
        OkHttpClient
            .Builder()
            .retryOnConnectionFailure(false)
            .connectTimeout(10, java.util.concurrent.TimeUnit.SECONDS)
            .readTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
            .addInterceptor(CapsuleAudioRequestInterceptor(guardStreams = true))
            .followRedirects(false)
            .followSslRedirects(false)
            .addNetworkInterceptor { chain ->
                AudioDownloadUrlPolicy.requireYouTubeMedia(chain.request().url.toString())
                chain.proceed(chain.request())
            }
            .addInterceptor { chain ->
                chain.proceed(StreamClientUtils.withFallbackHeaders(chain.request()))
            }
            // Server-directed hops use the same credential policy as playback.
            // Offline transfers keep redirect history local to this HTTP call.
            .addInterceptor { chain -> AudioCdnRedirectInterceptor().intercept(chain) }
            .build()
    }

    val downloads = MutableStateFlow<Map<String, Download>>(emptyMap())
    @Volatile private var initialIndexLoaded = false
    private val removedWhileLoading = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private fun downloadAdmissionClosed() =
        CapsulePlaybackSafety.remainingBlockMs() > 0L ||
            com.nikhil.yt.playback.audio.AudioAccessGate.discipline.globalRemainingMs() > 0L ||
            CapsuleAudioEngine.downloadCooldownRemainingMs() > 0L ||
            cooldownUntilMs > System.currentTimeMillis()

    private suspend fun awaitDownloadResolveWindow(mediaId: String) {
        // An explicitly queued download may wait out an existing temporary
        // access stop. Never clear the stop or send requests during it.
        AudioAccessGate.discipline.stopFor(mediaId)?.let { stop ->
            if (stop.reason == AudioAccessStopReason.ACCESS_DENIED || stop.remainingMs <= 0L) throw stop
            timber.log.Timber.tag("AudioDownload").i(
                "download-wait id=%s reason=%s remainingMs=%d", mediaId, stop.reason, stop.remainingMs,
            )
        }
        // Do not convert a valid 10-minute server 429 cooldown into a permanent
        // Media3 download failure after 30 seconds. The suspended download owns
        // its cancellation; no resolver mutex is held across the wait.
        awaitDownloadCooldownWindow(
            nowMs = System::currentTimeMillis,
            globalRemainingMs = {
                val stop = AudioAccessGate.discipline.stopFor(mediaId)
                if (stop != null && (stop.reason == AudioAccessStopReason.ACCESS_DENIED || stop.remainingMs <= 0L)) throw stop
                maxOf(CapsulePlaybackSafety.remainingBlockMs(), stop?.remainingMs ?: 0L)
            },
            downloadRemainingMs = CapsuleAudioEngine::downloadCooldownRemainingMs,
            localCooldownUntilMs = { cooldownUntilMs },
            sliceMs = DOWNLOAD_WAIT_SLICE_MS,
        )
    }

    private suspend fun resolveDownloadPlayback(
        mediaId: String,
    ): CapsuleAudioEngine.PlaybackData {
        repeat(MAX_DOWNLOAD_RESOLVE_ATTEMPTS) { attempt ->
            AudioAccessGate.check(mediaId)
            if (downloadAdmissionClosed()) throw IOException("Download admission closed while queued")
            refreshDownloadNetworkHealth()
            val selection = playbackContext()
            // A signed URL is tied to a YouTube account/visitor as well as
            // network and quality. Do not reuse it after login/logout or account
            // switching, even if the connection and audio settings are unchanged.
            val resumeContext = Triple(
                selection, connectivityManager.activeNetwork, CapsuleInnerTubeXPlayer.sessionIdentity(),
            )
            resumeUrls.getForPlayback(mediaId, maxPrefetchedAgeMs = 60_000L, context = resumeContext)
                ?.let { return it }
            val result =
                CapsuleAudioEngine.resolveDownload(
                    videoId = mediaId,
                    audioQuality = selection.quality,
                    connectivityManager = connectivityManager,
                )

            // Preserve an explicit server stop even when a network/account
            // handoff happens during the same request. A new context is not
            // permission to retry a refusal or rate limit.
            result.exceptionOrNull()?.let { failure ->
                if (com.nikhil.yt.playback.audio.audioAccessStopFrom(failure) != null ||
                    downloadAdmissionClosed() ||
                    generateSequence(failure) { it.cause }.take(12).any {
                        it is InvalidResponseCodeException && it.responseCode in setOf(401, 403, 429)
                    }
                ) throw failure
            }
            com.nikhil.yt.playback.audio.AudioAccessGate.check(mediaId)
            if (selection != playbackContext() ||
                resumeContext.second != connectivityManager.activeNetwork ||
                resumeContext.third != CapsuleInnerTubeXPlayer.sessionIdentity()
            ) {
                // A VPN/Wi-Fi/account handoff is neither a bad track nor a
                // broken YouTube client. Discard the stale signed URL and try
                // once with the new account/network snapshot. Never reuse the
                // old response, and never mark its client as faulty.
                resumeUrls.remove(mediaId)
                if (canRetryDownloadAfterContextChange(attempt, MAX_DOWNLOAD_RESOLVE_ATTEMPTS)) {
                    timber.log.Timber.tag("AudioDownload").i(
                        "download-context-changed id=%s; retrying with current session", mediaId,
                    )
                    return@repeat
                }
                throw java.io.IOException("Playback context changed repeatedly during download resolve")
            }

            result.getOrNull()?.let { playbackData ->
                AudioDownloadUrlPolicy.requireYouTubeMedia(playbackData.streamUrl)
                if (resumeUrls.isRejected(mediaId, playbackData.streamUrl)) {
                    throw IOException("Download resolver returned a retired media link")
                }
                storeDownloadMetadata(mediaId, playbackData)
                if (resumeContext.second == connectivityManager.activeNetwork) {
                    resumeUrls.put(mediaId, playbackData, context = resumeContext)
                }
                return playbackData
            }

            val failure =
                result.exceptionOrNull()
                    ?: java.io.IOException("Download audio resolve failed without an exception")

            if (downloadAdmissionClosed()) {
                // Unwind the slot first. Admission on the next Media3 attempt waits outside it.
                throw IOException("Download admission closed during resolution", failure)
            }
            if (isDownloadResolveTimeout(failure)) {
                throw IOException("Audio download resolution timed out", failure)
            }
            throw failure
        }
        throw IOException("Download resolve retry budget exhausted")
    }

    private val downloaderFactory = DownloaderFactory { request ->
            ResolvingAudioDownloader(
                mediaId = request.id,
                cache = downloadCache,
                createCachedDownloader = {
                    com.nikhil.yt.playback.audio.createCachedAudioDownloader(request.id, playerCache, downloadCache)
                },
                // An offline audio transfer must finish independently of artwork
                // networking. The completed-state listener queues cover repair.
                saveArtwork = {},
                resolve = { resolveDownloadPlayback(request.id) },
                awaitAdmission = { awaitDownloadResolveWindow(request.id) },
                recover = { playback, failure ->
                    val status = generateSequence(failure as Throwable?) { it.cause }
                        .take(12).filterIsInstance<InvalidResponseCodeException>()
                        .firstOrNull()?.responseCode
                    when {
                        status == 401 || status == 403 -> {
                            resumeUrls.reject(request.id, playback.streamUrl)
                            // Raw access refusals are route/link failures,
                            // not evidence of a permanently unavailable song.
                            false
                        }
                        status == 410 -> {
                            // Quarantine a refused source for this download alone;
                            // retrying its same signed CDN link wastes the recovery budget.
                            resumeUrls.reject(request.id, playback.streamUrl)
                            timber.log.Timber.tag("AudioDownload").w(
                                "download-recover id=%s reason=cdn-refused code=%d client=%s",
                                request.id, status, playback.streamClient ?: "unknown",
                            )
                            true
                        }
                        status == 429 -> {
                            CapsuleAudioEngine.markRateLimitedFailure()
                            false // Respect global cooldown, never rotate identities.
                        }
                        isRecoverableOfflineCdnFailure(failure) -> {
                            // Even a typed HOST_COOLDOWN/slow-read verdict with
                            // no nested IOException needs a fresh URL. It is a
                            // transport problem, not an extractor-client ban.
                            // Reset/truncation likewise recovers without poisoning
                            // the user's configured audio clients.
                            resumeUrls.remove(request.id)
                            timber.log.Timber.tag("AudioDownload").w(
                                "download-recover id=%s reason=transport type=%s",
                                request.id, failure.javaClass.simpleName,
                            )
                            true
                        }
                        else -> false
                    }
                },
                dataSource = { playback ->
                    CacheDataSource.Factory().setCache(downloadCache)
                        .setUpstreamDataSourceFactory(
                            ResolvingDataSource.Factory(
                                CacheDataSource.Factory().setCache(playerCache)
                                    .setCacheWriteDataSinkFactory(null)
                                    .setUpstreamDataSourceFactory(DataSource.Factory {
                                        // Stop consuming download bandwidth between bounded reads
                                        // when the foreground player is buffering or just became
                                        // READY. Do not pause/cancel Media3 or re-resolve URLs.
                                        refreshDownloadNetworkHealth()
                                        createDownloadAudioTransport(
                                            upstream = OkHttpDataSource.Factory(
                                                mediaOkHttpClient.newBuilder().proxy(YouTube.streamProxy).build(),
                                            ).createDataSource(),
                                            health = downloadCdnHealth,
                                            advertisedChunkBytes = playback.rangeChunkSizeBytes,
                                            currentNetworkIdentity = {
                                                connectivityManager.activeNetwork?.networkHandle
                                            },
                                            retireIdleConnections = { mediaOkHttpClient.connectionPool.evictAll() },
                                        )
                                    })
                                    .setFlags(FLAG_IGNORE_CACHE_ON_ERROR),
                            ) { spec ->
                                com.nikhil.yt.playback.audio.AudioAccessGate.check(request.id)
                                spec.buildUpon().apply {
                                    val length = playback.format.contentLength
                                    if (spec.length == C.LENGTH_UNSET.toLong() && length != null && length > spec.position) {
                                        setLength(length - spec.position)
                                    }
                                }
                                    .setKey(AudioCacheIdentity.key(request.id, playback))
                                    .setHttpRequestHeaders(spec.httpRequestHeaders + playback.streamHeaders)
                                    .build()
                            },
                        )
                },
            )
    }

    private fun storeDownloadMetadata(mediaId: String, playbackData: CapsuleAudioEngine.PlaybackData) {
        val format = playbackData.format

        with(database) {
            upsert(
                FormatEntity(
                    id = mediaId,
                    itag = format.itag,
                    mimeType = format.mimeType.substringBefore(';'),
                    codecs =
                        format.mimeType
                            .substringAfter("codecs=", "")
                            .removeSurrounding("\""),
                    bitrate = format.bitrate,
                    sampleRate = format.audioSampleRate,
                    contentLength = format.contentLength ?: C.LENGTH_UNSET.toLong(),
                    loudnessDb = playbackData.audioConfig?.loudnessDb ?: format.loudnessDb,
                    perceptualLoudnessDb =
                        playbackData.audioConfig?.perceptualLoudnessDb
                            ?: format.perceptualLoudnessDb,
                    playbackUrl = playbackData.playbackTracking?.videostatsPlaybackUrl?.baseUrl,
                ),
            )

            val existingRow = getSongByIdBlocking(mediaId)
            val existing = existingRow?.song

            val updatedSong =
                if (existing != null) {
                    existing
                } else {
                    SongEntity(
                        id = mediaId,
                        title = playbackData.videoDetails?.title ?: "Unknown",
                        duration = playbackData.videoDetails?.lengthSeconds?.toIntOrNull() ?: 0,
                        thumbnailUrl =
                            playbackData.videoDetails
                                ?.thumbnail
                                ?.thumbnails
                                ?.lastOrNull()
                                ?.url,
                    )
                }

            upsert(updatedSong)
            if (existingRow?.artists.isNullOrEmpty()) {
                playbackData.videoDetails?.author?.takeIf { it.isNotBlank() }?.let { author ->
                    mergeSongArtistCredits(mediaId, listOf(MediaMetadata.Artist(
                        id = playbackData.videoDetails.channelId,
                        name = author,
                    )))
                }
            }
        }

    }

    val downloadNotificationHelper =
        DownloadNotificationHelper(context, ExoDownloadService.CHANNEL_ID)

    private val downloadIndex = DefaultDownloadIndex(databaseProvider)

    val downloadManager: DownloadManager =
        DownloadManager(
            context,
            downloadIndex,
            downloaderFactory,
        ).apply {
            maxParallelDownloads = MAX_PARALLEL_DOWNLOADS
            // One retry without byte progress. The standard downloader resets this count
            // when more bytes arrive, allowing long transfers to resume after real outages.
            minRetryCount = 1
            addListener(
                object : DownloadManager.Listener {
                    override fun onDownloadRemoved(downloadManager: DownloadManager, download: Download) {
                        resumeUrls.remove(download.request.id)
                        scope.launch { DownloadedArtwork.remove(context, download.request.id) }
                        CapsuleAudioEngine.clearDownloadClientFailures(download.request.id)
                        if (!initialIndexLoaded) removedWhileLoading.add(download.request.id)
                        downloads.update { it - download.request.id }
                        // DownloadManager.Listener runs on its app looper. A Room
                        // disk transaction here blocks playback/UI callbacks.
                        scope.launch {
                            if (downloads.value[download.request.id]?.state == Download.STATE_COMPLETED) return@launch
                            database.query {
                                getSongByIdBlocking(download.request.id)?.song?.let { song ->
                                    if (downloads.value[download.request.id]?.state != Download.STATE_COMPLETED) {
                                        update(song.copy(dateDownload = null))
                                    }
                                }
                            }
                        }
                    }

                    override fun onDownloadChanged(
                        downloadManager: DownloadManager,
                        download: Download,
                        finalException: Exception?,
                    ) {
                        timber.log.Timber.tag("AudioDownload").i(
                            "state id=%s state=%d stopReason=%d bytes=%d failureType=%s",
                            download.request.id, download.state, download.stopReason, download.bytesDownloaded,
                            finalException?.javaClass?.simpleName ?: "none",
                        )
                        if (download.state == Download.STATE_FAILED && finalException != null) {
                            finalException.audioAccessStopOrNull()?.let { stop ->
                                timber.log.Timber.tag("AudioDownload").w(
                                    "download-access-stop id=%s reason=%s remainingMs=%d",
                                    download.request.id, stop.reason, stop.remainingMs,
                                )
                            }
                            timber.log.Timber.tag("AudioDownload").w(
                                "failure id=%s kind=%s causeType=%s",
                                download.request.id,
                                PlaybackFailureClassifier.classify(finalException, !YouTube.authState.cookie.isNullOrBlank()),
                                finalException.cause?.javaClass?.simpleName ?: "none",
                            )
                        }
                        removedWhileLoading.remove(download.request.id)
                        if (download.state == Download.STATE_QUEUED &&
                            downloads.value[download.request.id]?.state == Download.STATE_FAILED) {
                            CapsuleAudioEngine.clearDownloadClientFailures(download.request.id)
                        }
                        if (download.state == Download.STATE_FAILED) {
                            resumeUrls.remove(download.request.id)
                            if (
                                finalException != null &&
                                CapsuleAudioEngine.isRateLimitedException(finalException)
                            ) {
                                CapsuleAudioEngine.markRateLimitedFailure()
                            }
                            registerThrottleSignal(finalException)
                        } else if (download.state == Download.STATE_COMPLETED) {
                            resumeUrls.remove(download.request.id)
                            clearThrottleSignal()
                        }

                        // Publish Media3's state before any asynchronous database
                        // work, so the write observes the same request revision.
                        downloads.update { map ->
                            map.toMutableMap().apply {
                                set(download.request.id, download)
                            }
                        }
                        if (download.state == Download.STATE_COMPLETED) {
                            // Never keep a successfully cached song at 99% because
                            // its thumbnail server is slow or temporarily unavailable.
                            repairArtwork(download.request.id)
                            scope.launch {
                                if (!downloadMetadataCompletionIsCurrent(
                                        downloads.value[download.request.id], download
                                    )) return@launch
                                database.query {
                                    if (!downloadMetadataCompletionIsCurrent(
                                            downloads.value[download.request.id], download
                                        )) return@query
                                    getSongByIdBlocking(download.request.id)?.song?.let { song ->
                                        update(song.copy(dateDownload = LocalDateTime.now()))
                                    }
                                }
                            }
                        }
                    }
                },
            )
        }

    private val downloadQueue = AudioDownloadQueue(downloadManager)

    init {
        scope.launch {
            for (mediaId in artworkRepairs) {
                try {
                    val network = connectivityManager.activeNetwork
                    if (downloads.value[mediaId]?.state == Download.STATE_COMPLETED && network != null &&
                        connectivityManager.getNetworkCapabilities(network)
                            ?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true) {
                        saveArtwork(mediaId)
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    // An inaccessible volume/failed Room read must not kill
                    // the only artwork-repair consumer for all other tracks.
                    timber.log.Timber.tag("DownloadArtwork").w(
                        "Repair skipped id=%s errorType=%s",
                        mediaId, error.javaClass.simpleName,
                    )
                } finally {
                    artworkRepairIds.remove(mediaId)
                }
            }
        }
        scope.launch {
            try {
                val result = mutableMapOf<String, Download>()
                val cursor = downloadIndex.getDownloads()
                cursor.use {
                    while (it.moveToNext()) {
                        result[it.download.request.id] = it.download
                    }
                }
                downloads.update { (result + it) - removedWhileLoading }
                initialIndexLoaded = true
                removedWhileLoading.clear()
                val network = connectivityManager.activeNetwork
                // A fresh launch must not sweep thousands of saved covers on mobile data.
                // Every new download already persists its artwork; this small batch
                // only repairs old library entries opportunistically on Wi-Fi.
                if (network != null && connectivityManager.getNetworkCapabilities(network)
                        ?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true &&
                    connectivityManager.getNetworkCapabilities(network)
                        ?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_NOT_METERED) == true) {
                    val completedIds = result.values.asSequence()
                        .filter { it.state == Download.STATE_COMPLETED }
                        .map { it.request.id }.sorted().toList()
                    if (completedIds.isNotEmpty()) {
                        // Rotate through old downloads across launches. The old
                        // take(6) permanently starved every cover after item six.
                        // Do not turn this into a bulk network job.
                        val prefs = context.getSharedPreferences("capsule-artwork-repair", Context.MODE_PRIVATE)
                        val start = prefs.getInt("cursor", 0).coerceAtLeast(0) % completedIds.size
                        val count = minOf(6, completedIds.size)
                        repeat(count) { offset ->
                            repairArtwork(completedIds[(start + offset) % completedIds.size])
                        }
                        prefs.edit().putInt("cursor", (start + count) % completedIds.size).apply()
                    }
                }
            } catch (error: CancellationException) {
                throw error
            }
        }
    }

    private suspend fun saveArtwork(mediaId: String) {
        try {
            val url = database.getSongByIdBlocking(mediaId)?.song?.thumbnailUrl
            if (url != null && !DownloadedArtwork.save(context, mediaId, url)) {
                timber.log.Timber.tag("DownloadArtwork").w("Cover unavailable; audio retained id=%s", mediaId)
            }
        } catch (cancelled: CancellationException) { throw cancelled
        } catch (error: Exception) {
            timber.log.Timber.tag("DownloadArtwork").w("Cover metadata unavailable type=%s", error.javaClass.simpleName)
        }
    }

    fun repairArtwork(mediaId: String) {
        if (artworkRepairIds.add(mediaId) && artworkRepairs.trySend(mediaId).isFailure) artworkRepairIds.remove(mediaId)
    }

    fun getDownload(songId: String): Flow<Download?> =
        downloads
            .map { it[songId] }
            .distinctUntilChanged()

    private fun registerThrottleSignal(exception: Throwable?) {
        // The Media3 terminal exception may be null and a /player timeout
        // only proves connectivity failure. Neither is a new rate-limit strike.
        // Shared global HTTP 429 safety gates are awaited independently above.
        if (exception == null || !isProbablyThrottleSignal(exception)) return
        val nextStrikeCount = consecutiveThrottleSignals.incrementAndGet()

        val cooldownMs =
            when {
                nextStrikeCount >= 4 -> LONG_COOLDOWN_MS
                nextStrikeCount >= 2 -> SHORT_COOLDOWN_MS
                else -> 0L
            }

        if (cooldownMs > 0) {
            cooldownUntilMs = maxOf(cooldownUntilMs, System.currentTimeMillis() + cooldownMs)
        }
    }

    private fun clearThrottleSignal() {
        consecutiveThrottleSignals.updateAndGet { strikes -> (strikes - 1).coerceAtLeast(0) }
    }

    private fun isProbablyThrottleSignal(exception: Throwable): Boolean =
        isLikelyDownloadThrottleSignal(exception)

    companion object {
        internal const val MAX_PARALLEL_DOWNLOADS = AudioDownloadSlots.LIMIT
        // Backpressure for user-triggered and migration repair bursts.
        // The queue is best-effort; a full queue keeps the audio and download intact.
        private const val MAX_PENDING_ARTWORK_REPAIRS = 64
        private const val SHORT_COOLDOWN_MS = 2_500L
        private const val LONG_COOLDOWN_MS = 8_000L
        private const val MAX_DOWNLOAD_RESOLVE_ATTEMPTS = 2
        private const val DOWNLOAD_WAIT_SLICE_MS = 2_000L
    }
}
