/*
 * Capsule MUSIC
 * VIDEO resolver v2 — official-video matching in Capsule, stream extraction in
 * isolated NewPipeExtractor process.
 *
 * Public API intentionally stays compatible with the previous resolver so the
 * rest of MusicService does not inherit NewPipe types or YouTube extraction
 * details.
 * GPL-3.0
 */
package com.nikhil.yt.playback.video

import android.net.Uri
import android.os.Bundle
import android.os.DeadObjectException
import android.os.RemoteException
import com.nikhil.yt.App
import com.nikhil.yt.constants.CapsuleVideoQuality
import com.nikhil.yt.innertube.CapsuleVideoRequestGuard
import com.nikhil.yt.innertube.CapsuleVideoMetadataAdmission
import com.nikhil.yt.innertube.YouTubeMusicVideoLinkResolver
import com.nikhil.yt.innertube.video.CapsuleVideoDelivery
import com.nikhil.yt.playback.audio.CapsuleInnerTubeXPlayer
import android.os.SystemClock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.util.concurrent.Executors
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/** Video matches are only reusable for the same song metadata. A music
 * metadata refresh must never resurrect a pairing made for an old title. */
internal data class CapsuleVideoMatchIdentity(
    val title: String,
    val artists: List<String>,
    val durationSeconds: Int?,
    val artistBrowseIds: List<String> = emptyList(),
)

internal fun capsuleVideoMatchIdentity(
    title: String, artists: List<String>, durationSeconds: Int?,
    artistBrowseIds: List<String> = emptyList(),
): CapsuleVideoMatchIdentity = CapsuleVideoMatchIdentity(
    title = title.trim().lowercase().take(256),
    artists = artists.map { it.trim().lowercase().take(128) }
        .filter(String::isNotBlank).distinct().sorted().take(8),
    durationSeconds = durationSeconds?.takeIf { it > 0 },
    artistBrowseIds = artistBrowseIds.map(String::trim).filter(String::isNotBlank)
        .distinct().sorted().take(3),
)

/** A signed clip stream can be reused by several distinct MUSIC rows.
 * Rebind only its logical source; never mix track IDs in recovery callbacks.
 * Signed URLs, codecs, expiry and the verified clip ID remain identical.
 */
internal fun capsuleVideoBindSource(
    stream: YouTubeVideoResolver.ResolvedVideo,
    sourceMediaId: String,
): YouTubeVideoResolver.ResolvedVideo =
    if (stream.sourceMediaId == sourceMediaId) stream
    else stream.copy(sourceMediaId = sourceMediaId)

object YouTubeVideoResolver {
    private const val TAG = "CapsuleVideo"
    private const val CACHE_SAFETY_MS = 45_000L
    private val processSessionKey = UUID.randomUUID().toString()
    private val processPrewarmStarted = AtomicBoolean(false)
    private val primaryRouteHealth = CapsuleVideoPrimaryRouteHealth()
    private val remoteExecutor = Executors.newFixedThreadPool(2) { task ->
        Thread(task, "capsule-video-ipc").apply { isDaemon = true }
    }
    private val cancellationExecutor = Executors.newSingleThreadExecutor { task ->
        Thread(task, "capsule-video-cancel").apply { isDaemon = true }
    }

    data class StreamFormat(
        val itag: Int,
        val width: Int?,
        val height: Int?,
        val qualityLabel: String?,
        val quality: String = qualityLabel.orEmpty(),
    )

    data class ResolvedVideo(
        val sourceMediaId: String,
        val videoId: String,
        val videoStreamUrl: String,
        val videoFormat: StreamFormat,
        val audioStreamUrl: String? = null,
        val audioFormat: StreamFormat? = null,
        val expiresAtMs: Long,
        val backend: String = "newpipe",
        val delivery: CapsuleVideoDelivery = CapsuleVideoDelivery.PROGRESSIVE,
        val maxHeight: Int = 720,
    val dashManifest: String? = null,
    val userAgent: String? = null,
    val sabrSpec: com.nikhil.yt.innertube.video.CapsuleSabrVideoSpec? = null,
    val requestHeaders: Map<String, String> = emptyMap(),
    val durationMs: Long? = null,
    ) {
        override fun toString() = "ResolvedVideo(itag=${videoFormat.itag}, delivery=$delivery)"

        val streamUrl: String
            get() = videoStreamUrl

        val format: StreamFormat
            get() = videoFormat

        val isAdaptive: Boolean
            get() = !audioStreamUrl.isNullOrBlank() && audioFormat != null

        val qualityLabel: String
            get() =
                videoFormat.qualityLabel
                    ?: videoFormat.height?.let { "${it}p" }
                    ?: "VIDEO"
    }

    class VideoBackendException(
        val failure: CapsuleVideoFailure,
        message: String,
        cause: Throwable? = null,
    ) : IllegalStateException(message, cause)

    private val cache = VideoStreamCache<ResolvedVideo>(
        maxEntries = 64,
        currentContext = CapsuleInnerTubeXPlayer::sessionIdentity,
    ) {
        it.expiresAtMs > System.currentTimeMillis() + CACHE_SAFETY_MS &&
            !VideoRejectedLinks.isRejected(it.videoStreamUrl) &&
            it.audioStreamUrl?.let(VideoRejectedLinks::isRejected) != true
    }

    /*
     * One extraction at a time is deliberate. It prevents queue skips, UI
     * recompositions and Media3 recovery from creating a burst of parallel
     * YouTube extraction requests. Cache hits never take this lock.
     */
    private val resolveMutex = Mutex()

    /**
     * Initiate only the isolated VIDEO process while the foreground MUSIC
     * search runs. Previously its cold Binder/process startup happened
     * serially AFTER the clip match. This also initializes the existing parser
     * locally; no YouTube request, media prefetch or second extractor.
     */
    private fun startProcessWarmup() {
        if (!processPrewarmStarted.compareAndSet(false, true)) return
        remoteExecutor.execute {
            runCatching {
                val context = App.instance.applicationContext
                callVideoExtractor(
                    context.contentResolver,
                    Uri.parse("content://${context.packageName}.capsule.video.extractor"),
                    CapsuleVideoIpc.METHOD_PREPARE,
                    null,
                    Bundle().apply {
                        putString(CapsuleVideoIpc.EXTRA_REQUEST_ID, UUID.randomUUID().toString())
                    },
                )
            }.onFailure { failure ->
                processPrewarmStarted.set(false)
                Timber.tag(TAG).d("VIDEO process prewarm deferred (%s)", failure.javaClass.simpleName)
            }
        }
    }

    private val songResolves = CapsuleVideoSingleFlight<Result<ResolvedVideo>>()
    // MUSIC media IDs and official clip IDs often differ. A successful match
    // remains useful even when its signed stream URL later expires.
    private data class MatchedClip(
        val videoId: String,
        val identity: CapsuleVideoMatchIdentity,
    )
    private val matchedClips = object : LinkedHashMap<String, MatchedClip>(64, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<String, MatchedClip>,
        ): Boolean = size > 64
    }

    @Volatile
    private var initialized = false

    // Terminal transport failure must evict metadata even when there is no retry slot.
    internal fun retireLocalStream(videoId: String) {
        cache.invalidate(videoId)
        CapsuleWebVideoExtractor.invalidateCachedInventory()
    }

    fun invalidate(videoId: String) {
        CapsuleWebVideoExtractor.invalidateCachedInventory()
        val id = videoId.trim()
        if (id.isBlank()) return
        cache.invalidate(id)
        // Evict the short-lived NewPipe metadata inventory as well.
        // A rejected signed CDN URL cannot be replayed on the next attempt.
        // This is VIDEO-only; no network call or AUDIO state change.
        cancellationExecutor.execute {
            runCatching {
                val context = App.instance.applicationContext
                callVideoExtractor(
                    context.contentResolver,
                    Uri.parse("content://${context.packageName}.capsule.video.extractor"),
                    CapsuleVideoIpc.METHOD_INVALIDATE,
                    null,
                    Bundle().apply {
                        putString(CapsuleVideoIpc.EXTRA_REQUEST_ID, UUID.randomUUID().toString())
                        putString(CapsuleVideoIpc.EXTRA_VIDEO_ID, id)
                    },
                )
            }
        }
    }

    fun peekResolved(videoId: String): ResolvedVideo? {
        ensureInitialized()
        return cache.latest(videoId.trim())
    }

    suspend fun resolveForSong(
        sourceMediaId: String,
        title: String,
        artists: List<String>,
        durationSeconds: Int?,
        quality: CapsuleVideoQuality,
        originalVideo: Boolean = false,
        artistBrowseIds: List<String> = emptyList(),
    ): Result<ResolvedVideo> {
        ensureInitialized()
        val canonicalId = sourceMediaId.trim()
        if (canonicalId.isBlank()) {
            return Result.failure(IllegalArgumentException("Missing YouTube Music track id"))
        }

        val identity = capsuleVideoMatchIdentity(title, artists, durationSeconds, artistBrowseIds)
        val knownClipId = if (originalVideo) canonicalId
            else synchronized(matchedClips) {
                matchedClips[canonicalId]?.takeIf { it.identity == identity }?.videoId
            }
        // This requires neither another MUSIC search nor another player request.
        knownClipId?.let { id ->
            cache[cacheKey(id, quality, muxedOnly = false)]?.let {
                return Result.success(capsuleVideoBindSource(it, canonicalId))
            }
        }
        // A verified server challenge must prevent a *new* metadata search.
        // Previously the guard was checked only after the song->clip lookup.
        if (CapsuleVideoRequestGuard.isBlocked()) {
            return Result.failure(CapsuleVideoRequestGuard.RequestBlockedException(
                "YouTube VIDEO requests paused for ${CapsuleVideoRequestGuard.remainingBackoffMs() / 1000L}s"
            ))
        }
        // Only a real clip lookup has a useful parallel window. An already
        // known exact clip skips this warmup and goes straight to extraction.
        if (!originalVideo && knownClipId == null) startProcessWarmup()
        val requestKey = "${cache.generation()}:$canonicalId:${quality.name}:${if (originalVideo) "original" else "matched"}:$identity"
        return songResolves.run(requestKey) {
            val result =
                try {
                    withTimeoutOrNull(CapsuleVideoIpc.SONG_TIMEOUT_MS) {
                        val startedAt = SystemClock.elapsedRealtime()
                        val admission = CapsuleVideoMetadataAdmission()
                        // An explicitly selected video/podcast already has the
                        // canonical YouTube video id. Avoid searching for another
                        // clip (two requests and possible wrong match).
                        val videoId =
                            if (originalVideo) {
                                canonicalId
                            } else if (knownClipId != null) {
                                knownClipId
                            } else {
                                YouTubeMusicVideoLinkResolver
                                    .resolve(
                                        sourceMediaId = canonicalId,
                                        title = title,
                                        artists = artists,
                                        durationSeconds = durationSeconds,
                                        artistBrowseIds = artistBrowseIds,
                                        beforeMetadataRequest = admission::beforeRequest,
                                    )
                                    .getOrThrow()
                                    .videoId
                            }
                        // A verified song-to-clip match survives a transient stream
                        // failure; the next attempt need not repeat the MUSIC search.
                        synchronized(matchedClips) {
                            matchedClips[canonicalId] = MatchedClip(videoId, identity)
                        }
                        val matchedAt = SystemClock.elapsedRealtime()
                        Timber.tag(TAG).i("VIDEO timing match id=%s clip=%s ms=%s", canonicalId, videoId, matchedAt - startedAt)

                        val resolved =
                            resolveExact(
                                sourceMediaId = canonicalId,
                                videoId = videoId,
                                quality = quality,
                                muxedOnly = false,
                                beforeMetadataRequest = admission::beforeRequest,
                            )
                        Timber.tag(TAG).i("VIDEO timing extract clip=%s ms=%s backend=%s delivery=%s", videoId,
                            SystemClock.elapsedRealtime() - matchedAt, resolved.backend, resolved.delivery)
                        CapsuleVideoRequestGuard.noteSuccess()
                        synchronized(matchedClips) {
                            matchedClips[canonicalId] = MatchedClip(videoId, identity)
                        }
                        Result.success(resolved)
                    } ?: Result.failure(VideoBackendException(CapsuleVideoFailure.NETWORK, "VIDEO extraction timed out"))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (throwable: Throwable) {
                    Result.failure(throwable)
                }

            result
        }
    }

    /**
     * Safe fallback used by the existing ResolvingDataSource when a prepared
     * VIDEO URL expired. It explicitly asks the backend for one muxed stream;
     * adaptive merging is never initiated from inside DataSource.open().
     */
    suspend fun resolveMuxed(
        videoId: String,
        quality: CapsuleVideoQuality,
    ): Result<ResolvedVideo> = try {
        ensureInitialized()
        val id = videoId.trim()
        require(id.isNotBlank()) { "Missing linked YouTube video id" }
        Result.success(resolveExact(
            sourceMediaId = id,
            videoId = id,
            quality = quality,
            muxedOnly = true,
        ))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Result.failure(failure)
    }

    private suspend fun resolveExact(
        sourceMediaId: String,
        videoId: String,
        quality: CapsuleVideoQuality,
        muxedOnly: Boolean,
        failedBackend: String? = null,
        refresh: Boolean = false,
        freshWebOnly: Boolean = false,
        beforeMetadataRequest: suspend () -> Unit = CapsuleVideoRequestGuard::beforeMetadataRequest,
    ): ResolvedVideo {
        val key = cacheKey(videoId, quality, muxedOnly)
        if (!refresh) cache[key]?.let { return capsuleVideoBindSource(it, sourceMediaId) }

        if (CapsuleVideoRequestGuard.isBlocked()) {
            throw CapsuleVideoRequestGuard.RequestBlockedException(
                "YouTube VIDEO paused for ${CapsuleVideoRequestGuard.remainingBackoffMs() / 1000L}s",
            )
        }

        val queueStartNs = System.nanoTime()
        return resolveMutex.withLock {
            val waitMs = (System.nanoTime() - queueStartNs).coerceAtLeast(0L) / 1_000_000L
            if (waitMs >= 300L) Timber.tag(TAG).i(
                "VIDEO resolve queue clip=%s waitMs=%d", videoId, waitMs,
            )
            if (!refresh) cache[key]?.let { return@withLock capsuleVideoBindSource(it, sourceMediaId) }
            val generation = cache.generation()
            val admissionStartNs = System.nanoTime()
            beforeMetadataRequest()
            val admissionWaitMs = (System.nanoTime() - admissionStartNs).coerceAtLeast(0L) / 1_000_000L
            if (admissionWaitMs >= 300L) Timber.tag(TAG).i(
                "VIDEO metadata admission clip=%s waitMs=%d", videoId, admissionWaitMs,
            )
            // Use the already installed, independently scoped WEB extractor as the
            // normal route. Keep the parser process as a bounded technical fallback.
            // Access denial and rate-limit exceptions must propagate, not rotate clients.
            suspend fun webCandidate(): CapsuleResolvedVideo? {
                var finished = false
                val budgetMs = primaryRouteHealth.primaryBudgetMs(
                    CapsuleInnerTubeXPlayer.sessionIdentity(), quality.maxHeight,
                )
                val candidate = withTimeoutOrNull(budgetMs) {
                    CapsuleWebVideoResolver.resolve(videoId, quality).also { finished = true }
                }
                if (candidate != null && candidate.delivery != CapsuleVideoDelivery.SABR) primaryRouteHealth.onWebResolved()
                else if (finished) primaryRouteHealth.onWebCompleted()
                else primaryRouteHealth.onWebDeadline(videoId)
                return candidate?.takeUnless { it.delivery == CapsuleVideoDelivery.SABR }
            }
            val preferWeb = !muxedOnly && primaryRouteHealth.shouldTryWeb(CapsuleInnerTubeXPlayer.sessionIdentity())
            val remote = if (freshWebOnly) {
                webCandidate() ?: throw java.io.IOException("VIDEO web returned no compatible stream")
            } else {
                val primary = if (preferWeb) webCandidate() else null
                primary ?: run {
                    if (CapsuleVideoRequestGuard.isBlocked()) {
                        throw CapsuleVideoRequestGuard.RequestBlockedException("VIDEO cooldown active")
                    }
                    Timber.tag(TAG).i("VIDEO using isolated parser clip=%s", videoId)
                    callRemoteExtractor(videoId, quality, muxedOnly, failedBackend, refresh, generation)
                }
            }
            if (remote.delivery == CapsuleVideoDelivery.SABR) {
                throw java.io.IOException("VIDEO SABR is not enabled for direct playback")
            }
            val resolved = remote.toResolved(sourceMediaId)
            if (VideoRejectedLinks.isRejected(resolved.videoStreamUrl) ||
                resolved.audioStreamUrl?.let(VideoRejectedLinks::isRejected) == true
            ) throw java.io.IOException("VIDEO resolver returned a previously refused link")
            if (!cache.put(videoId, key, resolved, generation)) {
                throw java.io.IOException("Video session changed during extraction")
            }
            resolved
        }
    }

    private suspend fun callRemoteExtractor(
        videoId: String,
        quality: CapsuleVideoQuality,
        muxedOnly: Boolean,
        failedBackend: String? = null,
        refresh: Boolean = false,
        generation: Long,
    ): CapsuleResolvedVideo = withContext(Dispatchers.IO) {
        val context = App.instance.applicationContext
        val authority = "${context.packageName}.capsule.video.extractor"
        val uri = Uri.parse("content://$authority")
        val requestId = UUID.randomUUID().toString()
        val guardEpoch = CapsuleVideoRequestGuard.resetEpoch()
        val extras =
            Bundle().apply {
                putString(CapsuleVideoIpc.EXTRA_REQUEST_ID, requestId)
                putString(CapsuleVideoIpc.EXTRA_SESSION_KEY, "$processSessionKey:$guardEpoch")
                putString(CapsuleVideoIpc.EXTRA_INVENTORY_SCOPE, "$processSessionKey:$generation")
                putString(CapsuleVideoIpc.EXTRA_VIDEO_ID, videoId)
                putString(CapsuleVideoIpc.EXTRA_QUALITY, CapsuleVideoIpc.qualityToWire(quality))
                putBoolean(CapsuleVideoIpc.EXTRA_MUXED_ONLY, muxedOnly)
                putString(CapsuleVideoIpc.EXTRA_FAILED_BACKEND, failedBackend)
                putBoolean(CapsuleVideoIpc.EXTRA_REFRESH, refresh)
            }

        val bundle =
            try {
                withTimeoutOrNull(CapsuleVideoIpc.REQUEST_TIMEOUT_MS) {
                    cancellableRemoteCall(
                        executor = remoteExecutor,
                        cancellationExecutor = cancellationExecutor,
                        call = { callVideoExtractor(context.contentResolver, uri, CapsuleVideoIpc.METHOD_RESOLVE, null, extras) },
                        cancel = { callVideoExtractor(context.contentResolver, uri, CapsuleVideoIpc.METHOD_CANCEL, null, extras) },
                    )
                } ?: throw VideoBackendException(CapsuleVideoFailure.NETWORK, "VIDEO extraction timed out")
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: VideoBackendException) {
                throw failure
            } catch (dead: DeadObjectException) {
                CapsuleVideoProcessDiagnostics.reportRecentCrash(context)
                throw VideoBackendException(
                    CapsuleVideoFailure.REMOTE_PROCESS_DIED,
                    "VIDEO extractor process stopped unexpectedly",
                    dead,
                )
            } catch (remote: RemoteException) {
                CapsuleVideoProcessDiagnostics.reportRecentCrash(context)
                throw VideoBackendException(
                    CapsuleVideoFailure.REMOTE_PROCESS_DIED,
                    "VIDEO extractor IPC failed",
                    remote,
                )
            } catch (throwable: Throwable) {
                throw VideoBackendException(
                    CapsuleVideoFailure.REMOTE_PROCESS_DIED,
                    throwable.message ?: "VIDEO extractor unavailable",
                    throwable,
                )
            }

        Timber.tag(TAG).i("VIDEO timing routes clip=%s %s", videoId,
            bundle.getString(CapsuleVideoIpc.EXTRA_ROUTE_TIMINGS).orEmpty())
        if (!bundle.getBoolean(CapsuleVideoIpc.EXTRA_SUCCESS, false)) {
            val failure =
                runCatching {
                    CapsuleVideoFailure.valueOf(
                        bundle.getString(CapsuleVideoIpc.EXTRA_FAILURE).orEmpty(),
                    )
                }.getOrDefault(CapsuleVideoFailure.UNKNOWN)
            val message =
                bundle.getString(CapsuleVideoIpc.EXTRA_MESSAGE)
                    ?.takeIf { it.isNotBlank() }
                    ?: "VIDEO extraction failed"

            when (failure) {
                // The anonymous roster has per-route bot quarantine. It cannot
                // prohibit the independent token-backed Web route for 30 minutes.
                CapsuleVideoFailure.RATE_LIMITED -> CapsuleVideoRequestGuard.noteBlockedAfterAllAttempts(failure.name.lowercase(), guardEpoch)

                else -> Unit
            }

            throw VideoBackendException(failure, message)
        }

        CapsuleVideoIpc.resolvedFromBundle(bundle, videoId)
            ?: throw VideoBackendException(CapsuleVideoFailure.EXTRACTOR, "Unsupported VIDEO extractor response")
    }

    private fun CapsuleResolvedVideo.toResolved(sourceMediaId: String): ResolvedVideo {
        val videoFormat =
            StreamFormat(
                itag = videoItag,
                width = width.takeIf { it > 0 },
                height = height.takeIf { it > 0 },
                qualityLabel = qualityLabel,
            )
        val audioFormat =
            if (adaptive) {
                StreamFormat(
                    itag = audioItag,
                    width = null,
                    height = null,
                    qualityLabel = null,
                )
            } else {
                null
            }

        return ResolvedVideo(
            sourceMediaId = sourceMediaId,
            videoId = videoId,
            videoStreamUrl = videoUrl,
            videoFormat = videoFormat,
            audioStreamUrl = audioUrl,
            audioFormat = audioFormat,
            expiresAtMs = expiresAtMs,
            backend = backend,
            delivery = delivery,
            maxHeight = maxHeight,
            dashManifest = dashManifest,
            userAgent = userAgent,
            sabrSpec = sabrSpec,
            requestHeaders = requestHeaders,
            durationMs = durationMs,
        )
    }

    /** Recovery resolves the already matched clip; it never searches again. */
    suspend fun recover(
        failed: ResolvedVideo, quality: CapsuleVideoQuality, muxedOnly: Boolean,
        refreshWebFirst: Boolean = false,
    ): Result<ResolvedVideo> = try {
        // Invalidate in the very same remote request that resolves again.
        // An asynchronous invalidate could otherwise erase the new inventory.
        cache.invalidate(failed.videoId)
        CapsuleWebVideoExtractor.invalidateCachedInventory()
        Result.success(resolveExact(
            failed.sourceMediaId, failed.videoId, quality, muxedOnly,
            failedBackend = if (refreshWebFirst || !muxedOnly) null else failed.backend,
            refresh = true,
            freshWebOnly = refreshWebFirst,
        ))
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        Result.failure(failure)
    }

    private fun cacheKey(
        videoId: String,
        quality: CapsuleVideoQuality,
        muxedOnly: Boolean,
    ): String = "$videoId:${quality.name}:${if (muxedOnly) "muxed" else "preferred"}"

    private fun ensureInitialized() {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            runCatching {
                CapsuleVideoGuardStore.initialize(App.instance.applicationContext)
            }.onFailure {
                Timber.tag(TAG).w(it, "Could not restore VIDEO request guard")
            }
            initialized = true
        }
    }
}
