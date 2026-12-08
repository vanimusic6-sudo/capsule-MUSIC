/*
 * Velune - by Nikhil
 * Nikhil
 * Licensed Under GPL-3.0
 */



@file:Suppress("DEPRECATION", "UnsafeOptInUsageError")

package com.nikhil.yt.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.database.SQLException
import android.media.AudioManager
import android.media.audiofx.AudioEffect
import android.net.ConnectivityManager
import android.os.Binder
import android.os.Build
import android.os.PowerManager
import android.widget.Toast
import androidx.core.content.getSystemService
import androidx.core.net.toUri
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.Player.EVENT_POSITION_DISCONTINUITY
import androidx.media3.common.Player.EVENT_TIMELINE_CHANGED
import androidx.media3.common.Player.REPEAT_MODE_ALL
import androidx.media3.common.Player.REPEAT_MODE_OFF
import androidx.media3.common.Player.REPEAT_MODE_ONE
import androidx.media3.common.Player.STATE_IDLE
import androidx.media3.common.Timeline
import androidx.media3.common.Tracks
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import com.nikhil.yt.utils.httpFailureStatus
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.analytics.PlaybackStats
import androidx.media3.exoplayer.analytics.PlaybackStatsListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.exoplayer.drm.DrmSessionManagerProvider
import androidx.media3.exoplayer.upstream.LoadErrorHandlingPolicy
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.extractor.ExtractorsFactory
import androidx.media3.extractor.flac.FlacExtractor
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp3.Mp3Extractor
import androidx.media3.extractor.mp4.FragmentedMp4Extractor
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaController
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import com.nikhil.yt.App
import com.nikhil.yt.MainActivity
import com.nikhil.yt.R
import com.nikhil.yt.constants.AudioClientOrder
import com.nikhil.yt.constants.AudioClientOrderKey
import com.nikhil.yt.constants.ForceSabrAudioKey
import com.nikhil.yt.constants.ReleasePlaybackDefaults
import com.nikhil.yt.constants.AudioCrossfadeDurationKey
import com.nikhil.yt.constants.AudioNormalizationKey
import com.nikhil.yt.constants.AudioOffload
import com.nikhil.yt.constants.AudioQuality
import com.nikhil.yt.constants.AudioStreamPolicy
import com.nikhil.yt.constants.AudioStreamPolicyKey
import com.nikhil.yt.constants.CapsuleVideoQuality
import com.nikhil.yt.constants.CapsuleVideoQualityKey
import com.nikhil.yt.constants.AutoDownloadOnLikeKey
import com.nikhil.yt.constants.AutoLoadMoreKey
import com.nikhil.yt.constants.AutoSkipNextOnErrorKey
import com.nikhil.yt.constants.AutoStartOnBluetoothKey
import com.nikhil.yt.constants.DiscordTokenKey
import com.nikhil.yt.constants.EnableDiscordRPCKey
import com.nikhil.yt.constants.EqualizerBandLevelsMbKey
import com.nikhil.yt.constants.SoundStudioMixerKey
import com.nikhil.yt.constants.EqualizerMusicalBalanceKey
import com.nikhil.yt.constants.EqualizerEnabledKey
import com.nikhil.yt.constants.EqualizerSelectedProfileIdKey
import com.nikhil.yt.constants.HideExplicitKey
import com.nikhil.yt.constants.HistoryDuration
import com.nikhil.yt.constants.InnerTubeCookieKey
import com.nikhil.yt.constants.ListenBrainzEnabledKey
import com.nikhil.yt.constants.ListenBrainzTokenKey
import com.nikhil.yt.constants.MaxSongCacheSizeKey
import com.nikhil.yt.constants.MediaSessionConstants.CommandToggleLike
import com.nikhil.yt.constants.MediaSessionConstants.CommandToggleRepeatMode
import com.nikhil.yt.constants.MediaSessionConstants.CommandToggleShuffle
import com.nikhil.yt.constants.MediaSessionConstants.CommandToggleStartRadio
import com.nikhil.yt.constants.PauseListenHistoryKey
import com.nikhil.yt.constants.PauseOnDeviceMuteKey
import com.nikhil.yt.constants.PermanentShuffleKey
import com.nikhil.yt.constants.PersistentQueueKey
import com.nikhil.yt.constants.PlayerVolumeKey
import com.nikhil.yt.constants.RepeatModeKey
import com.nikhil.yt.constants.SkipSilenceKey
import com.nikhil.yt.constants.SponsorBlockAudioKey
import com.nikhil.yt.constants.SmartTrimmerKey
import com.nikhil.yt.constants.StopMusicOnTaskClearKey
import com.nikhil.yt.constants.TogetherClientIdKey
import com.nikhil.yt.constants.YtmSyncKey
import com.nikhil.yt.db.MusicDatabase
import com.nikhil.yt.db.entities.AlbumEntity
import com.nikhil.yt.db.entities.ArtistEntity
import com.nikhil.yt.db.entities.Event
import com.nikhil.yt.db.entities.FormatEntity
import com.nikhil.yt.db.entities.Song
import com.nikhil.yt.db.entities.SongEntity
import com.nikhil.yt.di.DownloadCache
import com.nikhil.yt.di.PlayerCache
import com.nikhil.yt.di.VideoCache
import com.nikhil.yt.extensions.SilentHandler
import com.nikhil.yt.extensions.collect
import com.nikhil.yt.extensions.collectLatest
import com.nikhil.yt.extensions.currentMetadata
import com.nikhil.yt.extensions.findNextMediaItemById
import com.nikhil.yt.extensions.mediaItems
import com.nikhil.yt.extensions.metadata
import com.nikhil.yt.extensions.CapsuleAudioOffloadAvailability
import com.nikhil.yt.extensions.currentAudioOffloadAvailability
import com.nikhil.yt.extensions.isAudioOffloadRequested
import com.nikhil.yt.extensions.setOffloadEnabled
import com.nikhil.yt.extensions.toMediaItem
import com.nikhil.yt.extensions.toEnum
import com.nikhil.yt.extensions.toPersistQueue
import com.nikhil.yt.extensions.toQueue
import com.nikhil.yt.innertube.CapsuleVideoRequestGuard
import com.nikhil.yt.innertube.YouTube
import com.nikhil.yt.innertube.models.WatchEndpoint
import com.nikhil.yt.together.TogetherSessionRuntime
import com.nikhil.yt.together.TogetherSessionController
import com.nikhil.yt.together.TogetherOnlineCredentials
import com.nikhil.yt.together.TogetherGuestControlCoordinator
import com.nikhil.yt.lyrics.LyricsPreloadManager
import com.nikhil.yt.models.PersistPlayerState
import com.nikhil.yt.models.PersistQueue
import com.nikhil.yt.models.persistableList
import com.nikhil.yt.models.toMediaMetadata
import com.nikhil.yt.playback.queues.EmptyQueue
import com.nikhil.yt.playback.queues.Queue
import com.nikhil.yt.playback.queues.YouTubeQueue
import com.nikhil.yt.playback.queues.filterExplicit
import com.nikhil.yt.playback.video.CAPSULE_VIDEO_CACHE_PREFIX
import com.nikhil.yt.playback.video.CAPSULE_VIDEO_SCHEME
import com.nikhil.yt.playback.video.CAPSULE_VIDEO_STREAM_CACHE_PREFIX
import com.nikhil.yt.playback.video.CapsulePlaybackMode
import com.nikhil.yt.playback.video.CapsuleVideoPhase
import com.nikhil.yt.playback.video.CapsuleVideoPlaybackState
import com.nikhil.yt.playback.video.capsuleClampSeek
import com.nikhil.yt.playback.video.capsuleClampDecoderSeek
import com.nikhil.yt.playback.video.capsuleKnownDuration
import com.nikhil.yt.playback.video.capsuleVideoSeekCompletes
import com.nikhil.yt.playback.video.hasStableVideoBlock
import com.nikhil.yt.playback.video.videoRequestAlreadyActive
import com.nikhil.yt.playback.video.CapsuleVideoChunkedDataSource
import com.nikhil.yt.playback.video.CAPSULE_VIDEO_WARMUP_BYTES
import com.nikhil.yt.playback.video.CAPSULE_VIDEO_AUDIO_WARMUP_BYTES
import com.nikhil.yt.playback.video.CapsuleVideoStreamInterceptor
import com.nikhil.yt.playback.video.CapsuleVideoGuardStore
import com.nikhil.yt.playback.video.CapsuleVideoCompanion
import com.nikhil.yt.playback.video.CapsuleVideoDirectMediaSourceFactory
import com.nikhil.yt.playback.video.YouTubeVideoResolver
import com.nikhil.yt.playback.video.CapsuleVideoResolveCoordinator
import com.nikhil.yt.playback.video.CapsuleVideoResolveRequest
import com.nikhil.yt.playback.video.capsuleVideoSourceArtists
import androidx.media3.session.CacheBitmapLoader
import com.nikhil.yt.utils.CoilBitmapLoader
import com.nikhil.yt.utils.NetworkConnectivityObserver
import com.nikhil.yt.utils.StreamClientUtils
import com.nikhil.yt.utils.SyncUtils
import com.nikhil.yt.utils.GlobalLog
import com.nikhil.yt.utils.networkFailureKind
import com.nikhil.yt.playback.audio.AudioCacheDataSource
import com.nikhil.yt.discovery.ExperimentalCatalog.EXPERIMENTAL_MEDIA_PREFIX
import com.nikhil.yt.constants.ExperimentalSourcesEnabledKey
import com.nikhil.yt.playback.audio.AudioChunkedDataSource
import com.nikhil.yt.playback.audio.sabrTransportFailureFor
import com.nikhil.yt.playback.audio.CapsuleSabrAudioDataSource
import com.nikhil.yt.playback.audio.CapsuleSabrAudioOpenContext
import com.nikhil.yt.playback.audio.CapsuleAudioTransportDataSource
import com.nikhil.yt.playback.audio.CAPSULE_AUDIO_SABR_SCHEME
import com.nikhil.yt.playback.audio.DownloadPlaybackCoexistence
import com.nikhil.yt.playback.audio.AudioCacheSource
import com.nikhil.yt.playback.audio.AudioNetworkDiagnosticDataSource
import com.nikhil.yt.playback.audio.AudioCdnConnectionDiagnosticInterceptor
import com.nikhil.yt.playback.audio.AudioCdnConnectionLedger
import com.nikhil.yt.playback.audio.AudioCdnRedirectTargets
import com.nikhil.yt.playback.audio.AudioCdnSessionStats
import com.nikhil.yt.playback.audio.AudioCdnHostHealth
import com.nikhil.yt.playback.audio.AudioCdnHostHealthDataSource
import com.nikhil.yt.playback.audio.audioCdnRefreshRequiredOrNull
import com.nikhil.yt.playback.audio.requiresFreshAudioUrlFor
import com.nikhil.yt.playback.audio.isRecoverableSignedAudio403
import com.nikhil.yt.playback.audio.isUnresponsiveCdnOpenFor
import com.nikhil.yt.playback.audio.AudioCdnRedirectInterceptor
import com.nikhil.yt.playback.audio.AudioCdnOpenContext
import com.nikhil.yt.playback.audio.AudioCdnOpenSource
import com.nikhil.yt.playback.audio.audioCdnInitialSettleDelayMs
import com.nikhil.yt.playback.audio.CapsuleAudioRequestInterceptor
import com.nikhil.yt.playback.audio.AudioCacheIdentity
import com.nikhil.yt.playback.audio.AudioFormatChangedException
import com.nikhil.yt.playback.audio.AudioStreamContract
import com.nikhil.yt.playback.audio.effectiveAudioQuality
import com.nikhil.yt.utils.PreferenceStore
import androidx.datastore.preferences.core.emptyPreferences
import com.nikhil.yt.playback.audio.AudioPlaybackContext
import com.nikhil.yt.playback.audio.AudioResolveCoordinator
import com.nikhil.yt.playback.audio.AudioResolvePriority
import com.nikhil.yt.playback.audio.awaitForegroundAudioResolve
import com.nikhil.yt.playback.audio.cancelledAudioLoad
import com.nikhil.yt.playback.audio.isExpectedAudioCdnInterruption
import com.nikhil.yt.playback.audio.CapsuleAudioEngine
import com.nikhil.yt.playback.audio.PlaybackDataCache
import com.nikhil.yt.playback.presence.DiscordPresenceOwner
import com.nikhil.yt.playback.presence.PlaybackPresenceCoordinator
import com.nikhil.yt.utils.dataStore
import com.nikhil.yt.utils.enumPreference
import com.nikhil.yt.utils.get
import com.nikhil.yt.utils.getAsync
import com.nikhil.yt.utils.getPresenceIntervalMillis
import com.nikhil.yt.utils.reportException
import com.nikhil.yt.utils.reportRecoverableException
import com.nikhil.yt.ui.widget.updateCapsuleWidgets
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Protocol
import timber.log.Timber
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.math.min
import kotlin.math.pow

internal const val YOUTUBE_LOUDNESS_REFERENCE_LUFS = -7.0
internal const val NORMALIZATION_TARGET_LUFS = -14.0
internal const val MIN_NORMALIZATION_GAIN_DB = -12.0
internal const val SIGNED_URL_CIPHER_REFRESH_THRESHOLD_MS = 3_000L

/** Normal socket-read allowance for an established audio response. Initial range
 * opens have a separate six-second header deadline in AudioCdnRedirectInterceptor;
 * once headers arrive, restore this allowance so slow body reads keep working. */
internal const val AUDIO_CDN_TIMEOUT_SECONDS = 10L

/**
 * How long an idle googlevideo connection is kept before this app drops it.
 *
 * Shorter than the server keeps it, which is the entire point. OkHttp's default is five minutes;
 * googlevideo's is about one. A capture caught both ends of that mismatch — two
 * ConnectionResetExceptions, on connections aged 61.1 s and 62.4 s, and nothing reset below that.
 * Holding a socket the far end has already closed does not save a handshake, it spends a failed
 * round trip discovering the socket is dead and then does the handshake anyway.
 *
 * Fifty seconds leaves ten of margin under the observed floor. The cost of being wrong in this
 * direction is one extra handshake; the cost of being wrong in the other is what the capture
 * shows, and it lands on exactly the resume-after-a-pause case that has been the complaint from
 * the start.
 */
internal const val AUDIO_CDN_IDLE_CONNECTION_SECONDS = 50L

/** How many idle googlevideo sockets are worth keeping. OkHttp's default; a track uses one. */
internal const val AUDIO_CDN_IDLE_CONNECTIONS = 5

/**
 * How long the loader has to wait for a stream URL before the wait is worth reporting.
 *
 * A quarter of a second, which is roughly where a delay before audio starts stops being
 * invisible. Below it the loader is simply picking up a URL that was already resolved, and a
 * capture carried four such lines in three seconds for a single track — 30, 14, 9 and 3
 * milliseconds — all at info and all labelled "blocked".
 */
internal const val LOADER_WAIT_WORTH_REPORTING_MS = 250L
internal const val SIGNED_URL_MAX_FRESH_RESOLVE_DELAY_MS = 3_000L

/**
 * A song's signed URL may be rejected once before its extraction client is blamed for it.
 *
 * One rejection means one bad URL on one CDN node. Two for the same song, each with a freshly
 * resolved URL, is the point where the client becomes the likelier explanation.
 */
internal const val SIGNED_URL_REJECTIONS_BEFORE_CLIENT_ROLLOVER = 2
internal const val AUDIO_PREFETCH_LEAD_TIME_MS = 45_000L
internal const val AUDIO_PREFETCH_MIN_CURRENT_PROGRESS_MS = 3_000L
internal const val AUDIO_PREFETCH_RECHECK_MS = 20_000L
// Only when a track is in the look-ahead window but its buffer is starving.
// Do not poll at display-frame cadence or preempt Media3's own network requests.
internal const val AUDIO_PREFETCH_BUFFER_RECHECK_MS = 5_000L
internal const val AUDIO_PREFETCH_PAUSED_RECHECK_MS = 30_000L
internal const val AUDIO_PREFETCHED_URL_MAX_AGE_MS = 60_000L

internal fun audioPrefetchWaitMs(
    durationMs: Long,
    positionMs: Long,
    isPlaying: Boolean,
    leadTimeMs: Long = AUDIO_PREFETCH_LEAD_TIME_MS,
    minimumCurrentProgressMs: Long = AUDIO_PREFETCH_MIN_CURRENT_PROGRESS_MS,
): Long {
    if (!isPlaying) return AUDIO_PREFETCH_PAUSED_RECHECK_MS

    val safePositionMs = positionMs.coerceAtLeast(0L)
    val untilPlaybackWarmMs =
        (minimumCurrentProgressMs - safePositionMs).coerceAtLeast(0L)
    val untilLeadWindowMs =
        if (durationMs > 0L && durationMs != C.TIME_UNSET) {
            (durationMs - safePositionMs - leadTimeMs).coerceAtLeast(0L)
        } else {
            0L
        }

    return maxOf(untilPlaybackWarmMs, untilLeadWindowMs)
}

/** A first rejection is answered as fast as a fresh link can be fetched, not after a backoff. */
internal const val FIRST_SIGNED_URL_REJECTION_DELAY_MS = 150L

/**
 * How long to wait before asking for another link after this one was refused.
 *
 * A refused link is cured by a different link, not by time, and three captures say so plainly:
 * every first rejection was answered by the very next resolve, on the same client and often the
 * same CDN host, seconds later. The server gives no reason for the refusal — the response body is
 * empty and the only header is its own name — and roughly one first open in ten is refused
 * whatever the item is. An official track was refused in the same capture in which fan uploads
 * played, so it is not about what is being fetched either.
 *
 * Waiting out the full backoff before re-resolving therefore bought nothing and cost the whole
 * delay: a four second silence, of which a second and a half was this. From the second rejection
 * onwards the backoff applies unchanged, so a link that is refused repeatedly still cannot turn
 * into a storm of requests.
 */
internal fun signedUrlRefreshDelayMs(
    httpStatusCode: Int?,
    budgetDelayMs: Long,
    rejectionCount: Int = SIGNED_URL_REJECTIONS_BEFORE_CLIENT_ROLLOVER,
): Long =
    if (httpStatusCode in setOf(403, 410) && rejectionCount <= 1) {
        minOf(FIRST_SIGNED_URL_REJECTION_DELAY_MS, budgetDelayMs)
    } else {
        budgetDelayMs
    }

internal fun shouldRefreshCipherConfigAfterSignedUrlRejection(
    httpStatusCode: Int?,
    budgetDelayMs: Long,
): Boolean =
    httpStatusCode in setOf(403, 410) &&
        budgetDelayMs >= SIGNED_URL_CIPHER_REFRESH_THRESHOLD_MS

/**
 * Whether this song's extraction client should be retired after its signed URL was rejected.
 *
 * False for the first rejection: it buys the same client a freshly resolved URL, which almost
 * always means a different CDN node. True from the second onwards, where the client has now failed
 * with two independently resolved URLs and is the likelier explanation.
 */
internal fun shouldRollOverClientAfterSignedUrlRejection(rejectionCount: Int): Boolean =
    rejectionCount >= SIGNED_URL_REJECTIONS_BEFORE_CLIENT_ROLLOVER

internal fun shouldRetryRejectedSignedUrl(
    httpStatusCode: Int?,
    budgetDelayMs: Long,
): Boolean =
    httpStatusCode !in setOf(403, 410) ||
        budgetDelayMs <= SIGNED_URL_MAX_FRESH_RESOLVE_DELAY_MS

/**
 * YouTube's legacy loudnessDb is an offset around a -7 LUFS reference, not a
 * measured loudness value. Prefer perceptual loudness when available, matching
 * Metrolist semantics. A raw 0 dB therefore represents about -7 LUFS.
 */
internal fun measuredLoudnessLufs(
    loudnessDb: Double?,
    perceptualLoudnessDb: Double?,
): Double? {
    perceptualLoudnessDb?.takeIf { it.isFinite() }?.let { return it }
    return loudnessDb
        ?.takeIf { it.isFinite() }
        ?.plus(YOUTUBE_LOUDNESS_REFERENCE_LUFS)
}

internal data class TrackLoudness(
    val loudnessDb: Double?,
    val perceptualLoudnessDb: Double?,
) {
    val preferredValue: Double?
        get() =
            perceptualLoudnessDb?.takeIf { it.isFinite() }
                ?: loudnessDb?.takeIf { it.isFinite() }
}

internal fun calculateNormalizationFactor(
    loudness: TrackLoudness?,
    maxSafeGainFactor: Float,
): Float {
    val measuredLufs =
        measuredLoudnessLufs(
            loudnessDb = loudness?.loudnessDb,
            perceptualLoudnessDb = loudness?.perceptualLoudnessDb,
        ) ?: return 1f

    // Balanced target follows Metrolist's normal music setting: -14 LUFS.
    // Keep the existing +3 dB boost ceiling and cap attenuation at -12 dB.
    val gainDb =
        (NORMALIZATION_TARGET_LUFS - measuredLufs)
            .coerceAtLeast(MIN_NORMALIZATION_GAIN_DB)
    val rawFactor = 10f.pow(gainDb.toFloat() / 20f)
    if (!rawFactor.isFinite() || rawFactor <= 0f) return 1f
    return if (rawFactor > 1f) min(rawFactor, maxSafeGainFactor) else rawFactor
}

internal fun shouldEnableAudioOffload(
    requested: Boolean,
    crossfadeDurationMs: Int,
): Boolean = requested && crossfadeDurationMs == 0

/** HIGHEST is a retired alias: InnerTubeX maps it to the same stream tier as HIGH. */
internal fun AudioQuality.normalizedPlaybackQuality(): AudioQuality =
    if (this == AudioQuality.HIGHEST) AudioQuality.HIGH else this

/**
 * A deterministic extractor miss is recoverable once with a clean same-policy
 * resolve. Keep this classification narrow: generic REMOTE_ERROR must not turn
 * into an automatic request loop.
 */
internal fun PlaybackException.isNoPlayableStreamFailure(): Boolean =
    generateSequence(this as Throwable?) { it?.cause }
        .take(8)
        .any { throwable ->
            val message = throwable?.message.orEmpty()
            throwable is com.nikhil.yt.playback.audio.AudioEntitlementException ||
                message.contains("No safe AUDIO client profile is currently available", ignoreCase = true) ||
                message.contains("No playable stream found for this track", ignoreCase = true) ||
                message.contains("InnerTubeX returned no playable AUDIO stream", ignoreCase = true)
        }

private const val VIDEO_PAUSED_COLLAPSE_MS = 10 * 60_000L
private const val VIDEO_SWITCH_SETTLE_MS = 450L

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@AndroidEntryPoint
class MusicService :
    MediaLibraryService(),
    Player.Listener,
    PlaybackStatsListener.Callback {
    @Inject
    lateinit var database: MusicDatabase

    @Inject
    lateinit var syncUtils: SyncUtils

    @Inject
    lateinit var mediaLibrarySessionCallback: MediaLibrarySessionCallback

    private lateinit var audioManager: AudioManager
    private val playbackFocusController by lazy(LazyThreadSafetyMode.NONE) {
        PlaybackFocusController(
            audioManager = audioManager,
            isPlayingProvider = { player.isPlaying },
            onDecision = { decision ->
                audioFocusVolumeFactor.value = decision.volumeFactor
                when (decision.playbackAction) {
                    PlaybackFocusPlaybackAction.NONE -> Unit
                    PlaybackFocusPlaybackAction.PAUSE -> if (player.isPlaying) pausePlaybackFor("audio-focus")
                    PlaybackFocusPlaybackAction.RESUME -> player.play()
                }
            },
        )
    }
    private var pauseOnDeviceMuteEnabled = false
    private var wasAutoPausedByDeviceMute = false
    private var autoStartOnBluetoothEnabled = false
    private var bluetoothReceiverRegistered = false

    private var scopeJob = SupervisorJob()
    private var scope = CoroutineScope(Dispatchers.Main + scopeJob)
    private var ioScope = CoroutineScope(Dispatchers.IO + scopeJob)
    private val sponsorBlock = AudioSponsorBlock()
    private val sponsorBlockPlaying = MutableStateFlow(false)
    private val _audioLyricsIntro = MutableStateFlow<AudioLyricsIntro?>(null)
    internal val audioLyricsIntro: kotlinx.coroutines.flow.StateFlow<AudioLyricsIntro?> = _audioLyricsIntro
    // System controllers keep this loader for the complete session lifetime. Never bind it to
    // a replaceable UI/service scope: one failed image must not cancel likes or future covers.
    private val sessionArtworkScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val sessionArtworkLoader by lazy(LazyThreadSafetyMode.NONE) {
        CacheBitmapLoader(CoilBitmapLoader(this, sessionArtworkScope))
    }
    private val songMutationMutex = Mutex()
    private val binder = MusicBinder()
    private val togetherShutdownGate = TogetherShutdownGate()
    private val playbackPositionGeneration = PlaybackPositionGeneration()
    // Media3's internal error/reset discontinuities are not user seeks.
    private val streamRetryIntentGeneration = PlaybackPositionGeneration()

    private lateinit var connectivityManager: ConnectivityManager
    lateinit var connectivityObserver: NetworkConnectivityObserver
    val waitingForNetworkConnection: MutableStateFlow<Boolean>
        get() = playbackRecoveryCoordinator.waitingForNetworkConnection
    private val isNetworkConnected = MutableStateFlow(false)

    @Volatile
    private var audioQuality = ReleasePlaybackDefaults.audioQuality

    @Volatile
    private var audioStreamPolicy = AudioStreamPolicy.VISIONOS

    @Volatile
    private var audioClientOrder: List<String> =
        AudioClientOrder.releaseDefaultOrder

    @Volatile
    private var forceSabrAudio = false
    private val capsuleVideoQuality by enumPreference(
        this,
        CapsuleVideoQualityKey,
        CapsuleVideoQuality.AUTO,
    )
    // Advisory network health affects new resolutions only; it never changes
    // the format identity of an already-open cache or the saved preference.
    private val weakRoute = WeakRoutePlaybackPolicy(android.os.SystemClock::elapsedRealtime)

    private fun playbackContext() = AudioPlaybackContext(
        quality = audioQuality.normalizedPlaybackQuality(),
        policy = audioStreamPolicy,
        metered = connectivityManager.isActiveNetworkMetered,
        clientOrder = audioClientOrder,
        forceSabr = forceSabrAudio,
    )
    // Signed media URLs belong to the extraction session and default route,
    // not only to the selected quality/client order. Keep this snapshot private:
    // the extraction session may contain credentials and must never be logged.
    private data class AudioResolutionContext(
        val selection: AudioPlaybackContext,
        val session: Any,
        val networkHandle: Long?,
        val streamProxy: java.net.Proxy?,
    ) {
        override fun toString(): String = "AudioResolutionContext(redacted)"
    }

    private fun audioResolutionContext() = AudioResolutionContext(
        selection = playbackContext(),
        session = com.nikhil.yt.playback.audio.CapsuleInnerTubeXPlayer.sessionIdentity(),
        networkHandle = connectivityManager.activeNetwork?.networkHandle,
        streamProxy = YouTube.streamProxy,
    )

    private val playbackUrlCache = PlaybackDataCache(currentContext = ::audioResolutionContext)
    private val audioResolveCoordinator =
        AudioResolveCoordinator<CapsuleAudioEngine.PlaybackData>(
            scopeProvider = { ioScope },
            // The shared resolver must obey the same unverified-URL lifetime as the actual
            // DataSource. Otherwise an expired rapid-skip URL can bypass getForPlayback()
            // through this cache fast path and be returned as a fresh successful resolve.
            cachedValue = { mediaId ->
                playbackUrlCache.getForPlayback(
                    mediaId = mediaId,
                    maxPrefetchedAgeMs = AUDIO_PREFETCHED_URL_MAX_AGE_MS,
                )
            },
        )

    /*
     * One resolve per track, shared by everyone who wants it.
     *
     * The ResolvingDataSource callback runs on ExoPlayer's loader thread, so
     * whatever it does there is time the next track cannot start buffering.
     * Rather than each caller starting its own chain, every resolve is owned by
     * the service scope and looked up here: the prefetch below starts it early,
     * and if the loader arrives before it finished, the loader simply awaits
     * the job that is already running instead of launching a second one.
     */
    private val audioResolveStability = PlaybackStabilityGate()

    /**
     * Final request gate for AUDIO CDN traffic.
     *
     * Resolver debounce alone is insufficient when prefetch has already cached PlaybackData:
     * ResolvingDataSource can return that URL immediately and the network upstream can open before
     * a later media-transition cancellation arrives. Blocking here means stale rapid-skip items are
     * rejected before OkHttp's upstream.open() and therefore before a request can reach YouTube.
     */
    private fun awaitAudioNetworkOpenPermit(dataSpec: androidx.media3.datasource.DataSpec) {
        val mediaId =
            dataSpec.key
                ?.let(AudioCacheIdentity::mediaId)
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: return

        com.nikhil.yt.playback.audio.AudioAccessGate.check(mediaId)
        try {
            runBlocking {
                suspend fun isRelevant(): Boolean =
                    withContext(Dispatchers.Main.immediate) {
                        isAudioLoaderSelectionRelevant(mediaId)
                    }

                audioResolveStability.awaitNetworkOpenStable(::isRelevant)

                val openContext = dataSpec.customData as? AudioCdnOpenContext
                val nowElapsedMs = android.os.SystemClock.elapsedRealtime()
                val ageMs =
                    openContext
                        ?.resolvedAtElapsedMs
                        ?.takeIf { it > 0L && nowElapsedMs >= it }
                        ?.let { nowElapsedMs - it }
                        ?: -1L
                // Only an intentional foreground PLAY may take the fast open.
                // Confirmed rapid-skip bursts retain the old cancellation window.
                val fastOpen = withContext(Dispatchers.Main.immediate) {
                    player.playWhenReady && !audioCdnSkipBurstPolicy.isBurst(mediaId)
                }
                val settleMs =
                    openContext?.let { context ->
                        audioCdnInitialSettleDelayMs(
                            nowElapsedMs = nowElapsedMs,
                            resolvedAtElapsedMs = context.resolvedAtElapsedMs,
                            fastForeground = fastOpen,
                        )
                    } ?: 0L

                if (GlobalLog.isEnabled && openContext != null) {
                    val queryNames = runCatching { dataSpec.uri.queryParameterNames }.getOrDefault(emptySet())
                    val headerNames = dataSpec.httpRequestHeaders.keys
                    Timber.tag("AudioCDN").d(
                        "cdn-open-gate id=%s source=%s ageMs=%d settleMs=%d client=%s pot=%s n=%s sig=%s " +
                            "expire=%s bakedRange=%s ua=%s origin=%s referer=%s",
                        mediaId,
                        openContext.source,
                        ageMs,
                        settleMs,
                        openContext.streamClient ?: "unknown",
                        "pot" in queryNames,
                        "n" in queryNames,
                        "sig" in queryNames || "signature" in queryNames || "lsig" in queryNames,
                        "expire" in queryNames,
                        // Declaring the bounded-range capability lets the library hand back a URL
                        // with the window already written into it. This app slices the stream
                        // itself and reuses one URL for every slice, so a baked window would cap
                        // playback at the first one. It has never appeared; this is where it would.
                        "range" in queryNames,
                        headerNames.any { it.equals("User-Agent", ignoreCase = true) },
                        headerNames.any { it.equals("Origin", ignoreCase = true) },
                        headerNames.any { it.equals("Referer", ignoreCase = true) },
                    )
                }

                if (settleMs > 0L) {
                    delay(settleMs)
                }

                // A confirmed burst of READY -> immediate next transitions can
                // create a run of cold HTTP/1.1 sockets. Pace ONLY fresh first
                // opens, never a mid-song segment or a normal queue transition.
                val skipBurstDelayMs = audioCdnSkipBurstPolicy.firstOpenDelayMs(
                    mediaId,
                    dataSpec.position,
                )
                if (skipBurstDelayMs > 0L) {
                    if (GlobalLog.isEnabled) {
                        Timber.tag("AudioCDN").i(
                            "cdn-skip-burst-gate id=%s position=%d delayMs=%d",
                            mediaId, dataSpec.position, skipBurstDelayMs,
                        )
                    }
                    delay(skipBurstDelayMs)
                }

                // After a small first slice, avoid immediately starting another
                // large request for a track the user is previewing. A short grace
                // lets Media3 publish READY from the just-delivered bytes; further
                // holding requires a healthy >=8 s buffer. Never hold a starving
                // buffer, a paused/abandoned item, or an already-playing selection.
                if (dataSpec.position > 0L &&
                    audioCdnSkipBurstPolicy.isBurst(mediaId)
                ) {
                    val holdStartedMs = android.os.SystemClock.elapsedRealtime()
                    while (true) {
                        val holdElapsedMs =
                            android.os.SystemClock.elapsedRealtime() - holdStartedMs
                        if (holdElapsedMs >= 1_400L) break
                        val hold = withContext(Dispatchers.Main.immediate) {
                            if (player.currentMediaItem?.mediaId != mediaId ||
                                !player.playWhenReady ||
                                player.currentPosition >= 1_200L
                            ) {
                                false
                            } else {
                                (player.playbackState == Player.STATE_READY &&
                                    AudioBufferStallPolicy.currentItemHeadroomMs(player.bufferedPosition, player.currentPosition) >= 8_000L) ||
                                    (holdElapsedMs < 250L &&
                                        player.playbackState == Player.STATE_BUFFERING)
                            }
                        }
                        if (!hold) break
                        delay(100L)
                    }
                }

                /*
                 * The last word before anything leaves the phone.
                 *
                 * This used to be asked only inside the settle window, so a link older than the
                 * settle was sent whatever had happened to the queue since. A capture of fast
                 * skipping showed what that costs: three songs opened a connection to googlevideo
                 * and never read a byte from it, because the listener had already moved on. Each
                 * one is a request that cannot produce audio, and requests that cannot produce
                 * audio still count towards the density that makes refusals twice as likely for
                 * the song actually playing.
                 */
                if (!isRelevant()) {
                    throw kotlinx.coroutines.CancellationException("Track no longer wanted before AUDIO CDN open")
                }
                if (openContext != null && playbackUrlCache.isRejected(mediaId, dataSpec.uri.toString())) {
                    throw com.nikhil.yt.playback.audio.AudioResolveLoadException(
                        java.io.IOException("Previously refused signed audio link"),
                    )
                }
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw InterruptedIOException("Stale AUDIO CDN open suppressed before request").apply {
                initCause(cancelled)
            }
        } catch (interrupted: InterruptedException) {
            throw InterruptedIOException("AUDIO CDN open interrupted before request").apply {
                initCause(interrupted)
            }
        }
    }

    /** Called on the application looper. Loader demand can precede currentMediaItem. */
    private fun audioResolvePriority(mediaId: String): AudioResolvePriority =
        CapsuleAudioEngine.effectiveResolvePriority(
            mediaId,
            if (mediaId == activeAudioSourceId()) AudioResolvePriority.PLAYBACK
            else AudioResolvePriority.PREFETCH,
        )

    private fun audioResolveJob(
        mediaId: String,
        loaderDemand: Boolean = false,
    ) =
        audioResolveCoordinator.resolve(mediaId, loaderDemand = loaderDemand) { policyGeneration ->
            audioResolveStability.awaitStable(
                requiredDelayMs = {
                    withContext(Dispatchers.Main.immediate) {
                        if (audioResolvePriority(mediaId) == AudioResolvePriority.PLAYBACK) {
                            PLAYBACK_RESOLVE_STABILITY_DELAY_MS
                        } else {
                            PREFETCH_RESOLVE_STABILITY_DELAY_MS
                        }
                    }
                },
            ) {
                withContext(Dispatchers.Main.immediate) {
                    if (loaderDemand || audioResolveCoordinator.hasLoaderDemand(mediaId)) isAudioLoaderSelectionRelevant(mediaId) else isAudioNetworkSelectionRelevant(mediaId)
                }
            }
            val priority = withContext(Dispatchers.Main.immediate) {
                audioResolvePriority(mediaId)
            }
            // Only the effective order for new resolutions changes. Keep persisted
            // preferences and already-playing signed URLs untouched while the app
            // prewarms Web BotGuard/extractor in the background.
            if (priority == AudioResolvePriority.PLAYBACK) {
                while (true) {
                    val waitMs = audioCdnSkipBurstPolicy.resolveDelayMs(mediaId)
                    if (waitMs <= 0L) break
                    Timber.tag(CAPSULE_RESOLVE_TAG).i("resolve burst spacing id=%s delayMs=%d", mediaId, waitMs)
                    delay(waitMs)
                    if (!withContext(Dispatchers.Main.immediate) { isAudioLoaderSelectionRelevant(mediaId) }) {
                        throw kotlinx.coroutines.CancellationException("Discarded paced AUDIO resolve")
                    }
                }
                audioCdnSkipBurstPolicy.onResolveStarted()
            }
            val resolutionContext = audioResolutionContext()
            val selection = resolutionContext.selection
            val effectiveClientOrder = selection.clientOrder
            val startedAt = System.currentTimeMillis()
            Timber.tag(CAPSULE_RESOLVE_TAG).i(
                "resolve start id=%s",
                mediaId,
            )
            CapsuleAudioEngine
                .resolvePlayback(
                    videoId = mediaId,
                    audioQuality = if (selection.forceSabr) selection.quality
                        else weakRoute.audioQuality(resolutionContext.networkHandle, selection.quality),
                    connectivityManager = connectivityManager,
                    streamPolicy = selection.policy,
                    clientOrder = effectiveClientOrder,
                    priority = priority,
                    forceSabr = selection.forceSabr,
                )
                .also { result ->
                    if (result.isSuccess && resolutionContext != audioResolutionContext()) {
                        Timber.tag(CAPSULE_RESOLVE_TAG).i("resolve-context-changed id=%s; discarding stale success", mediaId)
                        throw kotlinx.coroutines.CancellationException("Playback context changed")
                    }
                    // A /player request that was already on the wire when selection changed
                    // may still finish successfully. Do not publish its URL just because its
                    // id is again the queue's next item during rapid backwards scrubbing.
                    val relevantAfterResponse = withContext(Dispatchers.Main.immediate) {
                        if (loaderDemand || audioResolveCoordinator.hasLoaderDemand(mediaId)) isAudioLoaderSelectionRelevant(mediaId) else isAudioNetworkSelectionRelevant(mediaId)
                    }
                    if (!relevantAfterResponse) {
                        throw kotlinx.coroutines.CancellationException(
                            "AUDIO resolve completed for a discarded selection",
                        )
                    }
                    result.getOrNull()?.let {
                        cacheResolvedPlayback(
                            mediaId = mediaId,
                            playback = it,
                            generation = policyGeneration,
                            resolutionContext = resolutionContext,
                            priority = priority,
                        )
                    }
                    Timber.tag(CAPSULE_RESOLVE_TAG).i(
                        "resolve done id=%s ok=%s tookMs=%d authenticated=%s",
                        mediaId,
                        result.isSuccess,
                        System.currentTimeMillis() - startedAt,
                        isSignedIntoYouTube(),
                    )
                }
        }

    /*
     * Resolve what is coming next while the current track is still playing, so
     * the loader thread finds a ready URL instead of a network chain. This is
     * the part that actually keeps playback moving; the timeout further down is
     * only a floor for the cases prefetch cannot cover.
     */
    private fun upcomingAudioIds(): List<String> {
        // Media3's next index respects shuffle/repeat; index + 1 does not.
        val nextIndex = player.nextMediaItemIndex
        if (nextIndex == C.INDEX_UNSET) return emptyList()
        return listOfNotNull(
            player.getMediaItemAt(nextIndex).mediaId.trim().takeIf { it.isNotBlank() },
        )
    }

    /**
     * Next-in-queue is NOT the same as wanted now: when the user swipes backwards,
     * the just-discarded item becomes "upcoming" again. Never let that technical
     * queue membership authorize a /player or CDN open while the current item is
     * still BUFFERING. Real gapless look-ahead is permitted only after the selected
     * audio has demonstrably played for a few seconds.
     *
     * Called from the player looper (or within withContext(Main.immediate)).
     */
    private fun isUpcomingAudioNetworkEligible(mediaId: String): Boolean =
        mediaId in upcomingAudioIds() &&
            canResolveUpcomingAudioWhile(
                currentIsPlaying = player.isPlaying,
                currentPositionMs = player.currentPosition,
                currentIsVideo = isCurrentCapsuleVideoItem() || isCompanionVideoRequested(),
                currentBufferedAheadMs = AudioBufferStallPolicy.currentItemHeadroomMs(player.bufferedPosition, player.currentPosition),
                currentDurationMs = player.duration.takeIf { it > 0L && it != C.TIME_UNSET }
                    ?: player.currentMetadata?.duration?.takeIf { it > 0 }?.toLong()?.times(1_000L)
                    ?: C.TIME_UNSET,
            )

    private fun isAudioNetworkSelectionRelevant(mediaId: String): Boolean =
        mediaId == activeAudioSourceId() ||
            (!karaokeRouter.enabled() && isUpcomingAudioNetworkEligible(mediaId))

    // Media3 prepares the next period before currentMediaItem changes, including while paused.
    // Treating that real demand like optional prefetch caused 1–5 ms cancellation/retry loops.
    // Real Media3 demand may reach the second future period; speculative work stays one ahead.
    private fun audioLoaderUpcomingIds(): List<String> {
        val timeline = player.currentTimeline
        if (timeline.isEmpty) return emptyList()
        val first = player.nextMediaItemIndex
        if (first == C.INDEX_UNSET || first !in 0 until timeline.windowCount) return emptyList()
        val second = timeline.getNextWindowIndex(first, player.repeatMode, player.shuffleModeEnabled)
        return listOf(first, second).distinct().filter { it in 0 until player.mediaItemCount }
            .map { player.getMediaItemAt(it).mediaId }.filter { it.isNotBlank() }
    }

    private fun isAudioLoaderSelectionRelevant(mediaId: String): Boolean =
        isAudioLoaderSelectionRelevant(
            mediaId, activeAudioSourceId(), audioLoaderUpcomingIds().mapNotNull(karaokeRouter::selectedId), isCurrentCapsuleVideoItem(),
        )

    private fun prefetchUpcomingAudio() {
        // Strict SABR diagnosis should not concurrently prepare the next track:
        // background UMP sessions distort traffic and thermal measurements.
        if (forceSabrAudio || karaokeRouter.enabled()) {
            prefetchScheduleJob?.cancel()
            prefetchScheduleJob = null
            audioResolveCoordinator.invalidatePrefetches()
            return
        }
        // External discovery tracks use their own HTTPS MediaSource; never YouTube prefetch.
        if (player.currentMediaItem?.mediaId?.startsWith(EXPERIMENTAL_MEDIA_PREFIX) == true) {
            prefetchScheduleJob?.cancel()
            prefetchScheduleJob = null
            audioResolveCoordinator.cancelAll()
            return
        }
        val prefetchGeneration = audioResolveCoordinator.nextPrefetchGeneration()
        val upcoming = upcomingAudioIds()

        prefetchScheduleJob?.cancel()
        prefetchScheduleJob = null

        // Optional discovery must yield to VIDEO. Do not cancel Media3's real
        // next-period demand: its failure can propagate into the current audio.
        if (isCompanionVideoRequested()) {
            audioResolveCoordinator.cancelSpeculativeExcept(
                setOfNotNull(activeAudioSourceId()),
            )
            return
        }

        val relevantIds =
            buildSet {
                player.currentMediaItem
                    ?.mediaId
                    ?.trim()
                    ?.takeIf { it.isNotBlank() }
                    ?.let(::add)
                // Keep Media3's actual next-period demand alive while current playback
                // buffers or pauses. Optional prefetch still has its separate eligibility gate.
                upcoming.forEach { add(it) }
            }

        /*
         * Rapid skipping used to leave every abandoned prefetch alive. Each
         * one owns its own client fallback budget, so a short swipe burst
         * could keep contacting YouTube for tracks no longer near playback.
         * Keep only the current item and the one useful look-ahead item.
         */
        audioResolveCoordinator.cancelStaleExcept(relevantIds + audioLoaderUpcomingIds()).forEach { mediaId ->
            Timber.tag(CAPSULE_RESOLVE_TAG).i(
                "prefetch cancel stale id=%s",
                mediaId,
            )
        }

        Timber.tag(CAPSULE_RESOLVE_TAG).i(
            "prefetch queue ahead=%d ids=%s",
            upcoming.size,
            upcoming.joinToString(","),
        )

        val mediaId = upcoming.singleOrNull() ?: return
        prefetchScheduleJob =
            ioScope.launch {
                /*
                 * Resolve the next track just-in-time instead of immediately at
                 * the start of the current song. Besides keeping the signed URL
                 * young, requiring real current playback means background /player
                 * work never races the current track's first CDN open/first byte.
                 */
                while (isActive && audioResolveCoordinator.isPrefetchGenerationCurrent(prefetchGeneration)) {
                    val (waitMs, playingAtSample) =
                        withContext(Dispatchers.Main.immediate) {
                            val metadataDurationMs =
                                player.currentMetadata
                                    ?.duration
                                    ?.takeIf { it > 0 }
                                    ?.toLong()
                                    ?.times(1_000L)
                            val durationMs =
                                player.duration
                                    .takeIf { it > 0L && it != C.TIME_UNSET }
                                    ?: metadataDurationMs
                                    ?: C.TIME_UNSET
                            val isPlayingNow = player.isPlaying
                            val timeWaitMs = audioPrefetchWaitMs(
                                durationMs = durationMs,
                                positionMs = player.currentPosition,
                                isPlaying = isPlayingNow,
                            )
                            // A played position alone is not proof of buffer safety.
                            // Do not compete with a starving current CDN connection.
                            val safeWaitMs = if (timeWaitMs == 0L &&
                                !isUpcomingAudioNetworkEligible(mediaId)
                            ) AUDIO_PREFETCH_BUFFER_RECHECK_MS else timeWaitMs
                            safeWaitMs to isPlayingNow
                        }

                    if (waitMs <= 0L) break
                    delay(waitMs.coerceAtMost(
                        if (playingAtSample) AUDIO_PREFETCH_RECHECK_MS else AUDIO_PREFETCH_PAUSED_RECHECK_MS,
                    ))
                }

                if (!isActive || !audioResolveCoordinator.isPrefetchGenerationCurrent(prefetchGeneration)) {
                    Timber.tag(CAPSULE_RESOLVE_TAG).i(
                        "prefetch skip transient id=%s",
                        mediaId,
                    )
                    return@launch
                }

                val stillUpcoming =
                    withContext(Dispatchers.Main.immediate) {
                        mediaId in upcomingAudioIds()
                    }
                if (!stillUpcoming) {
                    Timber.tag(CAPSULE_RESOLVE_TAG).i("prefetch skip stale-next id=%s", mediaId)
                    return@launch
                }

                // Recheck after asynchronous cache/network work: the active
                // track may have rebuffered while our coroutine was suspended.
                val stillSafe = withContext(Dispatchers.Main.immediate) {
                    isUpcomingAudioNetworkEligible(mediaId)
                }
                if (!stillSafe || !isNetworkConnected.value ||
                    com.nikhil.yt.playback.audio.AudioAccessGate.discipline.stopFor(mediaId) != null ||
                    com.nikhil.yt.playback.audio.CapsulePlaybackSafety.optionalTrafficQuietRemainingMs() > 0L ||
                    AudioCacheIdentity.completeKey(downloadCache, mediaId) != null ||
                    AudioCacheIdentity.completeKey(playerCache, mediaId) != null
                ) return@launch
                if (
                    playbackUrlCache.getForPlayback(
                        mediaId = mediaId,
                        maxPrefetchedAgeMs = AUDIO_PREFETCHED_URL_MAX_AGE_MS,
                        minimumRemainingMs = PREFETCH_FRESHNESS_MS,
                    ) != null
                ) {
                    Timber.tag(CAPSULE_RESOLVE_TAG).i("prefetch skip cached id=%s", mediaId)
                    return@launch
                }
                if (audioResolveCoordinator.hasInFlight(mediaId)) {
                    Timber.tag(CAPSULE_RESOLVE_TAG).i("prefetch skip inflight id=%s", mediaId)
                    return@launch
                }

                // The shared job publishes the entire result before completing.
                audioResolveJob(mediaId).await()
            }
    }

    /**
     * Video mode is deliberately isolated from the normal YouTube audio resolver.
     * Normal queue items never use the capsule-video scheme/cache key.
     */
    val videoPlaybackState = MutableStateFlow(CapsuleVideoPlaybackState())

    private fun isCompanionVideoRequested(): Boolean = videoPlaybackState.value.let {
        it.preferredMode == CapsulePlaybackMode.VIDEO && it.mediaId == player.currentMediaItem?.mediaId
    }
    // VIDEO has no authority to replace MUSIC queue items or touch AUDIO URLs.
    private var videoCompanion: CapsuleVideoCompanion? = null
    private var videoAudioOwned = false
    private var videoReturnGapActive = false
    private var videoReturnGapJob: Job? = null
    private var videoActivityForeground = false
    private var videoScreenVisible = false
    private var videoSurfaceOwner: Any? = null
    internal val videoSurfaceRevision = MutableStateFlow(0L)
    private var videoUiSurfaceRecoveryMediaId: String? = null
    private var activeResolvedVideo: YouTubeVideoResolver.ResolvedVideo? = null
    private data class VideoTransportContext(val networkHandle: Long?, val proxy: java.net.Proxy?) {
        override fun toString(): String = "VideoTransportContext(redacted)"
    }
    private fun videoTransportContext() = VideoTransportContext(
        connectivityManager.activeNetwork?.networkHandle, YouTube.streamProxy,
    )
    private var activeVideoTransportContext: VideoTransportContext? = null
    private var videoRecoveryJob: Job? = null
    private var videoRecoveryAttempts = 0
    private var videoSessionGeneration = 0L
    private var videoPauseCollapseJob: Job? = null
    private var videoModeSwitchJob: Job? = null
    private var videoModeSwitchGeneration = 0L
    private var lastVideoExitElapsedMs = 0L
    private var effectiveAudioVolume = 1f
    @Volatile private var studioSound = CapsuleStudioSound()
    @Volatile private var studioInteractive = false
    @Volatile private var studioPreview: StudioCurvePreview? = null
    @Volatile private var studioMixerPreview: StudioMixerPreview? = null
    private val studioTrackPlans = MutableStateFlow<Map<String, CapsuleTrackSound>>(emptyMap())
    internal val studioAutoCurve = MutableStateFlow<List<Int>>(emptyList())

    private class StudioCurvePreview(val levels: List<Int>, val saving: Boolean)
    private class StudioMixerPreview(val setting: CapsuleMixerSetting, val saving: Boolean)
    private val soundStudioTransitionFactor = MutableStateFlow(1f)
    private var soundStudioNeedsPcm = false
    // This is a relative SOFTWARE player-volume ceiling, never measured dBA.
    private val hearingCareMaxAppVolume = MutableStateFlow(1f)
    private var videoRequestedAtMs = 0L
    val videoRenderPlayer: Player?
        get() = videoCompanion?.player
    internal val videoFrameRetention
        get() = videoCompanion?.frameRetention
    // UI readouts follow the clip's clock after its first presentation. The
    // MUSIC player still owns the canonical queue and user transport commands.
    val capsuleTimelinePlayer: Player
        get() = videoRenderPlayer?.takeIf {
            videoPlaybackState.value.presentingVideo && it.currentMediaItem?.mediaId == player.currentMediaItem?.mediaId
        } ?: player

    private fun companionForVideo(): CapsuleVideoCompanion =
        videoCompanion ?: CapsuleVideoCompanion(
            context = this,
            factory = CapsuleVideoDirectMediaSourceFactory(
                upstream = createVideoCacheDataSource(),
                hlsUpstream = createVideoCacheDataSource(boundedProgressive = false),
                findResolved = YouTubeVideoResolver::peekResolved,
            ),
            audio = player,
            readStudioSound = ::activeStudioSound,
            readStudioPlan = ::lookupStudioPlan,
            publishStudioPlan = ::rememberStudioPlan,
            readStudioInteractive = { studioInteractive },
            scope = scope,
            onSoundOwned = { ownsVideoAudio ->
                videoReturnGapJob?.cancel()
                videoReturnGapJob = null
                val videoWasAudible = videoAudioOwned
                videoAudioOwned = ownsVideoAudio
                // In both directions a tiny quiet seam keeps two different
                // masters/mixes from snapping together. On a queue transition
                // or screen-off, restore AUDIO without unnecessary delay.
                val returnGap = !ownsVideoAudio && videoWasAudible &&
                    videoScreenVisible && player.playWhenReady &&
                    videoPlaybackState.value.mediaId == player.currentMediaItem?.mediaId
                videoReturnGapActive = returnGap
                player.volume = if (ownsVideoAudio || returnGap) 0f else effectiveAudioVolume
                if (returnGap) {
                    videoReturnGapJob = scope.launch {
                        delay(150L)
                        videoReturnGapActive = false
                        videoReturnGapJob = null
                        if (!videoAudioOwned) player.volume = effectiveAudioVolume
                    }
                }
            },
            onReady = { currentId ->
                Timber.tag("CapsuleVideo").i("VIDEO timing first-frame id=%s totalMs=%s", currentId,
                    android.os.SystemClock.elapsedRealtime() - videoRequestedAtMs)
                val state = videoPlaybackState.value
                if (state.mediaId == currentId &&
                    state.mode == CapsulePlaybackMode.VIDEO &&
                    state.preferredMode == CapsulePlaybackMode.VIDEO
                ) {
                    videoPlaybackState.value = state.copy(firstFrameReady = true, phase = CapsuleVideoPhase.PLAYING)
                    // Only a presented frame (not a mere extracted URL) means
                    // that the previous VIDEO cooldown escalation can decay.
                    CapsuleVideoRequestGuard.noteVideoRenderedSuccessfully()
                }
            },
            onSustainedPlayback = { currentId ->
                if (videoPlaybackState.value.mediaId == currentId &&
                    player.currentMediaItem?.mediaId == currentId
                ) {
                    videoRecoveryAttempts = 0
                    Timber.tag("CapsuleVideo").i("VIDEO recovery budget reset after sustained playback id=%s", currentId)
                }
            },
            onSurfaceRecovery = { currentId ->
                if (videoPlaybackState.value.mediaId == currentId &&
                    player.currentMediaItem?.mediaId == currentId &&
                    videoPlaybackState.value.preferredMode == CapsulePlaybackMode.VIDEO
                ) videoSurfaceRevision.value += 1L
            },
            onFailure = { failedId, failure -> recoverVideoSession(failedId, failure) },
            onEnded = { endedId -> finishCapsuleVideoTrack(endedId) },
            onFrameUnavailable = { currentId ->
                val state = videoPlaybackState.value
                if (state.mediaId == currentId && state.mode == CapsulePlaybackMode.VIDEO) {
                    videoPlaybackState.value = state.copy(firstFrameReady = false)
                }
            },
            onBufferingChanged = { currentId, buffering ->
                val state = videoPlaybackState.value
                if (state.mediaId == currentId && state.presentingVideo) {
                    videoPlaybackState.value = state.copy(
                        phase = if (buffering) CapsuleVideoPhase.BUFFERING else CapsuleVideoPhase.PLAYING,
                    )
                }
            },
        ).also {
            videoCompanion = it
            it.setSurfaceAttached(videoSurfaceOwner != null)
        }

    /**
     * All player designs seek through this gateway. The canonical MUSIC queue
     * remains untouched; a prepared VIDEO decoder owns its shorter timeline.
     */
    fun seekToCapsuleTimeline(positionMs: Long) {
        val state = videoPlaybackState.value
        val mediaId = player.currentMediaItem?.mediaId
        val video = videoRenderPlayer
        if (state.mode == CapsulePlaybackMode.VIDEO && state.mediaId == mediaId &&
            video != null && video.currentMediaItem?.mediaId == mediaId
        ) {
            if (capsuleVideoSeekCompletes(positionMs, video.duration)) {
                finishCapsuleVideoTrack(mediaId ?: return)
                return
            }
            videoCompanion?.seekTo(capsuleClampDecoderSeek(positionMs, video.duration))
        } else {
            player.seekTo(capsuleClampSeek(positionMs, player.duration))
        }
    }

    /**
     * Normal EOF (including a seek to 100%) advances the queue exactly once.
     * A finished clip is never sent to the CDN failure/recovery machinery.
     */
    private fun finishCapsuleVideoTrack(endedMediaId: String) {
        val current = videoPlaybackState.value
        if (current.mediaId != endedMediaId ||
            current.preferredMode != CapsulePlaybackMode.VIDEO ||
            player.currentMediaItem?.mediaId != endedMediaId
        ) return
        videoModeSwitchGeneration++
        videoModeSwitchJob?.cancel(); videoModeSwitchJob = null
        videoPauseCollapseJob?.cancel(); videoPauseCollapseJob = null
        videoCompanion?.stopForCompletedClip()
        com.nikhil.yt.playback.video.sabr.SabrVideoRegistry.remove(endedMediaId)
        videoResolveCoordinator.cancel()
        cancelVideoRecovery()
        restoreMusicAfterVideoFailure()
        videoPlaybackState.value = current.copy(
            preferredMode = CapsulePlaybackMode.AUDIO,
            mode = CapsulePlaybackMode.AUDIO,
            phase = CapsuleVideoPhase.IDLE,
            firstFrameReady = false,
            preparedVideoReady = false,
        )
        Timber.tag("CapsuleVideo").i("VIDEO natural end id=%s; advancing MUSIC queue", endedMediaId)
        if (player.hasNextMediaItem()) {
            player.seekToNextMediaItem()
        } else {
            // Last track: stop rather than letting silent MUSIC continue behind
            // the ended clip. No fabricated/recoverable VIDEO error is published.
            player.playWhenReady = false
            capsuleKnownDuration(player.duration)?.let { player.seekTo(it) }
        }
    }

    fun attachVideoSurface(owner: Any) {
        videoSurfaceOwner = owner
        videoCompanion?.setSurfaceAttached(true)
    }

    fun detachVideoSurface(owner: Any) {
        // A disposed older view cannot suspend the newly attached design.
        if (videoSurfaceOwner !== owner) return
        videoSurfaceOwner = null
        videoCompanion?.setSurfaceAttached(false)
    }

    /** Local UI repair only. Never resolve a URL or restart the audio/video item.
     * At most one extra attempt per foreground visibility epoch and media ID. */
    internal fun requestVideoUiSurfaceRecovery(owner: Any, mediaId: String) {
        val state = videoPlaybackState.value
        if (!videoScreenVisible || videoSurfaceOwner !== owner || !state.needsSurface ||
            state.mediaId != mediaId || player.currentMediaItem?.mediaId != mediaId ||
            videoUiSurfaceRecoveryMediaId == mediaId) return
        videoUiSurfaceRecoveryMediaId = mediaId
        Timber.tag("CapsuleVideo").w("VIDEO native frame missing; rebuilding current UI output")
        videoSurfaceRevision.value += 1L
    }

    private fun cancelVideoRecovery() {
        videoSessionGeneration++
        videoRecoveryJob?.cancel()
        videoRecoveryJob = null
        activeResolvedVideo = null
        videoRecoveryAttempts = 0
    }

    private fun restoreMusicAfterVideoFailure() {
        videoReturnGapJob?.cancel()
        videoReturnGapJob = null
        videoReturnGapActive = false
        videoAudioOwned = false
        player.volume = effectiveAudioVolume
    }

    private fun failVideoSession(mediaId: String, failure: Throwable) {
        val state = videoPlaybackState.value
        if (state.mediaId != mediaId || state.preferredMode != CapsulePlaybackMode.VIDEO) return
        videoPauseCollapseJob?.cancel()
        videoPauseCollapseJob = null
        val guard = CapsuleVideoRequestGuard.snapshot().takeIf { it.blockedUntilMs > System.currentTimeMillis() }
        restoreMusicAfterVideoFailure()
        com.nikhil.yt.playback.video.sabr.SabrVideoRegistry.remove(mediaId)
        activeResolvedVideo?.let { YouTubeVideoResolver.retireLocalStream(it.videoId) }
        // HTTP exceptions can embed signed playback URLs. Log the type/status, not the raw message or stack.
        val status = generateSequence(failure) { it.cause }.take(12)
            .filterIsInstance<androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException>()
            .firstOrNull()?.responseCode
        Timber.tag("CapsuleVideo").w("VIDEO session failed type=%s status=%s; original MUSIC continues",
            failure.javaClass.simpleName, status?.toString() ?: "none")
        videoPlaybackState.value = state.copy(
            preferredMode = CapsulePlaybackMode.AUDIO, mode = CapsulePlaybackMode.AUDIO,
            phase = CapsuleVideoPhase.REQUEST_ERROR, firstFrameReady = false,
            message = when {
                com.nikhil.yt.playback.video.isVideoAccessStop(failure) -> "VIDEO access unavailable — AUDIO continues"
                status != null -> "VIDEO HTTP $status — AUDIO continues"
                else -> "VIDEO unavailable — original AUDIO continues"
            },
            requestBlockedUntilMs = guard?.blockedUntilMs ?: 0L,
            requestBlockReason = guard?.reason,
        )
        activeResolvedVideo = null
    }

    private fun recoverVideoSession(mediaId: String, failure: Throwable) {
        val state = videoPlaybackState.value
        if (state.mediaId != mediaId || state.preferredMode != CapsulePlaybackMode.VIDEO) return
        restoreMusicAfterVideoFailure()
        // The old native producer must not compete for bandwidth with MUSIC
        // or the replacement resolve after its Media3 children were stopped.
        com.nikhil.yt.playback.video.sabr.SabrVideoRegistry.remove(mediaId)
        val stream = activeResolvedVideo
        val recoverable = generateSequence(failure) { it.cause }.take(8).any {
            it is java.io.IOException ||
                it is androidx.media3.datasource.HttpDataSource.HttpDataSourceException
        }
        val unsafeTransport = generateSequence(failure) { it.cause }.take(12).any {
            it is javax.net.ssl.SSLException || it is java.net.ProtocolException
        }
        if (!recoverable || unsafeTransport || stream == null || videoRecoveryAttempts >= com.nikhil.yt.playback.video.VIDEO_RECOVERY_MAX_ATTEMPTS ||
            com.nikhil.yt.playback.video.isVideoAccessStop(failure) ||
            CapsuleVideoRequestGuard.isBlocked()
        ) { failVideoSession(mediaId, failure); return }
        if (com.nikhil.yt.playback.video.canRestartVideoTransport(failure)) {
            weakRoute.onTransportFailure(connectivityManager.activeNetwork?.networkHandle)
        }
        val lease = videoSessionGeneration
        videoPlaybackState.value = state.copy(
            phase = CapsuleVideoPhase.RECOVERING, firstFrameReady = false,
        )
        videoRecoveryJob?.cancel()
        videoRecoveryJob = scope.launch {
            var lastFailure = failure
            while (videoRecoveryAttempts < com.nikhil.yt.playback.video.VIDEO_RECOVERY_MAX_ATTEMPTS && !CapsuleVideoRequestGuard.isBlocked()) {
                // Wait briefly for an actual network return, not a loop of dead CDN/extractor calls.
                if (!connectivityObserver.isCurrentlyConnected()) {
                    val resumed = kotlinx.coroutines.withTimeoutOrNull(com.nikhil.yt.playback.video.VIDEO_RECOVERY_OFFLINE_WAIT_MS) {
                        while (!connectivityObserver.isCurrentlyConnected()) delay(500L)
                        true
                    } == true
                    if (!resumed) break
                }
                if (lease != videoSessionGeneration || player.currentMediaItem?.mediaId != mediaId ||
                    videoPlaybackState.value.preferredMode != CapsulePlaybackMode.VIDEO) return@launch
                if (CapsuleVideoRequestGuard.isBlocked()) break
                val attempt = ++videoRecoveryAttempts
                if (attempt > 1) delay(WeakRoutePlaybackPolicy.videoRetryDelayMs(attempt))
                if (lease != videoSessionGeneration || player.currentMediaItem?.mediaId != mediaId ||
                    videoPlaybackState.value.preferredMode != CapsulePlaybackMode.VIDEO) return@launch
                if (CapsuleVideoRequestGuard.isBlocked()) break
                val transientTransport = com.nikhil.yt.playback.video.canRestartVideoTransport(lastFailure)
                // Keep validated DASH/HLS/progressive URLs and cached segments
                // when the error is only a timeout/reset, not an access verdict.
                // One restart without extracting again, then a lower quality
                // within the same clip and a finite recovery budget.
                if (transientTransport && (stream.videoFormat.height ?: stream.maxHeight) <= 360 &&
                    stream.delivery != com.nikhil.yt.innertube.video.CapsuleVideoDelivery.SABR &&
                    activeVideoTransportContext == videoTransportContext() &&
                    com.nikhil.yt.innertube.video.VideoStreamValidation.isFresh(stream.expiresAtMs)) {
                    if (attempt == 1 && lease == videoSessionGeneration &&
                        player.currentMediaItem?.mediaId == mediaId &&
                        videoPlaybackState.value.preferredMode == CapsulePlaybackMode.VIDEO) {
                        Timber.tag("CapsuleVideo").i("VIDEO recover same transport clip=%s attempt=%d", stream.videoId, attempt)
                        videoRecoveryJob = null
                        startVideoSession(mediaId, stream)
                        return@launch
                    }
                    // A second transport failure must use the remaining recovery budget,
                    // not drop directly to AUDIO. Lower the representation instead.
                }
                val refreshWebFirst = false
                val recoveryQuality = com.nikhil.yt.playback.video.capsuleVideoRecoveryQuality(
                    capsuleVideoQuality, stream.videoFormat.height ?: stream.maxHeight,
                    if (transientTransport) 3 else attempt,
                )
                Timber.tag("CapsuleVideo").i(
                    "VIDEO recover clip=%s attempt=%s backend=%s refreshWeb=%s",
                    stream.videoId, attempt, stream.backend, refreshWebFirst,
                )
                val result = withContext(Dispatchers.IO) {
                    YouTubeVideoResolver.recover(
                        stream, recoveryQuality, muxedOnly = attempt >= com.nikhil.yt.playback.video.VIDEO_RECOVERY_MAX_ATTEMPTS,
                        refreshWebFirst = refreshWebFirst,
                    )
                }
                if (lease != videoSessionGeneration || player.currentMediaItem?.mediaId != mediaId ||
                    videoPlaybackState.value.preferredMode != CapsulePlaybackMode.VIDEO
                ) return@launch
                val refreshed = result.getOrNull()
                if (refreshed != null) {
                    videoRecoveryJob = null
                    startVideoSession(mediaId, refreshed)
                    return@launch
                }
                lastFailure = result.exceptionOrNull() ?: lastFailure
                if (com.nikhil.yt.playback.video.isVideoAccessStop(lastFailure) ||
                    (lastFailure as? YouTubeVideoResolver.VideoBackendException)?.failure in setOf(
                        com.nikhil.yt.playback.video.CapsuleVideoFailure.BOT_BLOCKED,
                        com.nikhil.yt.playback.video.CapsuleVideoFailure.RATE_LIMITED,
                        com.nikhil.yt.playback.video.CapsuleVideoFailure.UNAVAILABLE,
                    )) break
            }
            videoRecoveryJob = null
            if (lease == videoSessionGeneration && player.currentMediaItem?.mediaId == mediaId)
                failVideoSession(mediaId, lastFailure)
        }
    }

    private fun startVideoSession(mediaId: String, video: YouTubeVideoResolver.ResolvedVideo) {
        val companion = companionForVideo()
        activeResolvedVideo = video
        activeVideoTransportContext = videoTransportContext()
        val item = MediaItem.Builder().setMediaId(mediaId)
            .setUri("$CAPSULE_VIDEO_SCHEME://play/${video.videoId}")
            // Pin this session's exact formats; another quality/cache lookup
            // cannot silently substitute a different signed URL at prepare().
            .setTag(video).build()
        val preparedVideoReady = companion.canResume(item)
        videoPlaybackState.value = CapsuleVideoPlaybackState(
            preferredMode = CapsulePlaybackMode.VIDEO, mode = CapsulePlaybackMode.VIDEO,
            phase = CapsuleVideoPhase.PREPARING, mediaId = mediaId, videoId = video.videoId,
            qualityLabel = video.qualityLabel, width = video.videoFormat.width,
            height = video.videoFormat.height, firstFrameReady = false,
            preparedVideoReady = preparedVideoReady,
        )
        companion.setForeground(videoScreenVisible)
        companion.start(mediaId, item, effectiveAudioVolume)
        updateVideoPauseCollapse()
    }

    /** Release a long-paused signed stream and decoder while keeping the MUSIC position/intent. */
    private fun updateVideoPauseCollapse() {
        val state = videoPlaybackState.value
        val mediaId = player.currentMediaItem?.mediaId
        val pausedVideo = state.preferredMode == CapsulePlaybackMode.VIDEO &&
            state.mode == CapsulePlaybackMode.VIDEO && state.mediaId == mediaId &&
            !player.playWhenReady
        if (!pausedVideo) {
            videoPauseCollapseJob?.cancel()
            videoPauseCollapseJob = null
            return
        }
        if (videoPauseCollapseJob != null) return
        videoPauseCollapseJob = scope.launch {
            delay(VIDEO_PAUSED_COLLAPSE_MS)
            videoPauseCollapseJob = null
            val current = videoPlaybackState.value
            if (!player.playWhenReady && current.preferredMode == CapsulePlaybackMode.VIDEO &&
                current.mode == CapsulePlaybackMode.VIDEO && current.mediaId == mediaId &&
                player.currentMediaItem?.mediaId == mediaId
            ) {
                Timber.tag("CapsuleVideo").i("VIDEO paused timeout; release signed stream id=%s", mediaId)
                setCapsulePlaybackMode(CapsulePlaybackMode.AUDIO)
            }
        }
    }

    // Activity lifecycle. VIDEO stays selected while background audio
    // continues; no NewPipe re-extraction on return.
    fun setVideoAppForeground(foreground: Boolean) {
        videoActivityForeground = foreground
        // Activity and physical display are independent facts. An Activity
        // can resume before the screen-on broadcast is delivered.
        if (foreground) {
            screenInteractive = (getSystemService(Context.POWER_SERVICE) as? PowerManager)
                ?.isInteractive ?: screenInteractive
        }
        updateVideoScreenVisibility()
    }

    private fun updateVideoScreenVisibility() {
        val visible = videoActivityForeground && canUseCapsuleVideoForScreen()
        val visibilityChanged = videoScreenVisible != visible
        if (visibilityChanged) {
            videoUiSurfaceRecoveryMediaId = null
            Timber.tag("CapsuleVideo").i("VIDEO visibility activity=%s interactive=%s visible=%s",
                videoActivityForeground, screenInteractive, visible)
        }
        videoScreenVisible = visible
        videoCompanion?.setForeground(visible)
        // A stopped Activity can retain a TextureView composition while Android
        // destroys/reuses its native surface. Recreate only the UI lease on a
        // real return, even if the decoder reports that VIDEO is already ready.
        if (visibilityChanged && visible && videoPlaybackState.value.needsSurface) {
            videoSurfaceRevision.value += 1L
        }
    }

    private var videoOriginalMediaItem: MediaItem? = null
    private var videoOriginalMediaId: String? = null
    private val videoResolveCoordinator by lazy(LazyThreadSafetyMode.NONE) {
        CapsuleVideoResolveCoordinator(scopeProvider = { scope })
    }

    /*
     * VIDEO power/request protection.
     *
     * - Screen off: an established VIDEO keeps its soundtrack; no new
     *   video-search requests are made while the display is off/locked.
     * - Screen unlocked again: the current track may resume VIDEO once.
     * - Detectable 403/429/bot responses open a short VIDEO-only circuit breaker.
     *   Normal YouTube AUDIO is never disabled by this breaker.
     */
    private var screenInteractive = true
    private var screenStateReceiverRegistered = false

    private val screenStateReceiver =
        object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.action) {
                    Intent.ACTION_SCREEN_OFF -> {
                        screenInteractive = false
                                        suspendCapsuleVideoForScreenOff()
                    }

                    Intent.ACTION_SCREEN_ON -> {
                        screenInteractive = true
                                        resumeCapsuleVideoAfterUnlockIfAllowed()
                    }

                    Intent.ACTION_USER_PRESENT -> {
                        screenInteractive = true
                                        resumeCapsuleVideoAfterUnlockIfAllowed()
                    }
                }
            }
        }

    private val playbackRecoveryCoordinator by lazy(LazyThreadSafetyMode.NONE) {
        PlaybackRecoveryCoordinator(
            scopeProvider = { scope },
            maxConsecutiveTrackFailures = MAX_CONSECUTIVE_TRACK_FAILURES,
            currentMediaIdProvider = { player.currentMediaItem?.mediaId },
            playWhenReadyProvider = { player.playWhenReady },
            currentIndexProvider = { player.currentMediaItemIndex },
            positionGenerationProvider = playbackPositionGeneration::snapshot,
            connectedProvider = { connectivityObserver.isCurrentlyConnected() },
            playbackBlockedProvider = {
                CapsuleAudioEngine.playbackBlockedExceptionOrNull() != null
            },
            healthyPlaybackProvider = { mediaId ->
                player.currentMediaItem?.mediaId == mediaId &&
                    player.playbackState == Player.STATE_READY &&
                    player.isPlaying
            },
            recoveryProgressProvider = { mediaId ->
                player.currentMediaItem?.mediaId == mediaId &&
                    player.playbackState == Player.STATE_READY
            },
            pausePlayback = { pausePlaybackFor("network-recovery-exhausted") },
            preparePlayback = { player.prepare() },
            healthyPlaybackDelayMs = HEALTHY_PLAYBACK_RESET_MS,
            networkRetryProgressGraceMs = 12_000L,
            playbackPositionMsProvider = { player.currentPosition },
            onHealthyStream = { id -> audioBufferStallRefreshes.remove(id) },
        )
    }
    private var streamRetryJob: Job? = null
    private var lastPreparationFailure: PlaybackException? = null
    // Queue traversal is independent from same-track CDN / extractor recovery.
    // A rejected signed stream must never trigger a three-song auto-skip chain.
    private var queueSkipBlockedForMediaId: String? = null
    // The explicit "Try again" button authorizes THIS selected queue item only.
    // It must not re-arm automatic traversal if this manual attempt fails.
    private var manuallyRetriedSelection: Pair<String, Int>? = null
    private var lastRecoverySelectionId: String? = null
    private var pendingErrorSkipIndex: Int? = null
    /** Prevent an obsolete Media3 cancellation from re-preparing the same selection in a loop. */
    private var cancelledLoadRecoveredId: String? = null
    private var cancelledLoadRecoveredGeneration: Long = -1L

    /** One low-frequency check only while the foreground AUDIO item remains BUFFERING. */
    private var audioBufferStallWatchJob: Job? = null
    private var audioBufferStallWatchMediaId: String? = null
    private var audioBufferStallWatchGeneration = -1L
    private var audioBufferLastReadyMediaId: String? = null
    /** Separate from the normal retry budget: a slow-but-live CDN must not cause endless refreshes. */
    private val audioBufferStallRefreshes = LinkedHashMap<String, Int>()
    // One service-local retry covers startup configuration races without issuing
    // repeated BotGuard/config work on every READY transition.
    private var startupWebWarmRetryScheduled = false

    private fun updateAudioBufferStallWatch() {
        val mediaId = player.currentMediaItem?.mediaId
        val eligible = mediaId != null && (!karaokeRouter.enabled() || karaokeRouter.decision(mediaId) != null) &&
            player.playbackState == Player.STATE_BUFFERING &&
            player.playWhenReady &&
            !isCurrentCapsuleVideoItem() &&
            !suppressAutoPlayback &&
            isNetworkConnected.value &&
            CapsuleAudioEngine.playbackBlockedExceptionOrNull() == null

        if (!eligible) {
            audioBufferStallWatchJob?.cancel()
            audioBufferStallWatchJob = null
            audioBufferStallWatchMediaId = null
            return
        }
        val id = requireNotNull(mediaId)
        val generation = playbackPositionGeneration.snapshot()
        if (audioBufferStallWatchJob?.isActive == true &&
            audioBufferStallWatchMediaId == id &&
            audioBufferStallWatchGeneration == generation
        ) return

        audioBufferStallWatchJob?.cancel()
        audioBufferStallWatchMediaId = id
        audioBufferStallWatchGeneration = generation
        val itemIndex = player.currentMediaItemIndex
        val firstWaitMs = if (audioBufferLastReadyMediaId == id) {
            AudioBufferStallPolicy.REBUFFER_WAIT_MS
        } else {
            AudioBufferStallPolicy.INITIAL_WAIT_MS
        }
        audioBufferStallWatchJob = scope.launch {
            val bufferingStartedAtMs = android.os.SystemClock.elapsedRealtime()
            var lastResolveObservedAtMs: Long? = null
            delay(firstWaitMs)
            while (true) {
                // Measure whether the source actually gained a playable cushion, not whether a
                // socket happens to be open. A CDN can keep drip-feeding bytes forever without
                // throwing an HTTP error, leaving Media3 waiting with an empty buffer.
                val beforeBufferedPositionMs = player.bufferedPosition
                delay(AudioBufferStallPolicy.SAMPLE_WINDOW_MS)
                if (player.currentMediaItem?.mediaId != id ||
                    player.currentMediaItemIndex != itemIndex ||
                    !playbackPositionGeneration.isCurrent(generation) ||
                    !AudioBufferStallPolicy.stillWatching(
                        buffering = player.playbackState == Player.STATE_BUFFERING,
                        playWhenReady = player.playWhenReady,
                        connected = isNetworkConnected.value,
                        isVideo = isCurrentCapsuleVideoItem(),
                        suppressed = suppressAutoPlayback,
                    )
                ) return@launch

                // An access stop can arrive while the watchdog is asleep. It
                // must not start a fresh resolve or advance the queue.
                val sourceId = activeAudioSourceId() ?: return@launch
                if (com.nikhil.yt.playback.audio.AudioAccessGate.discipline.stopFor(sourceId) != null ||
                    CapsuleAudioEngine.playbackBlockedExceptionOrNull() != null
                ) {
                    queueSkipBlockedForMediaId = id
                    audioResolveCoordinator.cancelMedia(sourceId) { playbackUrlCache.remove(sourceId) }
                    pausePlaybackFor("audio-stall-access-stop")
                    return@launch
                }
                val now = android.os.SystemClock.elapsedRealtime()
                val resolving = audioResolveCoordinator.hasInFlight(sourceId)
                if (resolving) lastResolveObservedAtMs = now
                if (AudioBufferStallPolicy.deferInitialRecovery(
                        hasEverBeenReady = audioBufferLastReadyMediaId == id,
                        resolving = resolving,
                        elapsedMs = now - bufferingStartedAtMs,
                        sinceResolveObservedMs = lastResolveObservedAtMs?.let { now - it },
                    )
                ) {
                    // The real resolve owns its own deadline; don't cancel it
                    // just before its first URL or immediately on the next CDN open.
                    delay(AudioBufferStallPolicy.SAMPLE_WINDOW_MS)
                    continue
                }
                val bufferedAheadMs = AudioBufferStallPolicy.currentItemHeadroomMs(player.bufferedPosition, player.currentPosition)
                val growthMs = (player.bufferedPosition - beforeBufferedPositionMs).coerceAtLeast(0L)
                if (!AudioBufferStallPolicy.shouldRefresh(
                        buffering = player.playbackState == Player.STATE_BUFFERING,
                        playWhenReady = player.playWhenReady,
                        connected = isNetworkConnected.value,
                        blocked = CapsuleAudioEngine.playbackBlockedExceptionOrNull() != null,
                        isVideo = isCurrentCapsuleVideoItem(),
                        bufferedAheadMs = bufferedAheadMs,
                        bufferedGrowthMs = growthMs,
                        continuousBufferingMs = android.os.SystemClock.elapsedRealtime() - bufferingStartedAtMs,
                    )
                ) {
                    if (player.playbackState != Player.STATE_BUFFERING ||
                        !player.playWhenReady || !isNetworkConnected.value
                    ) return@launch
                    delay(AudioBufferStallPolicy.REBUFFER_WAIT_MS)
                    continue
                }
                if (playbackRecoveryCoordinator.isNetworkRecoveryActive() ||
                    streamRetryJob?.isActive == true
                ) {
                    // A retry can finish without emitting another BUFFERING
                    // event. Stay armed rather than abandon the current item.
                    delay(AudioBufferStallPolicy.REBUFFER_WAIT_MS)
                    continue
                }
                val attempts = audioBufferStallRefreshes[id] ?: 0
                // Use the same CDN recovery allowance as onPlayerError. A
                // timeout followed by a watchdog stall is not a second budget.
                if (forceSabrAudio || playbackRecoveryCoordinator.hasUsedCdnRecovery(id) ||
                    attempts >= AudioBufferStallPolicy.MAX_AUTOMATIC_REFRESHES_PER_TRACK) {
                    Timber.tag("PlaybackRecovery").w(
                        "audio-buffer-stall exhausted id=%s attempts=%d aheadMs=%d growthMs=%d",
                        id, attempts, bufferedAheadMs, growthMs,
                    )
                    // Keep the experimental SABR diagnostic isolated. Other
                    // exhausted local stalls use the same bounded queue policy.
                    queueSkipBlockedForMediaId = id
                    audioResolveCoordinator.cancelMedia(sourceId) { playbackUrlCache.remove(sourceId) }
                    if (forceSabrAudio) pausePlaybackFor("audio-stall-recovery-exhausted")
                    else handleTerminalPlaybackError(autoSkipAfterCdnExhaustion = true, allowQueueWrap = false)
                    return@launch
                }
                val recovery = playbackRecoveryCoordinator.onCdnFailure(id, signedUrlRejected = false, unresponsiveOpen = true)
                val delayMs = playbackRecoveryCoordinator.nextRetryDelayMs(id)
                if (recovery == AudioCdnRecoveryAction.SKIP_TRACK || delayMs == null) {
                    // Other recovery paths may already have consumed the
                    // shared retry budget. Do not silently abandon BUFFERING.
                    Timber.tag("PlaybackRecovery").w("audio-buffer-stall shared retry budget exhausted id=%s", id)
                    queueSkipBlockedForMediaId = id
                    audioResolveCoordinator.cancelMedia(sourceId) { playbackUrlCache.remove(sourceId) }
                    if (forceSabrAudio) pausePlaybackFor("audio-stall-budget-exhausted")
                    else handleTerminalPlaybackError(autoSkipAfterCdnExhaustion = true, allowQueueWrap = false)
                    return@launch
                }
                weakRoute.onTransportFailure(connectivityManager.activeNetwork?.networkHandle)
                audioBufferStallRefreshes.remove(id)
                audioBufferStallRefreshes[id] = attempts + 1
                if (audioBufferStallRefreshes.size > 64) {
                    audioBufferStallRefreshes.remove(audioBufferStallRefreshes.keys.first())
                }
                Timber.tag("PlaybackRecovery").w(
                    "audio-buffer-stall id=%s aheadMs=%d growthMs=%d attempt=%d; fresh URL requested",
                    id, bufferedAheadMs, growthMs, attempts + 1,
                )
                // A slow socket does not establish a bad extractor identity.
                // Preserve the selected Direct policy and refresh only the URL.
                audioResolveCoordinator.cancelMedia(sourceId) { playbackUrlCache.remove(sourceId) }
                scheduleStreamRefreshRetry(
                    mediaId = id,
                    refreshCipherConfig = false,
                    retryReason = "audio buffer stall",
                    retryDelayMs = delayMs,
                    forceRecreateSources = true,
                )
                return@launch
            }
        }
    }
    private var prefetchScheduleJob: Job? = null

    /** Which googlevideo server groups are currently refusing everything, on this network. */
    private val audioCdnHostHealth = AudioCdnHostHealth()

    /** Only confirmed READY -> quick-skip bursts activate staged CDN buffering. */
    private val audioCdnSkipBurstPolicy = AudioCdnSkipBurstPolicy()

    /** Whether it is these songs that need an account, or this way out of the phone. */
    private val authWallDetector = AuthWallDetector()

    /** How long each googlevideo connection has been up, and how much it has carried. */
    private val audioCdnConnectionLedger = AudioCdnConnectionLedger()

    /** Where each signed link actually ends up, so later slices skip the redirect. */
    private val audioCdnRedirectTargets = AudioCdnRedirectTargets()

    /**
     * The audio client's own connection pool, held here so it survives a player rebuild.
     *
     * The player is rebuilt from more than one place, and a pool created alongside it would be a
     * new pool each time — which is not a pool. See AUDIO_CDN_IDLE_CONNECTION_SECONDS for why the
     * shared default one is not used.
     */
    private val audioCdnConnectionPool by lazy(LazyThreadSafetyMode.NONE) {
        ConnectionPool(
            maxIdleConnections = AUDIO_CDN_IDLE_CONNECTIONS,
            keepAliveDuration = AUDIO_CDN_IDLE_CONNECTION_SECONDS,
            timeUnit = TimeUnit.SECONDS,
        )
    }

    private val mediaOkHttpClient: OkHttpClient by lazy {
        val defaultProxySelector = java.net.ProxySelector.getDefault()
        OkHttpClient
            .Builder()
            // Do not pin the first proxy preference for the service lifetime.
            // Respect the existing user-selected stream route on each new call.
            .proxySelector(object : java.net.ProxySelector() {
                override fun select(uri: java.net.URI): List<java.net.Proxy> {
                    YouTube.streamProxy?.let { return listOf(it) }
                    return defaultProxySelector?.select(uri)?.takeIf { it.isNotEmpty() }
                        ?: listOf(java.net.Proxy.NO_PROXY)
                }
                override fun connectFailed(uri: java.net.URI, sa: java.net.SocketAddress, ioe: java.io.IOException) {
                    defaultProxySelector?.connectFailed(uri, sa, ioe)
                }
            })
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                chain.proceed(StreamClientUtils.withFallbackHeaders(chain.request()))
            }.build()
    }

    @Inject lateinit var downloadUtil: DownloadUtil
    private lateinit var offlinePlaybackQueue: OfflinePlaybackQueue
    private var currentQueue: Queue = EmptyQueue
    private var queueLoadJob: Job? = null
    var queueTitle: String? = null
    private val playbackPersistence by lazy(LazyThreadSafetyMode.NONE) {
        PlaybackPersistence(
            context = this,
            mainScope = { scope },
            persistenceEnabled = { dataStore.get(PersistentQueueKey, true) },
            snapshotProvider = ::capturePersistentPlaybackSnapshot,
            playerStateProvider = ::capturePersistentPlayerState,
            isPlayingProvider = { player.isPlaying },
        )
    }
    @Volatile
    private var suppressAutoPlayback = false
    private val discordPresenceOwner by lazy(LazyThreadSafetyMode.NONE) {
        DiscordPresenceOwner(
            context = this,
            scopeProvider = { scope },
            enabledProvider = { dataStore.get(EnableDiscordRPCKey, true) },
            tokenProvider = { dataStore.get(DiscordTokenKey, "") },
            songProvider = {
                player.currentMetadata?.let { createTransientSongFromMedia(it) }
                    ?: currentSong.value
            },
            positionProvider = { player.currentPosition },
            isPausedProvider = { !player.isPlaying },
            intervalProvider = { getPresenceIntervalMillis(this@MusicService) },
            onFailure = { operation, error ->
                Timber.tag("MusicService").e(error, operation)
            },
        )
    }
    private val playbackPresenceCoordinator by lazy(LazyThreadSafetyMode.NONE) {
        PlaybackPresenceCoordinator(
            context = this,
            scopeProvider = { scope },
            discordOwner = discordPresenceOwner,
            currentMediaIdProvider = { player.currentMediaItem?.mediaId },
            songProvider = { mediaId ->
                val stored =
                    if (mediaId != null) {
                        withContext(Dispatchers.IO) { database.song(mediaId).first() }
                    } else {
                        null
                    }
                stored
                    ?: player.currentMetadata
                        ?.takeIf { metadata -> mediaId == null || metadata.id == mediaId }
                        ?.let(::createTransientSongFromMedia)
            },
            positionProvider = { player.currentPosition },
            isPausedProvider = { !player.isPlaying },
            listenBrainzEnabledProvider = { dataStore.get(ListenBrainzEnabledKey, false) },
            listenBrainzTokenProvider = { dataStore.get(ListenBrainzTokenKey, "") },
            onFailure = { operation, error ->
                Timber.tag("MusicService").v(error, operation)
            },
        )
    }

    val currentMediaMetadata = MutableStateFlow<com.nikhil.yt.models.MediaMetadata?>(null)
    val queueRestoreCompleted = MutableStateFlow(false)
    private val currentSong =
        currentMediaMetadata
            .flatMapLatest { mediaMetadata ->
                database.song(mediaMetadata?.id)
            }.flowOn(Dispatchers.IO)
            .stateIn(scope, SharingStarted.Lazily, null)
    private val currentFormat =
        currentMediaMetadata.flatMapLatest { mediaMetadata ->
            database.format(mediaMetadata?.id)
        }.flowOn(Dispatchers.IO)

    private val freshlyResolvedLoudness =
        ConcurrentHashMap<String, TrackLoudness>()
    private val freshlyResolvedLoudnessVersion = MutableStateFlow(0L)
    private val normalizeFactor = MutableStateFlow(1f)
    var playerVolume = MutableStateFlow(1f)
    private val audioFocusVolumeFactor = MutableStateFlow(1f)
    private val playbackFadeFactor = MutableStateFlow(1f)
    private val crossfadeDurationMs = MutableStateFlow(0)
    private val audioNormalizationEnabled = MutableStateFlow(true)
    private var crossfadeAudio: CrossfadeAudio? = null
    private var lyricsPreloadManager: LyricsPreloadManager? = null

    lateinit var sleepTimer: SleepTimer

    @Inject
    @PlayerCache
    lateinit var playerCache: Cache
    private val playbackCacheManager by lazy(LazyThreadSafetyMode.NONE) {
        PlaybackCacheManager(
            cache = playerCache,
            cacheDirectory = filesDir.resolve("exoplayer"),
        )
    }

    @Inject
    @VideoCache
    lateinit var videoCache: Cache

    @Inject
    @DownloadCache
    lateinit var downloadCache: Cache

    lateinit var player: ExoPlayer
    private lateinit var mediaSession: MediaLibrarySession

    private var isAudioEffectSessionOpened = false
    private var openedAudioSessionId: Int? = null
    private val scrobbleCoordinator by lazy(LazyThreadSafetyMode.NONE) {
        ScrobbleCoordinator(
            context = this,
            dataStore = dataStore,
            scopeProvider = { scope },
            ioScopeProvider = { ioScope },
            songProvider = { mediaId -> database.song(mediaId).first() },
            onFailure = { operation, error ->
                reportRecoverableException("MusicService", operation, error)
            },
        )
    }

    private val automixRuntime = AutomixRuntime()
    private val songMetadataRecoveryCoordinator by lazy(LazyThreadSafetyMode.NONE) {
        SongMetadataRecoveryCoordinator(
            scopeProvider = { ioScope },
            database = database,
            awaitStable = { mediaId ->
                audioResolveStability.awaitStable {
                    withContext(Dispatchers.Main.immediate) {
                        player.currentMediaItem?.mediaId == mediaId
                    }
                }
            },
            mediaMetadataProvider = { mediaId ->
                withContext(Dispatchers.Main.immediate) {
                    player.findNextMediaItemById(mediaId)?.metadata
                }
            },
            automixJobProvider = { mediaId ->
                withContext(Dispatchers.Main.immediate) {
                    automixRuntime.jobForSeed(mediaId)
                }
            },
            playbackBlockedExceptionOrNull = {
                CapsuleAudioEngine.playbackBlockedExceptionOrNull()
            },
            onFailure = { mediaId, failure ->
                reportRecoverableException(
                    "MusicService",
                    "recover song metadata id=$mediaId",
                    failure,
                )
            },
        )
    }
    private val automixCoordinator =
        AutomixCoordinator(
            runtime = automixRuntime,
            scopeProvider = { scope },
            stabilityGate = audioResolveStability,
            cacheRelatedSongs = { mediaId, songs ->
                songMetadataRecoveryCoordinator.cacheRelatedSongs(mediaId, songs)
            },
            playbackBlockedExceptionOrNull = { CapsuleAudioEngine.playbackBlockedExceptionOrNull() },
        )
    val automixItems = automixCoordinator.items
    val automixLoading = automixCoordinator.loading
    val automixError = automixCoordinator.error
    val autoAddedMediaIds = automixCoordinator.autoAddedMediaIds

    val maxSafeGainFactor = 1.414f // +3 dB
    private lateinit var mediaNotificationProvider: CapsuleMediaNotificationProvider

    // One-shot recovery only when Android posts NO platform media notification
    // despite a real READY/playing Media3 session. Never poll indefinitely.
    private val nativeMediaCardFallback by lazy(LazyThreadSafetyMode.NONE) {
        NativeMediaCardFallback(this)
    }
    private var nativeMediaCardCheckJob: Job? = null

    private fun scheduleNativeMediaCardCheck() {
        if (!::mediaSession.isInitialized || !::player.isInitialized) return
        nativeMediaCardCheckJob?.cancel()
        if (player.currentMediaItem == null ||
            player.playbackState == Player.STATE_IDLE ||
            player.playbackState == Player.STATE_ENDED
        ) {
            if (nativeMediaCardFallback.rescueActive) nativeMediaCardFallback.clear()
            return
        }

        nativeMediaCardCheckJob = scope.launch {
            // Allow Media3's internal notification controller to connect and
            // DefaultMediaNotificationProvider to publish first. The HONOR
            // field log showed 0 notifications even after playback was READY.
            delay(if (nativeMediaCardFallback.rescueActive) 0L else 450L)
            nativeMediaCardFallback.reconcile(
                mediaSession,
                player,
                ::mediaNotificationProvider.isInitialized &&
                    mediaNotificationProvider.latest != null,
            )
        }
    }

    // ArchiveTune's important second half: Activity only BINDS, but the
    // playback service explicitly becomes STARTED once audio is requested.
    // Without this step a bound-only service could be destroyed as soon as
    // MainActivity.onStop() unbinds on the way to the launcher.
    private var playbackServiceStartIssued = false

    private fun ensurePlaybackServiceStarted() {
        if (playbackServiceStartIssued ||
            !::player.isInitialized ||
            player.currentMediaItem == null ||
            !player.playWhenReady ||
            player.playbackState !in setOf(Player.STATE_BUFFERING, Player.STATE_READY)
        ) return

        try {
            // Normal started service, NOT a generic notification/FGS.
            // Media3 owns promotion with the actual MediaStyle notification.
            playbackServiceStartIssued = startService(
                Intent(this, MusicService::class.java),
            ) != null
        } catch (error: Exception) {
            reportRecoverableException(
                "MusicService", "start persistent media playback service", error,
            )
        }
    }

    private val togetherRuntime =
        TogetherSessionRuntime { operation, error ->
            reportRecoverableException("MusicService", operation, error)
        }
    val togetherSessionState = togetherRuntime.sessionState
    private val togetherGuestControl = TogetherGuestControlCoordinator()

    private val togetherSessionController by lazy(LazyThreadSafetyMode.NONE) {
        TogetherSessionController(
            runtime = togetherRuntime,
            mainScopeProvider = { scope },
            ioScopeProvider = { ioScope },
            hostId = togetherHostId,
            appNameProvider = { getString(R.string.app_name) },
            guestNameProvider = { getString(R.string.together_role_guest) },
            localIpv4Provider = ::getLocalIpv4Address,
            onlineBaseUrlProvider = {
                com.nikhil.yt.together.TogetherOnlineEndpoint.baseUrlOrNull(dataStore)
            },
            onlineTokenProvider = { TogetherOnlineCredentials.bearerTokenOrNull() },
            clientIdProvider = ::getOrCreateTogetherClientId,
            roomStateProvider = ::buildTogetherRoomState,
            onlineErrorMessage = ::togetherOnlineErrorMessage,
            onlineNotConfiguredMessage = { getString(R.string.together_online_not_configured) },
            tokenMissingMessage = { getString(R.string.together_token_missing) },
            invalidWebSocketMessage = { "Connection failed: Invalid server websocket URL" },
            invalidLinkMessage = { getString(R.string.invalid_link) },
            invalidCodeMessage = { getString(R.string.invalid_code) },
            notAllowedMessage = { getString(R.string.not_allowed) },
            hostLeftMessage = { getString(R.string.together_host_left_session) },
            networkUnavailableMessage = { getString(R.string.network_unavailable) },
            hostEventHandler = ::handleTogetherHostEvent,
            remoteStateApplier = ::applyRemoteRoomState,
            guestControlReset = { togetherGuestControl.reset() },
            guestNotice = { message, key -> showTogetherNotice(message, key) },
            stopCurrentSession = ::stopTogetherInternal,
            onOnlineFailure = ::reportException,
        )
    }

    private fun isTogetherApplyingRemote(): Boolean = togetherRuntime.applyingRemote
    private val togetherHostId: String = "host"
    private var lastTogetherNoticeAtElapsedMs: Long = 0L
    private var lastTogetherNoticeKey: String? = null

    private fun showTogetherNotice(message: String, key: String? = null) {
        val now = android.os.SystemClock.elapsedRealtime()
        val normalizedKey = key ?: message
        if (normalizedKey == lastTogetherNoticeKey && now - lastTogetherNoticeAtElapsedMs < 1200L) return
        lastTogetherNoticeKey = normalizedKey
        lastTogetherNoticeAtElapsedMs = now
        scope.launch(SilentHandler) {
            Toast.makeText(this@MusicService, message, Toast.LENGTH_SHORT).show()
        }
    }

    private suspend fun getOrCreateTogetherClientId(): String {
        val existing = dataStore.getAsync(TogetherClientIdKey)?.trim().orEmpty()
        if (existing.isNotBlank()) return existing
        val generated = java.util.UUID.randomUUID().toString()
        dataStore.edit { prefs -> prefs[TogetherClientIdKey] = generated }
        return generated
    }

    override fun onCreate() {
        super.onCreate()
        val startingAudioPrefs = PreferenceStore.snapshot() ?: emptyPreferences()
        audioQuality = startingAudioPrefs.effectiveAudioQuality()
        audioStreamPolicy = dataStore[AudioStreamPolicyKey].toEnum(AudioStreamPolicy.VISIONOS).normalizedForPlayback()
        connectivityManager = requireNotNull(getSystemService()) { "ConnectivityManager is unavailable" }
        ensureScopesActive()
        audioStreamPolicy = dataStore[AudioStreamPolicyKey]
            .toEnum(AudioStreamPolicy.VISIONOS)
            .normalizedForPlayback()
        audioClientOrder =
            AudioClientOrder.resolve(
                raw = dataStore[AudioClientOrderKey],
                legacyPolicy = audioStreamPolicy,
                legacyPreferenceExplicit = dataStore[AudioStreamPolicyKey] != null,
            )
        forceSabrAudio = dataStore[ForceSabrAudioKey] ?: false

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = getSystemService(NotificationManager::class.java)
                nm?.createNotificationChannel(
                    NotificationChannel(
                        CHANNEL_ID,
                        getString(R.string.music_player),
                        NotificationManager.IMPORTANCE_LOW
                    )
                )
            }
        } catch (e: Exception) {
            reportException(e)
        }

        // Media3 owns the notification once playback begins; idle binds remain quiet.
        val musicRenderers = createRenderersFactory()
        player =
            ExoPlayer
                .Builder(this)
                .setMediaSourceFactory(createMediaSourceFactory())
                .setLoadControl(createCapsuleLoadControl())
                .setRenderersFactory(musicRenderers)
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_LOCAL)
                .setAudioAttributes(
                    AudioAttributes
                        .Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    false,
                ).setSeekBackIncrementMs(5000)
                .setSeekForwardIncrementMs(5000)
                .setDeviceVolumeControlEnabled(true)
                .build()
                .apply {
                    addListener(this@MusicService)
                    addListener(musicRenderers)
                    sleepTimer = SleepTimer(scope, this, this@MusicService::pauseFromSleepTimer)
                    addListener(sleepTimer)
                    addAnalyticsListener(PlaybackStatsListener(false, this@MusicService))
                    addAnalyticsListener(object : AnalyticsListener {
                        override fun onAudioDecoderInitialized(
                            eventTime: AnalyticsListener.EventTime, decoderName: String,
                            initializedTimestampMs: Long, initializationDurationMs: Long,
                        ) {
                            Timber.tag("CapsuleCodec").i(
                                "music-audio-decoder id=%s codec=%s initMs=%s",
                                currentMediaItem?.mediaId ?: "unknown",
                                decoderName, initializationDurationMs,
                            )
                        }
                        override fun onDownstreamFormatChanged(
                            eventTime: AnalyticsListener.EventTime,
                            mediaLoadData: androidx.media3.exoplayer.source.MediaLoadData,
                        ) {
                            if (mediaLoadData.trackType != C.TRACK_TYPE_AUDIO) return
                            mediaLoadData.trackFormat?.let {
                                Timber.tag("CapsuleCodec").i(
                                    "music-audio-format id=%s mime=%s bitrate=%s rate=%s channels=%s",
                                    currentMediaItem?.mediaId ?: "unknown",
                                    it.sampleMimeType ?: "unknown", it.bitrate, it.sampleRate, it.channelCount,
                                )
                            }
                        }
                        override fun onAudioUnderrun(
                            eventTime: AnalyticsListener.EventTime, bufferSize: Int,
                            bufferSizeMs: Long, elapsedSinceLastFeedMs: Long,
                        ) {
                            // A system AudioTrack underrun with tens of seconds of
                            // *Media3 source* buffer is a renderer/scheduler or
                            // audio-route event, not proof of network starvation.
                            Timber.tag("CapsuleCodec").w(
                                "music-underrun id=%s bufferMs=%s timeSinceFeedMs=%s " +
                                    "bufferedAheadMs=%d currentItemAheadMs=%d positionMs=%d loading=%s state=%d playing=%s " +
                                    "playWhenReady=%s audioFocus=%s routeConnected=%s studio=%s interactive=%s",
                                currentMediaItem?.mediaId ?: "unknown",
                                bufferSizeMs, elapsedSinceLastFeedMs,
                                totalBufferedDuration,
                                AudioBufferStallPolicy.currentItemHeadroomMs(bufferedPosition, currentPosition),
                                currentPosition,
                                isLoading, playbackState, isPlaying,
                                playWhenReady, playbackFocusController.hasFocus,
                                connectivityManager.activeNetwork != null,
                                studioSound.enabled, studioInteractive,
                            )
                        }
                    })
                    val startingStudio = readSoundStudio(startingAudioPrefs)
                    studioSound = startingStudio
                    soundStudioNeedsPcm = startingStudio.enabled || startingStudio.tempo != SoundStudioTempoVariant.NORMAL
                    setOffloadEnabled(startingAudioPrefs[AudioOffload] == true && !soundStudioNeedsPcm)
                }

        offlinePlaybackQueue = OfflinePlaybackQueue(player, scope) { items ->
            // Read each cache's key set once, instead of scanning every key for every queue entry.
            val requested = items.map { it.mediaId }.toSet()
            val cached = listOf(downloadCache, playerCache).flatMap { cache ->
                cache.keys.filter { AudioCacheIdentity.mediaId(it) in requested }
                    .filter { key ->
                        val length = if (key == AudioCacheIdentity.mediaId(key) &&
                            androidx.media3.datasource.cache.ContentMetadata.getContentLength(cache.getContentMetadata(key)) <= 0L
                        ) runBlocking { database.format(key).first()?.contentLength } else null
                        AudioCacheIdentity.isComplete(cache, key, length)
                    }.map(AudioCacheIdentity::mediaId)
            }.toSet()
            items.filter { item ->
                val uri = item.localConfiguration?.uri
                when (uri?.scheme) {
                    "content", "file" -> runCatching {
                        contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length != 0L } == true
                    }.getOrDefault(false)
                    else -> item.mediaId in cached
                }
            }
        }

        screenInteractive =
            (getSystemService(Context.POWER_SERVICE) as? PowerManager)
                ?.isInteractive
                ?: true
        registerCapsuleScreenStateReceiver()
        CapsuleVideoGuardStore.initialize(applicationContext)

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        // Protect the first audio frame, before the first asynchronous poll.
        hearingCareMaxAppVolume.value = runCatching {
            CapsuleHeadphoneRouting.appVolumeCeiling(
                audioManager, enabled = true, overrideUntilMs = 0L,
                nowMs = System.currentTimeMillis(),
            )
        }.getOrDefault(SAFE_LISTENING_RELATIVE_CEILING)
        playbackFocusController.initialize()

        mediaLibrarySessionCallback.apply {
            toggleLike = { source -> this@MusicService.toggleLike(source) }
            toggleStartRadio = ::toggleStartRadio
            toggleLibrary = ::toggleLibrary
        }
        mediaSession =
            MediaLibrarySession
                .Builder(this, player, mediaLibrarySessionCallback)
                .setSessionActivity(
                    PendingIntent.getActivity(
                        this,
                        0,
                        Intent(this, MainActivity::class.java),
                        PendingIntent.FLAG_IMMUTABLE,
                    ),
                ).setBitmapLoader(
                    // Wrapped, because the session, the notification and whatever the OEM builds on
                    // top of them each ask for the same artwork. Without a cache in front, one track
                    // change is several identical loads.
                    sessionArtworkLoader,
                )
                .build()
        // Register Media3's notification provider before exposing the session.
        mediaNotificationProvider = CapsuleMediaNotificationProvider(
            context = this,
            smallIconRes = R.drawable.ic_capsule_monochrome,
        )
        setMediaNotificationProvider(mediaNotificationProvider)
        // One session for app, system and external media controllers.
        if (!isSessionAdded(mediaSession)) addSession(mediaSession)
        
        updateNotification()
        player.repeatMode = REPEAT_MODE_OFF

        val sessionToken = SessionToken(this, ComponentName(this, MusicService::class.java))
        val controllerFuture = MediaController.Builder(this, sessionToken).buildAsync()
        controllerFuture.addListener({ controllerFuture.get() }, MoreExecutors.directExecutor())
        scope.launch(Dispatchers.IO) {
            val prefs = dataStore.data.first()
            val repeatMode = prefs[RepeatModeKey] ?: REPEAT_MODE_OFF
            val volume = (prefs[PlayerVolumeKey] ?: 1f).coerceIn(0f, 1f)
            val offload = prefs[AudioOffload] ?: false
            withContext(Dispatchers.Main) {
                player.repeatMode = repeatMode
                playerVolume.value = volume
                updateAudioOffload(offload)
            }
        }

        connectivityObserver = NetworkConnectivityObserver(this)

        dataStore.data
            .map { prefs ->
                val policy =
                    prefs[AudioStreamPolicyKey]
                        .toEnum(AudioStreamPolicy.VISIONOS)
                        .normalizedForPlayback()
                val quality = prefs.effectiveAudioQuality()
                val clientOrder =
                    AudioClientOrder.resolve(
                        raw = prefs[AudioClientOrderKey],
                        legacyPolicy = policy,
                        legacyPreferenceExplicit = prefs[AudioStreamPolicyKey] != null,
                    )
                Triple(policy, quality, clientOrder) to (prefs[ForceSabrAudioKey] ?: false)
            }
            .distinctUntilChanged()
            .collect(scope) { (audioSettings, forceSabr) ->
                val (policy, quality, clientOrder) = audioSettings
                if (
                    policy != audioStreamPolicy ||
                    quality != audioQuality ||
                    clientOrder != audioClientOrder ||
                    forceSabr != forceSabrAudio
                ) {
                    audioStreamPolicy = policy
                    audioQuality = quality
                    weakRoute.clear()
                    audioClientOrder = clientOrder
                    forceSabrAudio = forceSabr
                    reloadAudioResolveConfig(
                        clientOrder.firstOrNull() ?: policy.playbackClientOverrideId,
                    )
                }
            }

        // Only the opted-in, currently selected YouTube audio item may
        // request SponsorBlock. Changing selection cancels the old lookup.
        combine(
            dataStore.data.map { it[SponsorBlockAudioKey] ?: false }.distinctUntilChanged(),
            combine(currentMediaMetadata, videoPlaybackState, togetherSessionState) { metadata, video, together ->
                metadata?.id?.takeIf { id ->
                    !(video.mediaId == id && video.preferredMode == CapsulePlaybackMode.VIDEO) &&
                        together is com.nikhil.yt.together.TogetherSessionState.Idle
                }
            }.distinctUntilChanged(),
            connectivityObserver.networkStatus,
        ) { enabled, id, online -> Triple(enabled, id, online) }
            .distinctUntilChanged()
            .collectLatest(scope) { (enabled, id, online) ->
                if (!enabled || id == null || !AudioSponsorBlock.isYouTubeId(id)) {
                    _audioLyricsIntro.value = null
                    return@collectLatest
                }
                if (_audioLyricsIntro.value?.mediaId != id) _audioLyricsIntro.value = null
                // Never compete with startup resolution or request data for
                // a paused queue item. Lookup starts after actual playback.
                sponsorBlockPlaying.first { it }
                if (player.currentMediaItem?.mediaId != id || isCurrentCapsuleVideoItem() ||
                    isCompanionVideoRequested()) return@collectLatest
                val segments = sponsorBlock.segments(id, online)
                if (segments.isEmpty()) return@collectLatest
                val skipped = mutableSetOf<AudioSponsorSegment>()
                while (true) {
                    sponsorBlockPlaying.first { it }
                    if (player.currentMediaItem?.mediaId != id) break
                    if (player.isPlaying && player.isCurrentMediaItemSeekable &&
                        !isCurrentCapsuleVideoItem() && !isCompanionVideoRequested() &&
                        togetherSessionState.value is com.nikhil.yt.together.TogetherSessionState.Idle
                    ) {
                        val duration = player.duration
                        val position = player.currentPosition
                        // Keep the real player position. Only expose a verified
                        // leading non-music segment for lyrics edition matching.
                        _audioLyricsIntro.value = audioLyricsIntro(id, segments, duration)
                        val next = audioSponsorTarget(segments, skipped, duration, position)
                        if (next != null) {
                            skipped.add(next)
                            timber.log.Timber.tag("SponsorBlock").d("skip durationMs=%d", next.endMs - position)
                            player.seekTo(next.endMs)
                        }
                        if (duration > 0L && segments.none {
                            it !in skipped && kotlin.math.abs(it.durationMs - duration) <= 1000L
                        }) break
                    }
                    val position = player.currentPosition
                    val speed = player.playbackParameters.speed.coerceAtLeast(0.1f)
                    val nextStart = segments.asSequence().filter { it !in skipped && it.startMs > position }
                        .minOfOrNull { it.startMs }
                    val wait = nextStart?.let { ((it - position) / speed).toLong() - 100L } ?: 300L
                    // Even at increased playback speed, do not step over a
                    // short (500ms) segment before the next boundary check.
                    val maximumPollMs = (300f / speed).toLong().coerceIn(40L, 300L)
                    delay(wait.coerceIn(minOf(100L, maximumPollMs), maximumPollMs))
                }
            }

        // Changing the Content kill switch revokes external streaming immediately.
        dataStore.data
            .map { it[ExperimentalSourcesEnabledKey] ?: false }
            .distinctUntilChanged()
            .collect(scope) { enabled ->
                if (!enabled &&
                    player.currentMediaItem?.mediaId?.startsWith(EXPERIMENTAL_MEDIA_PREFIX) == true &&
                    player.currentMediaItem?.mediaId?.startsWith("capsule-open:offline:") != true
                ) {
                    player.stop()
                    player.clearMediaItems()
                    currentMediaMetadata.value = null
                }
            }

        scope.launch {
            downloadUtil.downloads.map { entries -> entries.mapValues { it.value.state } }.distinctUntilChanged().collect {
                offlinePlaybackQueue.refresh()
            }
        }

        scope.launch {
            var wasConnected: Boolean? = null
            var offlineProjectionJob: Job? = null
            connectivityObserver.networkStatus.collect { isConnected ->
                // Some VPNs revalidate the existing Android Network rather than replace it.
                // Clear only advisory route history after a real offline -> online transition.
                if (wasConnected == false && isConnected) {
                    com.nikhil.yt.playback.audio.AudioAccessGate.discipline.onNetworkChanged()
                }
                wasConnected = isConnected
                isNetworkConnected.value = isConnected
                offlineProjectionJob?.cancel()
                if (isConnected) {
                    offlinePlaybackQueue.connectivityChanged(true)
                } else {
                    // Brief handoffs must not replace the queue or change the selected song.
                    offlineProjectionJob = scope.launch {
                        delay(5_000L)
                        if (!connectivityObserver.isCurrentlyConnected()) offlinePlaybackQueue.connectivityChanged(false)
                    }
                }
                playbackRecoveryCoordinator.onConnectivityChanged(isConnected)
                // BUFFERING may begin before the connectivity observer emits its first value.
                // Arm or cancel the stall check when the actual route status arrives.
                updateAudioBufferStallWatch()
            }
        }

        scope.launch {
            var previousRoute: com.nikhil.yt.utils.NetworkConnectivityObserver.Route? = null

            connectivityObserver.activeRoute.collect { route ->
                if (route == null) return@collect

                val previous = previousRoute
                previousRoute = route
                if (previous == null || previous == route) return@collect

                /*
                 * Wi-Fi/mobile/VPN hand-off: signed media URLs, anonymous
                 * visitor state and anti-bot cooldowns belong to the previous
                 * route. Cancel obsolete prefetches and make the next explicit
                 * retry resolve once through the new route. Do not auto-play:
                 * the user remains in control after an error.
                 */
                Timber.tag("MusicService").i("Default network or proxy changed; resetting playback route")
                streamRetryJob?.cancel()
                streamRetryJob = null
                // Which edges answer, and whether this route is served at all, are properties of
                // the route rather than of the app.
                audioCdnHostHealth.forget()
                weakRoute.clear()
                // Idle connections from the previous default network are not
                // valid candidates for the next signed-stream request.
                // TLS close can write close_notify on the socket (Android 17
                // Conscrypt). Never retire even an idle pool on the player looper.
                withContext(Dispatchers.IO) { audioCdnConnectionPool.evictAll() }
                authWallDetector.forget()
                audioCdnConnectionLedger.forget()
                audioCdnRedirectTargets.forgetAll()
                AudioCdnSessionStats.forget()
                audioResolveCoordinator.invalidatePolicy(
                    invalidatePrefetch = true,
                    onInvalidate = playbackUrlCache::clear,
                )
                playbackRecoveryCoordinator.clearRetryBudget()

                withContext(Dispatchers.IO) {
                    CapsuleAudioEngine.onNetworkChanged()
                }
            }
        }

        // The OS volume can change through the hardware buttons while this
        // app is playing. Check only occasionally and ramp gain changes to
        // avoid zipper clicks; no microphone/network/health-data collection.
        scope.launch {
            while (isActive) {
                // Keep the cap up to date even while paused: resuming must not
                // briefly play at an unguarded volume before the next poll.
                // Always on, including after restoring legacy disabled/override preferences.
                val target = runCatching {
                    CapsuleHeadphoneRouting.appVolumeCeiling(
                        audioManager, enabled = true, overrideUntilMs = 0L,
                        nowMs = System.currentTimeMillis(),
                    )
                }.getOrDefault(SAFE_LISTENING_RELATIVE_CEILING)
                val from = hearingCareMaxAppVolume.value
                if (kotlin.math.abs(from - target) > 0.002f) {
                    for (step in 1..8) {
                        hearingCareMaxAppVolume.value =
                            from + (target - from) * (step / 8f)
                        delay(22L)
                    }
                }
                delay(if (player.isPlaying) 1500L else 2500L)
            }
        }

        val baseVolumeFlow = combine(playerVolume, normalizeFactor, audioFocusVolumeFactor) { level, gain, focus ->
            level * gain * focus
        }
        combine(baseVolumeFlow, hearingCareMaxAppVolume, soundStudioTransitionFactor, playbackFadeFactor) {
            base, ceiling, transition, fade ->
            // The two players cap their levels before applying complementary fades.
            hearingCareOutputVolume(base * transition, ceiling, fade)
        }.collectLatest(scope) { protectedVolume ->
            effectiveAudioVolume = protectedVolume
            player.volume = if (videoAudioOwned || videoReturnGapActive) 0f else protectedVolume
            videoCompanion?.setVolume(protectedVolume)
        }

        playerVolume.debounce(1000).collect(ioScope) { volume ->
            dataStore.edit { settings ->
                settings[PlayerVolumeKey] = volume
            }
        }

        currentSong.debounce(300).collect(scope) { song ->
            updateNotification()
            if (song != null && player.playWhenReady && player.playbackState == Player.STATE_READY) {
                discordPresenceOwner.ensure()
            } else {
                discordPresenceOwner.stop()
            }
        }

        dataStore.data
            .map { it[SkipSilenceKey] ?: false }
            .distinctUntilChanged()
            .collectLatest(scope) {
                player.skipSilenceEnabled = it
            }

        dataStore.data
            .map { it[PauseOnDeviceMuteKey] ?: ReleasePlaybackDefaults.pauseOnMute }
            .distinctUntilChanged()
            .collectLatest(scope) { enabled ->
                pauseOnDeviceMuteEnabled = enabled
                if (!enabled) {
                    wasAutoPausedByDeviceMute = false
                } else {
                    handleDeviceMuteStateChanged()
                }
            }

        dataStore.data
            .map { it[AutoStartOnBluetoothKey] ?: false }
            .distinctUntilChanged()
            .collectLatest(scope) { enabled ->
                autoStartOnBluetoothEnabled = enabled
                if (enabled) {
                    registerBluetoothReceiver()
                } else {
                    unregisterBluetoothReceiver()
                }
            }

        dataStore.data
            .map { it[AudioOffload] ?: false }
            .distinctUntilChanged()
            .collectLatest(scope) { enabled ->
                updateAudioOffload(enabled)
                if (enabled) {
                    val skipSilenceEnabled = dataStore.get(SkipSilenceKey, false)
                    if (skipSilenceEnabled) {
                        dataStore.edit { it[SkipSilenceKey] = false }
                        player.skipSilenceEnabled = false
                    }
                    val crossfadeSeconds = dataStore.get(AudioCrossfadeDurationKey, 0)
                    if (crossfadeSeconds != 0) {
                        dataStore.edit { it[AudioCrossfadeDurationKey] = 0 }
                    }
                }
            }
        
        dataStore.data
            .map { (it[AudioCrossfadeDurationKey] ?: 0) * 1000 }
            .distinctUntilChanged()
            .collectLatest(scope) {
                crossfadeDurationMs.value = if (karaokeRouter.enabled()) 0 else it
                // Crossfade requires software mixing, so offload must stop immediately.
                updateAudioOffload(dataStore.get(AudioOffload, false))
            }

        crossfadeAudio =
            CrossfadeAudio(
                player = player,
                database = database,
                crossfadeDurationMs = crossfadeDurationMs,
                playbackFadeFactor = playbackFadeFactor,
                playerVolume = playerVolume,
                hearingCareMaxAppVolume = hearingCareMaxAppVolume,
                audioFocusVolumeFactor = audioFocusVolumeFactor,
                audioNormalizationEnabled = audioNormalizationEnabled,
                maxSafeGainFactor = maxSafeGainFactor,
                overlapTempo = { studioPlaybackParameters(studioSound) },
                overlapPlayerFactory = {
                    val overlapRenderers = createRenderersFactory()
                    ExoPlayer
                        .Builder(this)
                        .setMediaSourceFactory(createMediaSourceFactory())
                        .setLoadControl(createCapsuleLoadControl())
                        .setRenderersFactory(overlapRenderers)
                        .setHandleAudioBecomingNoisy(false)
                        .setWakeMode(C.WAKE_MODE_LOCAL)
                        .setAudioAttributes(
                            AudioAttributes
                                .Builder()
                                .setUsage(C.USAGE_MEDIA)
                                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                                .build(),
                            false,
                        ).setSeekBackIncrementMs(10000)
                        .setSeekForwardIncrementMs(10000)
                        .build().apply { addListener(overlapRenderers) }
                },
            ).also { it.start(scope) }

        lyricsPreloadManager = LyricsPreloadManager(
            context = this,
            database = database,
            networkConnectivity = connectivityObserver,
        )

        // Track analysis updates the graph only. It must never cancel a user-initiated
        // clock transition or mutate the speed/pitch of an already playing version.
        combine(
            dataStore.data.map(::readSoundStudio).distinctUntilChanged(),
            currentMediaMetadata.map { it?.id }.distinctUntilChanged(),
            studioTrackPlans,
        ) { sound, id, plans -> if (sound.adaptive) plans[id]?.levelsMb.orEmpty() else emptyList() }
            .distinctUntilChanged()
            .collectLatest(scope) { studioAutoCurve.value = it }

        dataStore.data.map(::readSoundStudio).distinctUntilChanged()
            .collectLatest(scope) { sound ->
                val playbackParams = studioPlaybackParameters(sound)
                val paramChange = player.playbackParameters != playbackParams
                val needsPcm = sound.enabled || sound.tempo != SoundStudioTempoVariant.NORMAL
                val pcmChanged = soundStudioNeedsPcm != needsPcm
                val fadeTempo = paramChange && player.isPlaying
                try {
                    if (fadeTempo) {
                        for (factor in listOf(0.82f, 0.54f, 0.26f)) {
                            soundStudioTransitionFactor.value = factor
                            delay(12L)
                        }
                    }
                    // The PCM processor ramps changes itself in the sample domain.
                    studioSound = sound
                    if (paramChange && !needsPcm) player.playbackParameters = playbackParams
                    if (pcmChanged || paramChange) {
                        val offload = dataStore.get(AudioOffload, false)
                        soundStudioNeedsPcm = needsPcm
                        updateAudioOffload(offload)
                    }
                    if (paramChange && needsPcm) player.playbackParameters = playbackParams
                    if (paramChange) videoCompanion?.player?.playbackParameters = playbackParams
                    if (fadeTempo) {
                        for (factor in listOf(0.42f, 0.60f, 0.78f, 0.91f, 1f)) {
                            soundStudioTransitionFactor.value = factor
                            delay(18L)
                        }
                    }
                } finally {
                    soundStudioTransitionFactor.value = 1f
                }
            }

        combine(
            currentMediaMetadata,
            currentFormat,
            freshlyResolvedLoudnessVersion,
            dataStore.data
                .map { it[AudioNormalizationKey] ?: ReleasePlaybackDefaults.normalization }
                .distinctUntilChanged(),
        ) { metadata, format, _, normalizeAudio ->
            val fresh = metadata?.id?.let(freshlyResolvedLoudness::get)
            val stored =
                TrackLoudness(
                    loudnessDb = format?.loudnessDb,
                    perceptualLoudnessDb = format?.perceptualLoudnessDb,
                )
            (fresh?.takeIf { it.preferredValue != null } ?: stored) to normalizeAudio
        }.distinctUntilChanged().collectLatest(scope) { (loudness, normalizeAudio) ->
            audioNormalizationEnabled.value = normalizeAudio
            Timber.tag("AudioNormalization").d("Audio normalization enabled: $normalizeAudio")
            Timber.tag("AudioNormalization").d(
                "Resolved loudnessDb: ${loudness.loudnessDb}, " +
                    "perceptualLoudnessDb: ${loudness.perceptualLoudnessDb}",
            )
            
            normalizeFactor.value =
                if (normalizeAudio) {
                    if (loudness.preferredValue != null) {
                        val factor =
                            calculateNormalizationFactor(
                                loudness = loudness,
                                maxSafeGainFactor = maxSafeGainFactor,
                            )
                        Timber.tag("AudioNormalization").i("Applying normalization factor: $factor")
                        factor
                    } else {
                        Timber.tag("AudioNormalization").d(
                            "Loudness metadata is pending or unavailable; using unity gain",
                        )
                        1f
                    }
                } else {
                    Timber.tag("AudioNormalization").d("Normalization disabled - using factor 1.0")
                    1f
                }
        }

        dataStore.data
            .map { it[DiscordTokenKey].orEmpty() to (it[EnableDiscordRPCKey] ?: true) }
            .debounce(300)
            .distinctUntilChanged()
            .collectLatest(scope) { (key, enabled) ->
                discordPresenceOwner.reconcile(
                    enabled = enabled,
                    configuredToken = key,
                )
            }

        dataStore.data
            .map { prefs ->
                (prefs[SmartTrimmerKey] ?: false) to (prefs[MaxSongCacheSizeKey] ?: 256)
            }
            .debounce(300)
            .distinctUntilChanged()
            .collectLatest(ioScope) { (enabled, maxSongCacheSizeMb) ->
                playbackCacheManager.trimToConfiguredLimit(
                    enabled = enabled,
                    maxSongCacheSizeMb = maxSongCacheSizeMb,
                )
            }

        scrobbleCoordinator.start()

        scope.launch(Dispatchers.IO) {
            if (dataStore.get(PersistentQueueKey, true)) {
                var restoredQueueSeedMediaId: String? = null
                playbackPersistence.read(PERSISTENT_QUEUE_FILE, PersistQueue::class.java)
                    ?.let { persistedQueue ->
                    restoredQueueSeedMediaId =
                        persistedQueue.items
                            .getOrNull(persistedQueue.mediaItemIndex)
                            ?.id
                            ?.trim()
                            ?.takeIf { it.isNotBlank() }
                    val restoredQueue = persistedQueue.toQueue()
                    withContext(Dispatchers.Main) {
                        playQueue(
                            queue = restoredQueue,
                            playWhenReady = false,
                        )
                    }
                }
                playbackPersistence.read(PERSISTENT_AUTOMIX_FILE, PersistQueue::class.java)
                    ?.let { persistedAutomix ->
                    val items = persistedAutomix.items.map { it.toMediaItem() }
                    withContext(Dispatchers.Main) {
                        automixRuntime.restore(
                            restoredItems = items,
                            persistedSeedMediaId = persistedAutomix.automixSeedMediaId,
                            fallbackSeedMediaId = restoredQueueSeedMediaId,
                            restoredAutoAddedMediaIds = persistedAutomix.automixAutoAddedMediaIds,
                        )
                    }
                }
                
                playbackPersistence.read(PERSISTENT_PLAYER_STATE_FILE, PersistPlayerState::class.java)
                    ?.let { playerState ->
                    delay(1000)
                    withContext(Dispatchers.Main) {
                        player.repeatMode = playerState.repeatMode
                        player.shuffleModeEnabled = playerState.shuffleModeEnabled
                        playerVolume.value = playerState.volume
                        
                        if (playerState.currentMediaItemIndex < player.mediaItemCount) {
                            player.seekTo(playerState.currentMediaItemIndex, playerState.currentPosition)
                        }
                        
                        currentMediaMetadata.value = player.currentMetadata
                        updateNotification()
                    }
                }
            }
            withContext(Dispatchers.Main) {
                queueRestoreCompleted.value = true
            }
        }

    }

    private fun ensureScopesActive() {
        if (!scopeJob.isActive) {
            scopeJob = SupervisorJob()
        }
        if (!scope.isActive) {
            scope = CoroutineScope(Dispatchers.Main + scopeJob)
        }
        if (!ioScope.isActive) {
            ioScope = CoroutineScope(Dispatchers.IO + scopeJob)
        }
    }









    fun hasAudioFocusForPlayback(): Boolean {
        return playbackFocusController.hasFocus
    }

    private fun systemMediaMuteState(): Boolean? = isSystemMediaMuted(
        volume = runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrNull(),
        explicitlyMuted = runCatching { audioManager.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrNull(),
        volumeFixed = runCatching { audioManager.isVolumeFixed }.getOrDefault(false),
    )

    private fun isDeviceMutedNow(): Boolean = systemMediaMuteState() == true

    private fun isTogetherGuestSession(): Boolean {
        val joined = togetherSessionState.value as? com.nikhil.yt.together.TogetherSessionState.Joined
        return joined?.role is com.nikhil.yt.together.TogetherRole.Guest
    }

    private fun handleDeviceMuteStateChanged() {
        if (!pauseOnDeviceMuteEnabled || isTogetherGuestSession()) {
            wasAutoPausedByDeviceMute = false
            return
        }

        // Media3's cached device volume may briefly be zero while its output
        // is being reconstructed. Only the actual Android music stream decides.
        val muted = systemMediaMuteState() ?: return
        if (muted) {
            val canPauseNow =
                player.currentMediaItem != null &&
                    player.playWhenReady &&
                    player.playbackState != Player.STATE_IDLE &&
                    player.playbackState != Player.STATE_ENDED

            if (canPauseNow) {
                wasAutoPausedByDeviceMute = true
                pausePlaybackFor("device-mute")
            }
            return
        }

        if (!wasAutoPausedByDeviceMute) return

        wasAutoPausedByDeviceMute = false
        val canResumeNow =
            player.currentMediaItem != null &&
                player.playbackState != Player.STATE_IDLE &&
                player.playbackState != Player.STATE_ENDED
        if (canResumeNow) {
            player.play()
        }
    }

    private val bluetoothReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) return
            if (!autoStartOnBluetoothEnabled) return

            val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE) ?: return

            val isAudioDevice = try {
                val majorClass = device.bluetoothClass?.majorDeviceClass
                majorClass == BluetoothClass.Device.Major.AUDIO_VIDEO ||
                    majorClass == BluetoothClass.Device.Major.WEARABLE
            } catch (_: SecurityException) {
                true
            }

            if (!isAudioDevice) return

            scope.launch {
                delay(1500)
                handleBluetoothAutoStart()
            }
        }
    }

    private fun handleBluetoothAutoStart() {
        if (isTogetherGuestSession()) return

        if (player.currentMediaItem != null &&
            player.playbackState != Player.STATE_IDLE &&
            player.playbackState != Player.STATE_ENDED
        ) {
            if (!player.playWhenReady) {
                player.play()
            }
            return
        }

        if (player.mediaItemCount > 0) {
            player.prepare()
            player.play()
        }
    }

    @Suppress("DEPRECATION")
    private fun registerBluetoothReceiver() {
        if (bluetoothReceiverRegistered) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) return

        val filter = IntentFilter(BluetoothDevice.ACTION_ACL_CONNECTED)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(bluetoothReceiver, filter, RECEIVER_EXPORTED)
        } else {
            registerReceiver(bluetoothReceiver, filter)
        }
        bluetoothReceiverRegistered = true
    }

    private fun unregisterBluetoothReceiver() {
        if (!bluetoothReceiverRegistered) return
        try {
            unregisterReceiver(bluetoothReceiver)
        } catch (error: Exception) {
            reportRecoverableException("MusicService", "unregister Bluetooth receiver", error)
        }
        bluetoothReceiverRegistered = false
    }



    private fun isKnownUnavailable(item: MediaItem): Boolean =
        (item.metadata?.unavailable == true ||
            TrackAvailability.states.value[item.mediaId] == PlaybackFailureKind.UNAVAILABLE) &&
            !hasOfflineTrack(item.mediaId)

    private fun skipOnError(allowQueueWrap: Boolean = true) {
        // Skip known unavailable entries without making extraction requests.
        // Preserve shuffle order and bound traversal even with repeat-all.
        val timeline = player.currentTimeline
        val repeatMode = if (allowQueueWrap) player.repeatMode else Player.REPEAT_MODE_OFF
        val currentIndex = player.currentMediaItemIndex
        val nextWindowIndex = nextErrorQueueIndex(
            currentIndex = currentIndex,
            itemCount = player.mediaItemCount,
            next = { index ->
                if (index == currentIndex && allowQueueWrap) player.nextMediaItemIndex
                else if (index in 0 until timeline.windowCount)
                    timeline.getNextWindowIndex(index, repeatMode, player.shuffleModeEnabled)
                else C.INDEX_UNSET
            },
            unavailable = { isKnownUnavailable(player.getMediaItemAt(it)) },
        )

        if (nextWindowIndex != null) {
            pendingErrorSkipIndex = nextWindowIndex.takeIf { it != player.currentMediaItemIndex }
            player.seekTo(nextWindowIndex, C.TIME_UNSET)
            player.prepare()
            player.play()
            return
        }

        pausePlaybackFor("queue-exhausted-after-error")
    }

    private fun stopOnError() {
        pausePlaybackFor("terminal-playback-error")
    }

    private fun handleTerminalPlaybackError(
        autoSkipAfterCdnExhaustion: Boolean = false,
        confirmedUnavailable: Boolean = false,
        allowQueueWrap: Boolean = false,
    ) {
        val mediaId = player.currentMediaItem?.mediaId
        val manualRetry = manuallyRetriedSelection ==
            (mediaId to player.currentMediaItemIndex)
        // Respect the actual auto-skip setting and playback intent, including repeat-one.
        val autoSkipRequested = player.playWhenReady && connectivityObserver.isCurrentlyConnected() &&
            player.repeatMode != Player.REPEAT_MODE_ONE &&
            dataStore.get(AutoSkipNextOnErrorKey, ReleasePlaybackDefaults.autoSkipOnError)
        val queueSkipAllowed = mayAutoSkipAfterTerminalFailure(
            autoSkipRequested = autoSkipRequested,
            rejectedStream = !confirmedUnavailable && mediaId != null && queueSkipBlockedForMediaId == mediaId,
            manualRetry = !confirmedUnavailable && manualRetry,
            exhaustedItemRecovery = autoSkipAfterCdnExhaustion,
            routeBlocked = authWallDetector.isRouteWide() ||
                com.nikhil.yt.playback.audio.AudioAccessGate.discipline.stopFor() != null ||
                CapsuleAudioEngine.playbackBlockedExceptionOrNull() != null,
        )
        Timber.tag("PlaybackRecovery").i(
            "terminal-skip-policy id=%s requested=%s allowed=%s exhausted=%s manual=%s",
            mediaId, autoSkipRequested, queueSkipAllowed, autoSkipAfterCdnExhaustion, manualRetry,
        )
        // A confirmed catalogue verdict is not a transient route failure.
        // Known unavailable entries can be traversed without any extra requests;
        // still keep the consecutive-error circuit for newly failing items.
        val decision = playbackRecoveryCoordinator.recordTerminalFailure(
            mediaId = mediaId,
            autoSkipEnabled = queueSkipAllowed,
        )
        if (manualRetry) manuallyRetriedSelection = null

        if (decision.circuitOpenedNow) {
            Timber.tag("MusicService").e(
                "Playback failure circuit opened after %d tracks; queue traversal stopped at id=%s",
                decision.failureCount,
                mediaId,
            )
            Toast.makeText(
                this,
                getString(
                    if (authWallDetector.isRouteWide()) {
                        R.string.error_auth_wall_route
                    } else {
                        R.string.error_too_many_failed_tracks
                    },
                ),
                Toast.LENGTH_LONG,
            ).show()
        } else if (!decision.mayAutoSkip) {
            Timber.tag("MusicService").w(
                "Playback failure circuit suppressed another skip id=%s count=%d open=%s",
                mediaId,
                decision.failureCount,
                decision.circuitOpen,
            )
        }

        when (decision.action) {
            TerminalPlaybackAction.SKIP -> skipOnError(allowQueueWrap)
            TerminalPlaybackAction.STOP -> stopOnError()
        }
    }

    /**
     * HONOR MagicOS and some Android media surfaces prefer actual artwork
     * bytes in the active Media3 session over a remote image URI.
     * Image loading and JPEG encoding happen off the playback thread.
     *
     * The replacement has exactly the same media ID, URI and cache key. Never
     * reset playback, seek, prepare or rebuild the audio/video source here.
     */
    // The platform notification and HONOR Magic Capsule read Media3's
    // current MediaItem metadata (title, artist, artworkUri) through the real
    // MediaLibrarySession. Don't asynchronously encode 400 KiB of JPEG and
    // replace the *playing* MediaItem just to publish cover bytes: replacing
    // its timeline can invalidate a running source on some Media3/OEM builds.
    // CacheBitmapLoader already supplies bitmap data to system controllers.

    private fun updateNotification() {
        try {
            val customLayout = listOf(
                CommandButton
                    .Builder()
                    .setDisplayName(
                        getString(
                            if (currentSong.value?.song?.liked == true) {
                                R.string.action_remove_like
                            } else {
                                R.string.action_like
                            },
                        ),
                    )
                    .setIconResId(if (currentSong.value?.song?.liked == true) R.drawable.favorite else R.drawable.favorite_border)
                    .setSessionCommand(CommandToggleLike)
                    .setEnabled(currentSong.value != null)
                    .build(),
                CommandButton
                    .Builder()
                    .setDisplayName(
                        getString(
                            when (player.repeatMode) {
                                REPEAT_MODE_OFF -> R.string.repeat_mode_off
                                REPEAT_MODE_ONE -> R.string.repeat_mode_one
                                REPEAT_MODE_ALL -> R.string.repeat_mode_all
                                else -> R.string.repeat_mode_off
                            },
                        ),
                    ).setIconResId(
                        when (player.repeatMode) {
                            REPEAT_MODE_OFF -> R.drawable.repeat
                            REPEAT_MODE_ONE -> R.drawable.repeat_one_on
                            REPEAT_MODE_ALL -> R.drawable.repeat_on
                            else -> R.drawable.repeat
                        },
                    ).setSessionCommand(CommandToggleRepeatMode)
                    .build(),
                CommandButton
                    .Builder()
                    .setDisplayName(getString(if (player.shuffleModeEnabled) R.string.action_shuffle_off else R.string.action_shuffle_on))
                    .setIconResId(if (player.shuffleModeEnabled) R.drawable.shuffle_on else R.drawable.shuffle)
                    .setSessionCommand(CommandToggleShuffle)
                    .build(),
                CommandButton.Builder()
                    .setDisplayName(getString(R.string.start_radio))
                    .setIconResId(R.drawable.radio)
                    .setSessionCommand(CommandToggleStartRadio)
                    .setEnabled(currentSong.value != null)
                    .build(),
            )
            mediaSession.setCustomLayout(customLayout)
        } catch (e: Exception) {
            reportException(e)
        }
    }

    fun refreshPlaybackNotification() {
        updateNotification()
        // Explicitly supported refresh after POST_NOTIFICATIONS permission grant.
        triggerNotificationUpdate()
    }







    internal fun hasOfflineTrack(id: String): Boolean =
        AudioCacheIdentity.isComplete(downloadCache, id)

    fun playQueue(
        queue: Queue,
        playWhenReady: Boolean = true,
    ) {
        if (queue.preloadItem?.id?.startsWith(EXPERIMENTAL_MEDIA_PREFIX) == true &&
            queue.preloadItem?.id?.startsWith("capsule-open:offline:") != true &&
            !dataStore.get(ExperimentalSourcesEnabledKey, false)
        ) return
        val joined = togetherSessionState.value as? com.nikhil.yt.together.TogetherSessionState.Joined
        if (!isTogetherApplyingRemote() && joined?.role is com.nikhil.yt.together.TogetherRole.Guest) {
            if (!joined.roomState.settings.allowGuestsToControlPlayback) {
                showTogetherNotice(getString(R.string.not_allowed), key = "GUEST_PLAYQUEUE_DISABLED")
                return
            }
            ensureScopesActive()
            scope.launch(SilentHandler) {
                val initialStatus =
                    withContext(Dispatchers.IO) {
                        queue.getInitialStatus()
                            .filterExplicit(dataStore.get(HideExplicitKey, false))
                            
                    }

                val targetItem =
                    initialStatus.items.getOrNull(initialStatus.mediaItemIndex)
                        ?: queue.preloadItem?.toMediaItem()

                val meta = targetItem?.metadata
                val trackId =
                    meta?.id?.trim().orEmpty().ifBlank {
                        targetItem?.mediaId?.trim().orEmpty()
                    }
                if (trackId.isBlank()) {
                    showTogetherNotice(getString(R.string.not_allowed), key = "GUEST_PLAYQUEUE_NO_TRACK")
                    return@launch
                }

                val track =
                    com.nikhil.yt.together.TogetherTrack(
                        id = trackId,
                        title = meta?.title ?: trackId,
                        artists = meta?.artists?.map { it.name }.orEmpty(),
                        durationSec = meta?.duration ?: -1,
                        thumbnailUrl = meta?.thumbnailUrl,
                    )

                val ops =
                    com.nikhil.yt.together.TogetherGuestPlaybackPlanner.planPlayTrackNow(
                        roomState = joined.roomState,
                        track = track,
                        positionMs = initialStatus.position,
                        playWhenReady = playWhenReady,
                    )

                if (ops.isEmpty()) {
                    showTogetherNotice(getString(R.string.not_allowed), key = "GUEST_PLAYQUEUE_BLOCKED")
                    return@launch
                }

                showTogetherNotice(getString(R.string.together_requesting_song_change), key = "GUEST_PLAYQUEUE_REQUEST")
                ops.forEach { op ->
                    when (op) {
                        is com.nikhil.yt.together.TogetherGuestOp.Control -> requestTogetherControl(op.action)
                        is com.nikhil.yt.together.TogetherGuestOp.AddTrack -> requestTogetherAddTrack(op.track, op.mode)
                    }
                }
            }
            return
        }
        ensureScopesActive()
        suppressAutoPlayback = false
        queueLoadJob?.cancel()
        currentQueue = queue
        queueTitle = null
        val permanentShuffle = dataStore.get(PermanentShuffleKey, false)
        if (!permanentShuffle) {
            player.shuffleModeEnabled = false
        }
        
        clearAutomix()
        automixRuntime.seedMediaId = null
        autoAddedMediaIds.clear()
        offlinePlaybackQueue.clear()
        val selectingOffline = !connectivityObserver.isCurrentlyConnected()
        val canPreload = !selectingOffline && !(dataStore.get(HideExplicitKey, false) && queue.preloadItem?.explicit == true)
        if (canPreload) queue.preloadItem?.let { preloadItem ->
            if (preloadItem.id.startsWith(EXPERIMENTAL_MEDIA_PREFIX)) {
                // No resolved HTTPS URL exists until the asynchronous queue has loaded.
                // Never hand a "capsule-open:" placeholder URI to MediaSourceFactory.
                player.stop()
                player.clearMediaItems()
                currentMediaMetadata.value = preloadItem
            } else {
                player.setMediaItem(preloadItem.toMediaItem())
                player.prepare()
                player.playWhenReady = playWhenReady
            }
        }
        queueLoadJob = scope.launch(SilentHandler) {
            val initialStatus =
                withContext(Dispatchers.IO) {
                    val status = if (!connectivityObserver.isCurrentlyConnected()) when (queue) {
                        is YouTubeQueue -> queue.takeOfflineStatus()
                        is com.nikhil.yt.playback.queues.YouTubeAlbumRadio -> queue.takeOfflineStatus()
                        else -> queue.getInitialStatus()
                    } else queue.getInitialStatus()
                    status.filterExplicit(dataStore.get(HideExplicitKey, false))
                }
            if (currentQueue !== queue) return@launch
            // A selected YouTube video is already playing from the immediate
            // preload. Never let a late /next radio suggestion replace it.
            // YouTubeQueue anchors the status, and this service-level check
            // makes the playback invariant explicit if /next changes again.
            if (queue is YouTubeQueue && queue.preloadItem != null &&
                initialStatus.items.getOrNull(initialStatus.mediaItemIndex)?.mediaId != queue.preloadItem.id
            ) {
                Timber.tag("QueueSelection").w(
                    "Ignoring late watch-next selection that differs from the tapped item id=%s",
                    queue.preloadItem.id,
                )
                return@launch
            }
            if (initialStatus.title != null) {
                queueTitle = initialStatus.title
            }
            if (initialStatus.items.isEmpty()) {
                if (!connectivityObserver.isCurrentlyConnected()) {
                    offlinePlaybackQueue.replaceOffline(emptyList(), 0, 0L, false)
                    Toast.makeText(this@MusicService, R.string.no_offline_audio_in_queue, Toast.LENGTH_SHORT).show()
                    return@launch
                }
                val failedPreload = queue.preloadItem
                if (
                    failedPreload?.id?.startsWith(EXPERIMENTAL_MEDIA_PREFIX) == true &&
                    currentQueue === queue &&
                    player.currentMediaItem == null
                ) {
                    player.playWhenReady = false
                }
                return@launch
            }
            if (!connectivityObserver.isCurrentlyConnected()) {
                offlinePlaybackQueue.replaceOffline(initialStatus.items, initialStatus.mediaItemIndex,
                    initialStatus.position, playWhenReady)
                if (player.mediaItemCount == 0) Toast.makeText(this@MusicService,
                    R.string.no_offline_audio_in_queue, Toast.LENGTH_SHORT).show()
                return@launch
            }
            val preload = queue.preloadItem
            if (preload != null && canPreload &&
                initialStatus.items.getOrNull(initialStatus.mediaItemIndex)?.mediaId == preload.id) {
                if (preload.id.startsWith(EXPERIMENTAL_MEDIA_PREFIX)) {
                    // A complete HTTPS queue is available immediately. No YouTube metadata
                    // resolving and no late third-party look-ahead mutation.
                    if (currentQueue !== queue) return@launch
                    player.setMediaItems(initialStatus.items, initialStatus.mediaItemIndex, initialStatus.position)
                    player.prepare()
                    player.playWhenReady = playWhenReady
                } else {
                    player.addMediaItems(0, initialStatus.items.subList(0, initialStatus.mediaItemIndex))
                    player.addMediaItems(
                        initialStatus.items.subList(initialStatus.mediaItemIndex + 1, initialStatus.items.size)
                    )
                    if (player.shuffleModeEnabled) applyCurrentFirstShuffleOrder()
                }
            } else {
                val items = initialStatus.items
                val index = initialStatus.mediaItemIndex

                val windowStart = (index - 20).coerceAtLeast(0)
                val windowEnd = (index + 50).coerceAtMost(items.size)
                
                val initialChunk = items.subList(windowStart, windowEnd)
                val relativeIndex = index - windowStart
                
                player.setMediaItems(
                    initialChunk,
                    if (relativeIndex > 0) relativeIndex else 0,
                    initialStatus.position,
                )
                player.prepare()
                player.playWhenReady = playWhenReady
                if (player.shuffleModeEnabled) {
                    applyCurrentFirstShuffleOrder()
                }

                if (items.size > initialChunk.size) {
                    launch(SilentHandler) {
                        try {
                            delay(2000)
                            if (!isActive || currentQueue !== queue) return@launch

                            if (windowStart > 0) {
                                val startChunk = items.subList(0, windowStart)
                                player.addMediaItems(0, startChunk)
                            }

                            if (windowEnd < items.size) {
                                val endChunk = items.subList(windowEnd, items.size)
                                player.addMediaItems(endChunk)
                            }

                            if (player.shuffleModeEnabled) {
                                applyCurrentFirstShuffleOrder()
                            }
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Timber.e(e, "Failed to load deferred queue items")
                        }
                    }
                }
            }
        }
    }

    private fun applyCurrentFirstShuffleOrder() {
        val count = player.mediaItemCount
        if (count <= 1) return
        val currentIndex = player.currentMediaItemIndex.coerceIn(0, count - 1)
        val shuffledIndices = IntArray(count) { it }
        shuffledIndices.shuffle()
        val currentPos = shuffledIndices.indexOf(currentIndex)
        if (currentPos >= 0) {
            shuffledIndices[currentPos] = shuffledIndices[0]
        }
        shuffledIndices[0] = currentIndex
        player.setShuffleOrder(DefaultShuffleOrder(shuffledIndices, System.currentTimeMillis()))
    }

    fun startRadioSeamlessly() {
        val joined = togetherSessionState.value as? com.nikhil.yt.together.TogetherSessionState.Joined
        if (!isTogetherApplyingRemote() && joined?.role is com.nikhil.yt.together.TogetherRole.Guest) {
            if (!joined.roomState.settings.allowGuestsToControlPlayback) {
                showTogetherNotice(getString(R.string.not_allowed), key = "GUEST_RADIO_DISABLED")
                return
            }
            showTogetherNotice(getString(R.string.not_allowed), key = "GUEST_RADIO_UNSUPPORTED")
            return
        }
        suppressAutoPlayback = false
        val currentMediaMetadata = player.currentMetadata ?: return

        val currentIndex = player.currentMediaItemIndex
        val currentMediaId = currentMediaMetadata.id

        scope.launch(SilentHandler) {
            val radioQueue = YouTubeQueue(
                endpoint = WatchEndpoint(videoId = currentMediaId)
            )
            val initialStatus = withContext(Dispatchers.IO) {
                radioQueue.getInitialStatus().filterExplicit(dataStore.get(HideExplicitKey, false))
            }

            if (initialStatus.title != null) {
                queueTitle = initialStatus.title
            }

            val radioItems = initialStatus.items.filter { item ->
                item.mediaId != currentMediaId
            }
            
            if (radioItems.isNotEmpty()) {
                val itemCount = player.mediaItemCount
                
                if (itemCount > currentIndex + 1) {
                    player.removeMediaItems(currentIndex + 1, itemCount)
                }
                
                player.addMediaItems(currentIndex + 1, radioItems)
            }

            currentQueue = radioQueue
        }
    }

    fun getAutomixAlbum(albumId: String) {
        if (!dataStore.get(AutoLoadMoreKey, true) || player.repeatMode != REPEAT_MODE_OFF) return
        val seedAtRequest = player.currentMetadata?.id?.trim()?.takeIf { it.isNotBlank() }
        automixCoordinator.loadAlbum(
            albumId = albumId,
            expectedSeedMediaId = seedAtRequest,
            currentSeedProvider = {
                player.currentMetadata?.id?.trim()?.takeIf { it.isNotBlank() }
            },
        )
    }

    fun getAutomix(playlistId: String) {
        if (!dataStore.get(AutoLoadMoreKey, true) || player.repeatMode != REPEAT_MODE_OFF) return
        val seedAtRequest = player.currentMetadata?.id?.trim()?.takeIf { it.isNotBlank() }
        automixCoordinator.loadPlaylist(
            playlistId = playlistId,
            expectedSeedMediaId = seedAtRequest,
            currentSeedProvider = {
                player.currentMetadata?.id?.trim()?.takeIf { it.isNotBlank() }
            },
        )
    }

    fun addToQueueAutomix(
        item: MediaItem,
        position: Int,
    ) {
        automixCoordinator.removeAt(position)
        addToQueue(listOf(item))
    }

    fun playNextAutomix(
        item: MediaItem,
        position: Int,
    ) {
        automixCoordinator.removeAt(position)
        playNext(listOf(item))
    }

    fun clearAutomix() {
        automixCoordinator.clear()
    }

    private fun refreshAutomixForCurrentMedia() {
        if (!dataStore.get(AutoLoadMoreKey, true)) return
        if (player.repeatMode != REPEAT_MODE_OFF) return
        if (suppressAutoPlayback) return
        if (player.playbackState == STATE_IDLE || player.mediaItemCount == 0) return

        val seedMediaId = player.currentMetadata?.id?.trim()?.ifBlank { null } ?: return
        automixCoordinator.refresh(
            seedMediaId = seedMediaId,
            hideExplicit = dataStore.get(HideExplicitKey, false),
            queueIdsProvider = {
                (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }.toSet()
            },
            isRelevant = { seed ->
                player.currentMediaItem?.mediaId == seed &&
                    !suppressAutoPlayback &&
                    player.playbackState != STATE_IDLE &&
                    player.mediaItemCount > 0
            },
            noSimilarSongsMessage = { getString(R.string.error_no_similar_songs) },
            failureMessage = { getString(R.string.error_automix_failed) },
        )
    }

    fun onInfiniteQueueDisabled() {
        automixCoordinator.cancelTransientWork()
        val currentIndex = player.currentMediaItemIndex
        val idsToRemove = automixCoordinator.ownedIdsSnapshot()
        if (idsToRemove.isNotEmpty()) {
            for (i in player.mediaItemCount - 1 downTo 0) {
                if (i == currentIndex) continue
                if (player.getMediaItemAt(i).mediaId in idsToRemove) {
                    player.removeMediaItem(i)
                }
            }
        }
        automixCoordinator.clearOwnedIds()
        clearAutomix()
    }

    fun onInfiniteQueueEnabled() {
        val currentMeta = player.currentMetadata
        if (currentMeta == null) {
            automixError.value = getString(R.string.error_no_song_playing)
            return
        }

        val seedMediaId = currentMeta.id.trim().ifBlank { return }
        automixCoordinator.expandNow(
            seedMediaId = seedMediaId,
            hideExplicit = dataStore.get(HideExplicitKey, false),
            queueIdsProvider = {
                (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }.toSet()
            },
            isRelevant = { seed ->
                !suppressAutoPlayback &&
                    player.playbackState != STATE_IDLE &&
                    player.mediaItemCount > 0 &&
                    automixRuntime.seedMediaId == seed
            },
            onAddItems = { player.addMediaItems(it) },
            noSimilarSongsMessage = { getString(R.string.error_no_similar_songs) },
            failureMessage = { getString(R.string.error_automix_failed) },
        )
    }

    fun stopAndClearPlayback() {
        suppressAutoPlayback = true
        clearAutomix()
        offlinePlaybackQueue.clear()
        currentQueue = EmptyQueue
        queueLoadJob?.cancel()
        queueLoadJob = null
        queueTitle = null
        audioResolveCoordinator.cancelAll()
        prefetchScheduleJob?.cancel()
        prefetchScheduleJob = null
        playbackRecoveryCoordinator.cancelNetworkRecovery()
        currentMediaMetadata.value = null
        player.playWhenReady = false
        player.stop()
        player.clearMediaItems()
        playbackFocusController.abandonFocus()
        closeAudioEffectSession()
        playbackRecoveryCoordinator.resetFailureGuard()
    }

    fun playNext(items: List<MediaItem>) {
        val joined = togetherSessionState.value as? com.nikhil.yt.together.TogetherSessionState.Joined
        if (joined?.role is com.nikhil.yt.together.TogetherRole.Guest) {
            if (!joined.roomState.settings.allowGuestsToAddTracks) {
                return
            }
            val tracks =
                items.mapNotNull { it.metadata }.map { meta ->
                    com.nikhil.yt.together.TogetherTrack(
                        id = meta.id,
                        title = meta.title,
                        artists = meta.artists.map { it.name },
                        durationSec = meta.duration,
                        thumbnailUrl = meta.thumbnailUrl,
                    )
                }
            tracks.asReversed().forEach { track ->
                requestTogetherAddTrack(track, com.nikhil.yt.together.AddTrackMode.PLAY_NEXT)
            }
            return
        }
        suppressAutoPlayback = false
        player.addMediaItems(
            if (player.mediaItemCount == 0) 0 else player.currentMediaItemIndex + 1,
            items
        )
        player.prepare()
    }

    fun addToQueue(items: List<MediaItem>) {
        val joined = togetherSessionState.value as? com.nikhil.yt.together.TogetherSessionState.Joined
        if (joined?.role is com.nikhil.yt.together.TogetherRole.Guest) {
            if (!joined.roomState.settings.allowGuestsToAddTracks) {
                return
            }
            val tracks =
                items.mapNotNull { it.metadata }.map { meta ->
                    com.nikhil.yt.together.TogetherTrack(
                        id = meta.id,
                        title = meta.title,
                        artists = meta.artists.map { it.name },
                        durationSec = meta.duration,
                        thumbnailUrl = meta.thumbnailUrl,
                    )
                }
            tracks.forEach { track ->
                requestTogetherAddTrack(track, com.nikhil.yt.together.AddTrackMode.ADD_TO_QUEUE)
            }
            return
        }
        suppressAutoPlayback = false
        player.addMediaItems(items)
        player.prepare()
    }

    fun startTogetherHost(
        port: Int,
        displayName: String,
        settings: com.nikhil.yt.together.TogetherRoomSettings,
    ) {
        ensureScopesActive()
        togetherSessionController.startLanHost(
            port = port,
            displayName = displayName,
            settings = settings,
        )
    }

    private fun togetherOnlineErrorMessage(t: Throwable): String {
        if (t is com.nikhil.yt.together.TogetherOnlineApiException) {
            val code = t.statusCode
            return when {
                code == 404 -> getString(R.string.together_session_not_found)
                code != null && code in 500..599 -> getString(R.string.together_server_error)
                else -> t.message ?: getString(R.string.network_unavailable)
            }
        }
        val root = generateSequence(t) { it.cause }.lastOrNull() ?: t
        return when (root) {
            is UnknownHostException -> getString(R.string.together_server_unreachable)
            is ConnectException -> getString(R.string.together_server_unreachable)
            is SocketTimeoutException -> getString(R.string.together_connection_timed_out)
            is javax.net.ssl.SSLHandshakeException -> getString(R.string.together_server_unreachable)
            else -> getString(R.string.network_unavailable)
        }
    }

    fun joinTogether(
        rawLink: String,
        displayName: String,
    ) {
        ensureScopesActive()
        togetherSessionController.joinLan(
            rawLink = rawLink,
            displayName = displayName,
        )
    }

    fun leaveTogether() {
        ensureScopesActive()
        togetherSessionController.leave()
    }

    fun updateTogetherSettings(settings: com.nikhil.yt.together.TogetherRoomSettings) {
        val server = togetherRuntime.server
        val onlineHost = togetherRuntime.onlineHost
        if (server == null && onlineHost == null) return
        ioScope.launch(SilentHandler) {
            server?.updateSettings(settings)
            onlineHost?.updateSettings(settings)
        }
    }

    fun approveTogetherParticipant(participantId: String, approved: Boolean) {
        val server = togetherRuntime.server
        val onlineHost = togetherRuntime.onlineHost
        if (server == null && onlineHost == null) return
        ioScope.launch(SilentHandler) {
            server?.approveParticipant(participantId, approved)
            onlineHost?.approveParticipant(participantId, approved)
        }
    }

    fun kickTogetherParticipant(participantId: String, reason: String? = null) {
        val onlineHost = togetherRuntime.onlineHost ?: return
        ioScope.launch(SilentHandler) {
            onlineHost.kickParticipant(participantId, reason)
        }
    }

    fun banTogetherParticipant(participantId: String, reason: String? = null) {
        val onlineHost = togetherRuntime.onlineHost ?: return
        ioScope.launch(SilentHandler) {
            onlineHost.banParticipant(participantId, reason)
        }
    }

    fun requestTogetherControl(action: com.nikhil.yt.together.ControlAction) {
        val client =
            togetherRuntime.client ?: run {
                showTogetherNotice(getString(R.string.network_unavailable), key = "TOGETHER_CLIENT_MISSING")
                return
            }
        val state = togetherSessionState.value as? com.nikhil.yt.together.TogetherSessionState.Joined ?: return
        if (state.role !is com.nikhil.yt.together.TogetherRole.Guest) return
        if (!state.roomState.settings.allowGuestsToControlPlayback) {
            Timber.tag("Together").i("control blocked locally (disabled) action=${action::class.java.simpleName}")
            showTogetherNotice(getString(R.string.not_allowed), key = "GUEST_CONTROL_DISABLED_LOCAL")
            return
        }
        val now = android.os.SystemClock.elapsedRealtime()
        if (!togetherGuestControl.registerOutgoing(action, now, togetherRuntime.isOnlineSession)) return

        client.requestControl(state.sessionId, action)
    }

    fun requestTogetherAddTrack(
        track: com.nikhil.yt.together.TogetherTrack,
        mode: com.nikhil.yt.together.AddTrackMode,
    ) {
        val client = togetherRuntime.client ?: return
        val state = togetherSessionState.value as? com.nikhil.yt.together.TogetherSessionState.Joined ?: return
        if (state.role !is com.nikhil.yt.together.TogetherRole.Guest) return
        if (!state.roomState.settings.allowGuestsToAddTracks) {
            Timber.tag("Together").i("add blocked locally (disabled) mode=$mode trackId=${track.id}")
            showTogetherNotice(getString(R.string.not_allowed), key = "GUEST_ADD_DISABLED_LOCAL")
            return
        }
        client.requestAddTrack(state.sessionId, track, mode)
    }

    private suspend fun handleTogetherHostEvent(
        event: com.nikhil.yt.together.TogetherServerEvent,
        currentSettings: suspend () -> com.nikhil.yt.together.TogetherRoomSettings,
    ) {
        when (event) {
            is com.nikhil.yt.together.TogetherServerEvent.ControlRequested -> {
                val settings = currentSettings()
                if (!settings.allowGuestsToControlPlayback) return
                applyHostControl(event.request.action)
            }

            is com.nikhil.yt.together.TogetherServerEvent.AddTrackRequested -> {
                val settings = currentSettings()
                if (!settings.allowGuestsToAddTracks) return
                applyHostAddTrack(event.request.track, event.request.mode)
            }

            is com.nikhil.yt.together.TogetherServerEvent.Error -> {
                val current = togetherSessionState.value
                if (current is com.nikhil.yt.together.TogetherSessionState.Idle) return
                togetherSessionState.value =
                    com.nikhil.yt.together.TogetherSessionState.Error(
                        message = event.message,
                        recoverable = true,
                    )
                ioScope.launch(SilentHandler) { stopTogetherInternal() }
            }

            else -> Unit
        }
    }

    private suspend fun applyHostControl(action: com.nikhil.yt.together.ControlAction) {
        withContext(Dispatchers.Main) {
            when (action) {
                com.nikhil.yt.together.ControlAction.Play -> {
                    if (!player.playWhenReady) {
                        player.prepare()
                        player.playWhenReady = true
                    }
                }

                com.nikhil.yt.together.ControlAction.Pause -> {
                    if (player.playWhenReady) {
                        player.playWhenReady = false
                    }
                }

                is com.nikhil.yt.together.ControlAction.SeekTo -> {
                    player.seekTo(action.positionMs.coerceAtLeast(0L))
                    player.prepare()
                }

                com.nikhil.yt.together.ControlAction.SkipNext -> {
                    if (player.hasNextMediaItem()) {
                        player.seekToNext()
                        player.prepare()
                        player.playWhenReady = true
                    }
                }

                com.nikhil.yt.together.ControlAction.SkipPrevious -> {
                    if (player.hasPreviousMediaItem()) {
                        player.seekToPrevious()
                        player.prepare()
                        player.playWhenReady = true
                    }
                }

                is com.nikhil.yt.together.ControlAction.SeekToTrack -> {
                    val trackId = action.trackId.trim()
                    if (trackId.isNotBlank()) {
                        val idx =
                            player.mediaItems.indexOfFirst {
                                val metaId = it.metadata?.id
                                it.mediaId == trackId || metaId == trackId
                            }
                        if (idx >= 0 && idx < player.mediaItemCount) {
                            player.seekTo(idx, action.positionMs.coerceAtLeast(0L))
                            player.prepare()
                        }
                    }
                }

                is com.nikhil.yt.together.ControlAction.SeekToIndex -> {
                    val idx = action.index.coerceAtLeast(0)
                    if (idx < player.mediaItemCount) {
                        player.seekTo(idx, action.positionMs.coerceAtLeast(0L))
                        player.prepare()
                    }
                }

                is com.nikhil.yt.together.ControlAction.SetRepeatMode -> {
                    if (player.repeatMode != action.repeatMode) {
                        player.repeatMode = action.repeatMode
                    }
                }

                is com.nikhil.yt.together.ControlAction.SetShuffleEnabled -> {
                    if (player.shuffleModeEnabled != action.shuffleEnabled) {
                        player.shuffleModeEnabled = action.shuffleEnabled
                    }
                }
            }
        }
    }

    private suspend fun applyHostAddTrack(
        track: com.nikhil.yt.together.TogetherTrack,
        mode: com.nikhil.yt.together.AddTrackMode,
    ) {
        val mediaItem = track.toMediaMetadata().toMediaItem()
        withContext(Dispatchers.Main) {
            when (mode) {
                com.nikhil.yt.together.AddTrackMode.PLAY_NEXT -> playNext(listOf(mediaItem))
                com.nikhil.yt.together.AddTrackMode.ADD_TO_QUEUE -> addToQueue(listOf(mediaItem))
            }
        }
    }

    private suspend fun buildTogetherRoomState(
        sessionId: String,
        hostId: String,
    ): com.nikhil.yt.together.TogetherRoomState {
        return withContext(Dispatchers.Main) {
            val tracks =
                player.mediaItems.mapNotNull { it.metadata }.map { meta ->
                    com.nikhil.yt.together.TogetherTrack(
                        id = meta.id,
                        title = meta.title,
                        artists = meta.artists.map { it.name },
                        durationSec = meta.duration,
                        thumbnailUrl = meta.thumbnailUrl,
                    )
                }

            val queueHash = com.nikhil.yt.utils.md5(tracks.joinToString(separator = "|") { it.id })

            com.nikhil.yt.together.TogetherRoomState(
                sessionId = sessionId,
                hostId = hostId,
                settings = com.nikhil.yt.together.TogetherRoomSettings(),
                participants = emptyList(),
                queue = tracks,
                queueHash = queueHash,
                currentIndex = player.currentMediaItemIndex.coerceAtLeast(0),
                isPlaying = player.playWhenReady && player.playbackState != Player.STATE_ENDED,
                positionMs = player.currentPosition.coerceAtLeast(0L),
                repeatMode = player.repeatMode,
                shuffleEnabled = player.shuffleModeEnabled,
                sentAtElapsedRealtimeMs = android.os.SystemClock.elapsedRealtime(),
            )
        }
    }

    private suspend fun applyRemoteRoomState(state: com.nikhil.yt.together.TogetherRoomState) {
        val pid = togetherRuntime.selfParticipantId ?: return
        val now = android.os.SystemClock.elapsedRealtime()

        val reconcileDecision = togetherGuestControl.reconcile(state, now)
        if (reconcileDecision.notifySongChangeFailure) {
            showTogetherNotice(getString(R.string.together_song_change_failed), key = "GUEST_SEEK_TIMEOUT")
        }
        if (!reconcileDecision.applyRemoteState) return

        val lastSentAt = togetherRuntime.lastAppliedRoomStateSentAtElapsedMs
        val sentAt = state.sentAtElapsedRealtimeMs
        if (sentAt > 0L && lastSentAt > 0L && sentAt <= lastSentAt) return

        val offset = if (togetherRuntime.isOnlineSession) 0L else (togetherRuntime.clock?.snapshot()?.estimatedOffsetMs ?: 0L)
        val correctedSentAt = sentAt + offset
        val estimatedOnlineLatency = if (togetherRuntime.isOnlineSession) 1200L else 0L
        val delta = if (togetherRuntime.isOnlineSession) estimatedOnlineLatency else (now - correctedSentAt).coerceAtLeast(0L)
        val targetPos =
            if (state.isPlaying) (state.positionMs + delta).coerceAtLeast(0L) else state.positionMs.coerceAtLeast(0L)

        withContext(Dispatchers.Main) {
            togetherRuntime.beginRemoteApply(android.os.SystemClock.elapsedRealtime())
            try {
                val desiredItems = state.queue.map { it.toMediaMetadata().toMediaItem() }
                val desiredIds = state.queue.map { it.id }
                val desiredHash = state.queueHash
                val localIds = player.mediaItems.mapNotNull { it.metadata?.id ?: it.mediaId }.filter { it.isNotBlank() }
                val localHash = if (localIds.isEmpty()) "" else com.nikhil.yt.utils.md5(localIds.joinToString(separator = "|"))
                val needsRebuild =
                    desiredItems.isNotEmpty() &&
                        (
                            (desiredHash.isNotBlank() && desiredHash != localHash) ||
                                (desiredHash.isBlank() && desiredIds != localIds)
                        )

                if (desiredItems.isNotEmpty() && needsRebuild) {
                    togetherRuntime.lastAppliedQueueHash = desiredHash.ifBlank { localHash }
                    val startIndex = state.currentIndex.coerceIn(0, desiredItems.lastIndex)
                    suppressAutoPlayback = false
                    currentQueue =
                        com.nikhil.yt.playback.queues.ListQueue(
                            title = getString(R.string.music_player),
                            items = desiredItems,
                            startIndex = startIndex,
                            position = targetPos,
                        )
                    queueTitle = null
                    player.setMediaItems(desiredItems, startIndex, targetPos)
                    player.prepare()
                    player.repeatMode = state.repeatMode
                    player.shuffleModeEnabled = state.shuffleEnabled
                    player.playWhenReady = state.isPlaying
                    togetherRuntime.lastRemoteAppliedIndex = startIndex
                } else {
                    val index = state.currentIndex.coerceAtLeast(0)
                    val indexChanged = player.mediaItemCount > 0 && index != player.currentMediaItemIndex
                    val stateChanged =
                        player.repeatMode != state.repeatMode ||
                            player.shuffleModeEnabled != state.shuffleEnabled ||
                            player.playWhenReady != state.isPlaying

                    if (indexChanged) {
                        player.seekTo(index.coerceAtMost(player.mediaItemCount - 1), targetPos)
                        player.prepare()
                        player.playWhenReady = state.isPlaying
                    } else if (stateChanged) {
                        if (player.repeatMode != state.repeatMode) player.repeatMode = state.repeatMode
                        if (player.shuffleModeEnabled != state.shuffleEnabled) player.shuffleModeEnabled = state.shuffleEnabled
                        if (player.playWhenReady != state.isPlaying) {
                            player.playWhenReady = state.isPlaying
                            val drift = kotlin.math.abs(player.currentPosition - targetPos)
                            if (drift > 100) {
                                player.seekTo(targetPos)
                                player.prepare()
                            }
                        }
                    } else {
                        val drift = kotlin.math.abs(player.currentPosition - targetPos)
                        val seekThreshold = if (togetherRuntime.isOnlineSession) 4000L else 2000L
                        val threshold = if (state.isPlaying) seekThreshold else 200L
                        
                        if (drift > threshold) {
                            player.seekTo(targetPos)
                            player.prepare()
                        }
                    }
                    togetherRuntime.lastRemoteAppliedIndex = index
                }
                togetherRuntime.lastRemoteAppliedPlayWhenReady = state.isPlaying
                togetherRuntime.lastAppliedRoomStateSentAtElapsedMs = sentAt

                togetherSessionState.value =
                    com.nikhil.yt.together.TogetherSessionState.Joined(
                        role = com.nikhil.yt.together.TogetherRole.Guest,
                        sessionId = state.sessionId,
                        selfParticipantId = pid,
                        roomState = state,
                    )
            } finally {
                togetherRuntime.finishRemoteApply()
            }
        }
    }



    private suspend fun stopTogetherInternal() {
        togetherGuestControl.reset()
        togetherRuntime.stopConnections()
    }

    private fun com.nikhil.yt.together.TogetherTrack.toMediaMetadata(): com.nikhil.yt.models.MediaMetadata {
        return com.nikhil.yt.models.MediaMetadata(
            id = id,
            title = title,
            artists = artists.map { name -> com.nikhil.yt.models.MediaMetadata.Artist(id = null, name = name) },
            duration = durationSec,
            thumbnailUrl = thumbnailUrl,
            album = null,
            setVideoId = null,
            explicit = false,
            liked = false,
            likedDate = null,
            inLibrary = null,
        )
    }

    private fun getLocalIpv4Address(): String? {
        return runCatching {
            java.net.NetworkInterface.getNetworkInterfaces().toList()
                .asSequence()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList().asSequence() }
                .filterIsInstance<java.net.Inet4Address>()
                .map { it.hostAddress }
                .firstOrNull { it.isNotBlank() && it != "127.0.0.1" }
        }.getOrNull()
    }

    private fun activeSongMetadata(): com.nikhil.yt.models.MediaMetadata? =
        player.currentMetadata
            ?: currentMediaMetadata.value
            ?: player.currentMediaItem?.metadata

    private fun activeSongId(metadata: com.nikhil.yt.models.MediaMetadata? = activeSongMetadata()): String? =
        metadata?.id
            ?.trim()
            ?.takeIf { it.isNotBlank() }
            ?: player.currentMediaItem
                ?.mediaId
                ?.trim()
                ?.takeIf { it.isNotBlank() }

    private suspend fun ensureSongForMutation(
        mediaId: String,
        metadata: com.nikhil.yt.models.MediaMetadata?,
    ): Song? {
        var current = database.getSongById(mediaId)
        if (current != null) return current

        val sourceMetadata =
            metadata
                ?.takeIf { it.id.trim() == mediaId }
                ?: return null

        database.insert(sourceMetadata) {
            if (mediaId.startsWith("capsule-open:offline:")) it.copy(isLocal = true)
            else it
        }
        current = database.getSongById(mediaId)
        return current
    }

    private fun toggleLibrary() {
        val metadata = activeSongMetadata()
        val mediaId = activeSongId(metadata) ?: return
        SongLikeMutationFence.Shared.record(mediaId)

        ioScope.launch(SilentHandler) {
            songMutationMutex.withLock {
                database.withTransaction {
                    val current = ensureSongForMutation(mediaId, metadata) ?: return@withTransaction
                    update(current.song.toggleLibrary())
                }
            }
        }
    }

    private val likeTapGate = LikeTapGate()

    fun toggleLike(
        source: String = "service",
        requestedMetadata: com.nikhil.yt.models.MediaMetadata? = null,
    ) {
        val metadata = requestedMetadata ?: activeSongMetadata()
        val mediaId = activeSongId(metadata)

        Timber.tag("MusicService").i(
            "Toggle like requested id=%s source=%s",
            mediaId,
            source,
        )

        if (mediaId == null) {
            Timber.tag("MusicService").w("Toggle like ignored: no active media id source=%s", source)
            return
        }

        if (!likeTapGate.accept(mediaId)) return
        SongLikeMutationFence.Shared.record(mediaId)

        ioScope.launch(SilentHandler) {
            songMutationMutex.withLock {
                val updatedSong =
                    database.withTransaction {
                        val current = ensureSongForMutation(mediaId, metadata)
                        if (current == null) {
                            Timber.tag("MusicService").w(
                                "Toggle like ignored id=%s: no local row and no usable metadata",
                                mediaId,
                            )
                            return@withTransaction null
                        }

                        val wasLiked = current.song.liked
                        val now = LocalDateTime.now()
                        val updated =
                            current.song.copy(
                                liked = !wasLiked,
                                likedDate = if (!wasLiked) now else null,
                                inLibrary =
                                    if (!wasLiked) {
                                        current.song.inLibrary ?: now
                                    } else {
                                        current.song.inLibrary
                                    },
                            )
                        update(updated)
                        updated
                    } ?: return@withLock

                // Keep one owner for the remote mutation. SongEntity.toggleLike()
                // also calls YouTube directly, so using a pure local copy above
                // prevents duplicate like requests while SyncUtils keeps auth and
                // sync-policy checks in one place.
                // A local/independent track must never reach YouTube's
                // mutation API. The Capsule library owns its local like state.
                if (!mediaId.startsWith(EXPERIMENTAL_MEDIA_PREFIX))
                    syncUtils.likeSong(updatedSong)

                Timber.tag("MusicService").i(
                    "Toggle like applied id=%s liked=%s source=%s",
                    updatedSong.id,
                    updatedSong.liked,
                    source,
                )

                if (!mediaId.startsWith(EXPERIMENTAL_MEDIA_PREFIX) &&
                    dataStore.get(AutoDownloadOnLikeKey, false) && updatedSong.liked) {
                    val downloadRequest =
                        androidx.media3.exoplayer.offline.DownloadRequest
                            .Builder(updatedSong.id, updatedSong.id.toUri())
                            .setCustomCacheKey(updatedSong.id)
                            .setData(updatedSong.title.toByteArray())
                            .build()
                    androidx.media3.exoplayer.offline.DownloadService.sendAddDownload(
                        this@MusicService,
                        ExoDownloadService::class.java,
                        downloadRequest,
                        false,
                    )
                }
            }
        }
    }

    fun toggleStartRadio() {
        startRadioSeamlessly()
    }

    private fun encodeBandLevelsMb(levelsMb: List<Int>): String {
        return runCatching { EqualizerJson.json.encodeToString(levelsMb) }.getOrNull().orEmpty()
    }

    internal val karaokeVersionState = MutableStateFlow(KaraokeVersionState())
    private val karaokeRouter = KaraokeSourceRouter { android.os.SystemClock.elapsedRealtime() }
    private fun activeAudioSourceId(): String? = karaokeRouter.selectedId(player.currentMediaItem?.mediaId)

    private fun publishKaraokeSelection(metadata: com.nikhil.yt.models.MediaMetadata? = player.currentMediaItem?.metadata) {
        if (!karaokeRouter.enabled()) {
            karaokeVersionState.value = KaraokeVersionState()
            return
        }
        val key = metadata?.id?.let(karaokeRouter::keyFor)
        val choice = key?.originalId?.let(karaokeRouter::decision)
        karaokeVersionState.value = KaraokeVersionState(enabled = true, original = metadata,
            version = choice?.version, loading = key != null && choice == null,
            unavailable = key == null || (choice != null && choice.version == null))
    }

    private fun isKaraokeQueueIdRelevant(id: String) =
        id == player.currentMediaItem?.mediaId || id in audioLoaderUpcomingIds()

    private fun karaokeSourceSpec(spec: androidx.media3.datasource.DataSpec): androidx.media3.datasource.DataSpec {
        val key = KaraokeSourceRouter.parse(requireNotNull(spec.key)) ?: return spec
        try {
            val decision = runBlocking {
                val original = withContext(Dispatchers.Main.immediate) {
                    if (!karaokeRouter.current(key) || !isKaraokeQueueIdRelevant(key.originalId))
                        throw kotlinx.coroutines.CancellationException("Discarded karaoke loader")
                    val item = player.currentMediaItem?.takeIf { it.mediaId == key.originalId }
                        ?: (0 until player.mediaItemCount).asSequence().map(player::getMediaItemAt)
                            .firstOrNull { it.mediaId == key.originalId }
                    item?.metadata
                }
                val hideExplicit = dataStore.get(HideExplicitKey, false)
                val selected = karaokeRouter.resolve(key, original, hideExplicit,
                    search = { metadata ->
                        withContext(Dispatchers.IO) {
                            if (!connectivityObserver.isCurrentlyConnected() || metadata.duration <= 0 ||
                                CapsuleAudioEngine.playbackBlockedExceptionOrNull() != null ||
                                com.nikhil.yt.playback.audio.AudioAccessGate.discipline.stopFor() != null) null
                            else kotlinx.coroutines.withTimeoutOrNull(9000L) {
                                val query = (metadata.artists.joinToString(" ") { it.name } + " " + metadata.title + " Karaoke version").take(256)
                                val summary = YouTube.searchKaraokeSummary(query).getOrNull()
                                    ?: return@withTimeoutOrNull null
                                val topIds = summary.summaries.filter { it.isTopResult }
                                    .mapNotNull { it.items.firstOrNull() as? com.nikhil.yt.innertube.models.SongItem }
                                    .map { it.id }.toSet()
                                val candidates = summary.summaries.flatMap { it.items }
                                    .filterIsInstance<com.nikhil.yt.innertube.models.SongItem>()
                                KaraokeVersionMatcher.select(metadata, candidates, hideExplicit, topIds)
                                    ?: KaraokeVersionMatcher.select(metadata,
                                        YouTube.search(query, YouTube.SearchFilter.FILTER_VIDEO).getOrNull()
                                            ?.items.orEmpty().filterIsInstance<com.nikhil.yt.innertube.models.SongItem>(), hideExplicit)
                            }
                        }
                    },
                    stillWanted = { withContext(Dispatchers.Main.immediate) {
                        karaokeRouter.current(key) && isKaraokeQueueIdRelevant(key.originalId)
                    } })
                withContext(Dispatchers.Main.immediate) {
                    if (!karaokeRouter.current(key) || !isKaraokeQueueIdRelevant(key.originalId))
                        throw kotlinx.coroutines.CancellationException("Karaoke source expired")
                    if (player.currentMediaItem?.mediaId == key.originalId) {
                        publishKaraokeSelection()
                        updateAudioBufferStallWatch()
                    }
                }
                selected
            }
            return spec.buildUpon().setKey(decision.sourceId).build()
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw InterruptedIOException("Obsolete karaoke audio source").apply { initCause(cancelled) }
        } catch (interrupted: InterruptedException) {
            throw InterruptedIOException("Karaoke loader interrupted").apply { initCause(interrupted) }
        }
    }

    internal fun setKaraokeVersionEnabled(enabled: Boolean) {
        if (enabled && (videoPlaybackState.value.preferredMode != CapsulePlaybackMode.AUDIO ||
                togetherSessionState.value is com.nikhil.yt.together.TogetherSessionState.Joined)) return
        if (!karaokeRouter.changeMode(enabled)) return
        val index = player.currentMediaItemIndex
        val position = player.currentPosition.coerceAtLeast(0L)
        val wasPlaying = player.playWhenReady
        prefetchScheduleJob?.cancel()
        prefetchScheduleJob = null
        streamRetryJob?.cancel()
        streamRetryJob = null
        audioBufferStallWatchJob?.cancel()
        audioBufferStallWatchJob = null
        audioBufferStallWatchMediaId = null
        audioResolveCoordinator.invalidatePolicy(invalidatePrefetch = true)
        playbackRecoveryCoordinator.cancelNetworkRecovery()
        crossfadeAudio?.stop(resetMainFade = true)
        crossfadeDurationMs.value = if (enabled) 0 else dataStore.get(AudioCrossfadeDurationKey, 0) * 1000
        audioResolveStability.onSelectionChanged()
        publishKaraokeSelection()
        if (player.mediaItemCount == 0 || index < 0) return
        player.stop()
        recreateAudioSources(index, position, wasPlaying)
        updateAudioOffload(dataStore.get(AudioOffload, false))
    }

    private fun readSoundStudio(prefs: Preferences): CapsuleStudioSound {
        val mixer = prefs.readSoundStudioMixer().setting
        val tempo = prefs.readSoundStudioTempoVariant()
        // Karaoke now selects a real instrumental source, not the legacy PCM effect.
        val karaoke = false
        if (prefs[EqualizerEnabledKey] != true) return CapsuleStudioSound(mixer = mixer, tempo = tempo, karaoke = karaoke)
        val selectedId = prefs[EqualizerSelectedProfileIdKey]
        val preset = selectedId?.let(CapsuleEqPresets::byId)
        val eq = preset?.sound ?: CapsuleStudioSound(readStudioManualCurve(selectedId, prefs[EqualizerBandLevelsMbKey]))
        return eq.copy(mixer = mixer, tempo = tempo, karaoke = karaoke)
    }

    private fun lookupStudioPlan(mediaId: String): CapsuleTrackSound? = studioTrackPlans.value[mediaId]

    private fun rememberStudioPlan(mediaId: String, plan: CapsuleTrackSound) {
        studioTrackPlans.update { plans ->
            if (mediaId in plans) plans
            else plans.entries.toList().takeLast(23).associate { it.toPair() } + (mediaId to plan)
        }
    }

    private fun studioPlaybackParameters(sound: CapsuleStudioSound): PlaybackParameters {
        val shape = capsuleStudioPlaybackShape(sound.tempo, sound.mixer)
        return PlaybackParameters(shape.speed, shape.pitch)
    }

    private fun activeStudioSound(): CapsuleStudioSound {
        val saved = studioSound
        val levels = studioPreview?.levels
        val preview = studioMixerPreview?.setting
        if (levels == null && preview == null) return saved
        return saved.copy(levelsMb = levels ?: saved.levelsMb, adaptive = levels == null && saved.adaptive,
            mixer = preview ?: saved.mixer)
    }

    internal fun setStudioInteractive(value: Boolean) { studioInteractive = value }

    internal fun previewStudioCurve(levelsMb: List<Int>) {
        if (levelsMb.size == CAPSULE_STUDIO_FREQUENCIES_HZ.size) {
            studioPreview = StudioCurvePreview(capsuleManualEqLevels(levelsMb), saving = false)
        }
    }

    internal fun cancelStudioPreview() {
        if (studioPreview?.saving == false) studioPreview = null
    }

    /** Persist a complete, validated curve and its selection in one transaction. */
    internal fun selectSoundVersion(id: String, requestedLevelsMb: List<Int> = emptyList()) {
        val preset = CapsuleEqPresets.byId(id)
        val manual = id == CAPSULE_STUDIO_MANUAL_ID &&
            requestedLevelsMb.size == CAPSULE_STUDIO_FREQUENCIES_HZ.size
        if (preset == null && !manual) return
        val bounded = if (manual) capsuleManualEqLevels(requestedLevelsMb) else null
        val encoded = bounded?.let(::encodeBandLevelsMb)
        val pending = bounded?.let { StudioCurvePreview(it, saving = true) }
        studioPreview = pending
        scope.launch {
            try {
                val saved = dataStore.edit { prefs ->
                    prefs.preserveLegacySoundStudioTempo()
                    prefs.preserveLegacySoundStudioMixer()
                    prefs[EqualizerSelectedProfileIdKey] = id
                    prefs[EqualizerEnabledKey] = true
                    if (encoded != null) prefs[EqualizerBandLevelsMbKey] = encoded
                }
                if (pending != null && studioPreview === pending) studioSound = readSoundStudio(saved)
            } finally {
                if (pending != null && studioPreview === pending) studioPreview = null
            }
        }
    }

    internal fun previewStudioMixer(effect: CapsuleMixerEffect, percent: Int) {
        studioMixerPreview = StudioMixerPreview(CapsuleMixerSetting(effect, percent.coerceIn(0, 100)), saving = false)
    }

    internal fun cancelStudioMixerPreview() {
        if (studioMixerPreview?.saving == false) studioMixerPreview = null
    }

    internal fun setSoundStudioMixer(
        effect: CapsuleMixerEffect,
        percent: Int? = null,
        previewAmount: Int? = null,
    ) {
        // Mode changes can also preview immediately. Keep the persisted amount
        // authoritative when percent is null; the UI preview is only a hint.
        val pending = (percent ?: previewAmount)?.let {
            StudioMixerPreview(CapsuleMixerSetting(effect, it.coerceIn(0, 100)), saving = true)
        }
        studioMixerPreview = pending
        scope.launch {
            try {
                val saved = dataStore.edit { prefs ->
                    val profile = prefs.readSoundStudioMixer()
                    val next = if (percent == null) profile.copy(effect = effect) else profile.withAmount(effect, percent)
                    prefs[SoundStudioMixerKey] = next.encode()
                }
                if (pending != null && studioMixerPreview === pending) studioSound = readSoundStudio(saved)
            } finally {
                if (pending != null && studioMixerPreview === pending) studioMixerPreview = null
            }
        }
    }

    internal fun selectTempoVariant(variant: SoundStudioTempoVariant) {
        scope.launch {
            dataStore.edit { it.setSoundStudioTempoVariant(variant) }
        }
    }

    internal fun setSoundStudioEqEnabled(enabled: Boolean) {
        studioPreview = null
        scope.launch {
            dataStore.edit { prefs ->
                prefs.preserveLegacySoundStudioMixer()
                if (enabled) {
                    val id = prefs[EqualizerSelectedProfileIdKey]
                    val preset = id?.let(CapsuleEqPresets::byId)
                    val hasManualCurve = readStudioManualCurve(id, prefs[EqualizerBandLevelsMbKey]).isNotEmpty()
                    if (preset == null && !hasManualCurve) {
                        prefs.preserveLegacySoundStudioTempo()
                        prefs[EqualizerSelectedProfileIdKey] = CAPSULE_STUDIO_DEFAULT_ID
                        prefs[EqualizerBandLevelsMbKey] = encodeBandLevelsMb(List(CAPSULE_STUDIO_FREQUENCIES_HZ.size) { 0 })
                    }
                }
                prefs[EqualizerEnabledKey] = enabled
            }
        }
    }

    private fun openAudioEffectSession() {
        if (isAudioEffectSessionOpened) return
        val sessionId = player.audioSessionId
        if (sessionId <= 0) return
        isAudioEffectSessionOpened = true
        openedAudioSessionId = sessionId
        sendBroadcast(
            Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
            },
        )
    }

    private fun closeAudioEffectSession() {
        if (!isAudioEffectSessionOpened) return
        isAudioEffectSessionOpened = false
        val sessionId = openedAudioSessionId ?: player.audioSessionId
        openedAudioSessionId = null
        if (sessionId <= 0) return
        sendBroadcast(
            Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sessionId)
                putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
            },
        )
    }

    private fun pauseFromSleepTimer() {
        // An overlapping crossfade has its own player; pausing the primary alone
        // would let that audio continue after the timer has expired.
        crossfadeAudio?.stop(resetMainFade = true)
        pausePlaybackFor("sleep-timer")
    }

    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
        super.onMediaItemTransition(mediaItem, reason)
        if (karaokeRouter.enabled()) {
            val relevant = (audioLoaderUpcomingIds() + listOfNotNull(mediaItem?.mediaId)).toSet()
            karaokeRouter.retainDecisions(relevant)
            publishKaraokeSelection(mediaItem?.metadata)
            audioResolveCoordinator.cancelStaleExcept(relevant.mapNotNull(karaokeRouter::selectedId).toSet())
        }
        val selectedId = mediaItem?.mediaId
        val previousSelectionId = lastRecoverySelectionId
        lastRecoverySelectionId = selectedId
        val automaticErrorSkip = pendingErrorSkipIndex == player.currentMediaItemIndex
        pendingErrorSkipIndex = null
        // An explicit seek to a different item is a new playback attempt.
        // Source recreation for the SAME item and automatic error traversal
        // must not refill the budget. Server-access gates remain independent.
        if (selectedId != null && previousSelectionId != null && selectedId != previousSelectionId &&
            reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK && !automaticErrorSkip) {
            if (playbackRecoveryCoordinator.onExplicitTrackSelection(selectedId)) {
                audioBufferStallRefreshes.remove(selectedId)
                Timber.tag("PlaybackRecovery").i("cdn-recovery reset for explicit track selection id=%s", selectedId)
            }
        }
        if (mediaItem?.mediaId != queueSkipBlockedForMediaId) {
            queueSkipBlockedForMediaId = null
        }
        if (manuallyRetriedSelection != (mediaItem?.mediaId to player.currentMediaItemIndex)) {
            manuallyRetriedSelection = null
        }
        // A same-ID source refresh also starts a new preparation. Its old
        // watchdog must never charge a stale buffer sample to this selection.
        audioBufferStallWatchJob?.cancel()
        audioBufferStallWatchJob = null
        audioBufferStallWatchMediaId = null
        // READY belongs to the exact previous selection, not this title/ID.
        // A replay, reselected queue row or rebuilt same-ID source must not
        // misclassify a completely silent new start as a mid-song rebuffer.
        audioBufferLastReadyMediaId = null
        if (::offlinePlaybackQueue.isInitialized) offlinePlaybackQueue.checkCurrent()

        if (mediaItem?.mediaId?.startsWith(EXPERIMENTAL_MEDIA_PREFIX) == true) {
            // External catalogs are strictly isolated from YouTube resolver and recovery.
            streamRetryJob?.cancel()
            streamRetryJob = null
            prefetchScheduleJob?.cancel()
            prefetchScheduleJob = null
            audioResolveCoordinator.cancelAll()
            playbackRecoveryCoordinator.cancelNetworkRecovery()
            songMetadataRecoveryCoordinator.cancelExcept(null)
            crossfadeAudio?.stop(resetMainFade = true)
            clearAutomix()
            currentMediaMetadata.value = mediaItem.metadata
            scrobbleCoordinator.onSongStop()
            return
        }

        cancelledLoadRecoveredId = null
        cancelledLoadRecoveredGeneration = -1L
        streamRetryJob?.cancel()
        streamRetryJob = null
        playbackRecoveryCoordinator.cancelNetworkRecovery()
        audioResolveStability.onSelectionChanged()
        songMetadataRecoveryCoordinator.cancelExcept(mediaItem?.mediaId)
        // Only automatic queue transitions skip known catalogue misses. Explicit
        // selections remain under user control, including offline playback.
        if (mediaItem != null && reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO &&
            player.playWhenReady && player.repeatMode != Player.REPEAT_MODE_ONE &&
            isKnownUnavailable(mediaItem) && connectivityObserver.isCurrentlyConnected() &&
            dataStore.get(AutoSkipNextOnErrorKey, ReleasePlaybackDefaults.autoSkipOnError)
        ) {
            val index = player.currentMediaItemIndex
            scope.launch {
                if (player.currentMediaItemIndex == index && player.currentMediaItem == mediaItem &&
                    player.playWhenReady && isKnownUnavailable(mediaItem) &&
                    connectivityObserver.isCurrentlyConnected() &&
                    com.nikhil.yt.playback.audio.AudioAccessGate.discipline.stopFor() == null &&
                    CapsuleAudioEngine.playbackBlockedExceptionOrNull() == null
                ) skipOnError()
            }
        }
        prefetchUpcomingAudio()

        val transitionedMediaId =
            mediaItem?.mediaId
                ?.trim()
                ?.takeIf { it.isNotBlank() }

        audioCdnSkipBurstPolicy.onTransition(transitionedMediaId)

        val videoState = videoPlaybackState.value
        val previousCanonicalId =
            videoOriginalMediaId
                ?: videoState.mediaId

        val canonicalChanged =
            transitionedMediaId != null &&
                previousCanonicalId != null &&
                transitionedMediaId != previousCanonicalId
        if (canonicalChanged) {
            DownloadPlaybackCoexistence.priority.clear("video-resolve")
            videoPauseCollapseJob?.cancel()
            videoPauseCollapseJob = null
            videoModeSwitchJob?.cancel()
            videoModeSwitchJob = null
            cancelVideoRecovery()
            videoCompanion?.stop()
            com.nikhil.yt.playback.video.sabr.SabrVideoRegistry.clear()
            videoReturnGapJob?.cancel()
            videoReturnGapJob = null
            videoReturnGapActive = false
            videoAudioOwned = false
            player.volume = effectiveAudioVolume
        }

        /*
         * FINAL CAPSULE VIDEO POLICY
         *
         * VIDEO belongs only to the track for which the user explicitly
         * enabled it. A real queue transition always starts the new song in
         * normal AUDIO. Seeking/re-preparing the same song does not reset it.
         */
        if (
            canonicalChanged &&
            !isCurrentCapsuleVideoItem()
        ) {
            videoResolveCoordinator.cancel()

            /*
             * If the old queue slot was temporarily replaced by a
             * capsule-video MediaItem, put the original AUDIO item back so
             * pressing Previous later cannot silently re-enter VIDEO.
             */
            val originalVideoTrackItem = videoOriginalMediaItem
            if (
                originalVideoTrackItem != null &&
                previousCanonicalId != null
            ) {
                val staleVideoIndex =
                    (0 until player.mediaItemCount).firstOrNull { index ->
                        val queuedItem = player.getMediaItemAt(index)
                        queuedItem.mediaId == previousCanonicalId &&
                            queuedItem.localConfiguration
                                ?.uri
                                ?.scheme
                                ?.equals(
                                    CAPSULE_VIDEO_SCHEME,
                                    ignoreCase = true,
                                ) == true
                    }

                if (staleVideoIndex != null) {
                    runCatching {
                        player.replaceMediaItem(
                            staleVideoIndex,
                            originalVideoTrackItem,
                        )
                    }.onFailure { throwable ->
                        Timber.tag("CapsuleVideo").w(
                            throwable,
                            "Could not restore the previous AUDIO queue slot",
                        )
                    }
                }
            }

            videoOriginalMediaItem = null
            videoOriginalMediaId = null

            videoPlaybackState.value =
                CapsuleVideoPlaybackState(
                    preferredMode = CapsulePlaybackMode.AUDIO,
                    mode = CapsulePlaybackMode.AUDIO,
                    phase = CapsuleVideoPhase.IDLE,
                    mediaId = transitionedMediaId,
                    videoId = null,
                    qualityLabel = null,
                    width = null,
                    height = null,
                    message = null,
                )
        }


    crossfadeAudio?.onMediaItemTransition(mediaItem, reason)

    lyricsPreloadManager?.onSongChanged { count ->
        com.nikhil.yt.lyrics.nextLyricsPreloadItems(
            player.currentMediaItemIndex, player.mediaItemCount, count,
        ) { index -> player.getMediaItemAt(index).metadata }
    }

    val joined = togetherSessionState.value as? com.nikhil.yt.together.TogetherSessionState.Joined
    if (joined?.role is com.nikhil.yt.together.TogetherRole.Guest &&
        reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
    ) {
        if (!joined.roomState.settings.allowGuestsToControlPlayback) {
            scope.launch(SilentHandler) { applyRemoteRoomState(joined.roomState) }
            return
        }
        val now = android.os.SystemClock.elapsedRealtime()
        val index = player.currentMediaItemIndex.coerceAtLeast(0)
        val isEcho =
            isTogetherApplyingRemote() ||
                (now < togetherRuntime.suppressEchoUntilElapsedMs && togetherRuntime.lastRemoteAppliedIndex == index)
        if (!isEcho) {
            val trackId = (mediaItem?.metadata ?: player.currentMetadata)?.id?.trim().orEmpty()
            requestTogetherControl(
                if (trackId.isBlank()) {
                    com.nikhil.yt.together.ControlAction.SeekToIndex(
                        index = index,
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                    )
                } else {
                    com.nikhil.yt.together.ControlAction.SeekToTrack(
                        trackId = trackId,
                        positionMs = player.currentPosition.coerceAtLeast(0L),
                    )
                },
            )
        }
    }

    val timelineEmpty = player.currentTimeline.isEmpty || player.mediaItemCount == 0 || player.currentMediaItem == null
    currentMediaMetadata.value = if (timelineEmpty) null else (mediaItem?.metadata ?: player.currentMetadata)

    scrobbleCoordinator.onSongStop()

    if (!timelineEmpty &&
        dataStore.get(AutoLoadMoreKey, true) &&
        reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT &&
        player.repeatMode == REPEAT_MODE_OFF
    ) {
        val isNearEndWithoutPaging =
            player.mediaItemCount - player.currentMediaItemIndex <= 3 && !currentQueue.hasNextPage()

        if (!isNearEndWithoutPaging) {
            val force =
                reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK ||
                    reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED

            val currentId = (mediaItem?.metadata ?: player.currentMetadata)?.id?.trim().orEmpty()
            if (force || (currentId.isNotBlank() && automixRuntime.seedMediaId != currentId)) {
                refreshAutomixForCurrentMedia()
            }
        }
    }

    if (!suppressAutoPlayback &&
        !timelineEmpty &&
        dataStore.get(AutoLoadMoreKey, true) &&
        reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT &&
        player.mediaItemCount - player.currentMediaItemIndex <= 5 &&
        currentQueue.hasNextPage() &&
        isNetworkConnected.value &&
        player.repeatMode == REPEAT_MODE_OFF
    ) {
        scope.launch(SilentHandler) {
            val mediaItems =
                currentQueue.nextPage().filterExplicit(dataStore.get(HideExplicitKey, false))
            if (player.playbackState != STATE_IDLE) {
                player.addMediaItems(mediaItems.drop(1))
            } else {
                discordPresenceOwner.stop()
            }
        }
    }
    
    if (!suppressAutoPlayback &&
        !timelineEmpty &&
        dataStore.get(AutoLoadMoreKey, true) &&
        reason != Player.MEDIA_ITEM_TRANSITION_REASON_REPEAT &&
        player.repeatMode == REPEAT_MODE_OFF &&
        player.mediaItemCount - player.currentMediaItemIndex <= 3 &&
        isNetworkConnected.value &&
        !currentQueue.hasNextPage()
    ) {
        scope.launch(SilentHandler) {
            if (suppressAutoPlayback || player.playbackState == STATE_IDLE || player.mediaItemCount == 0) return@launch
            val queueIds = (0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }.toSet()
            val currentMediaMetadata = player.currentMetadata
            val currentMediaId = currentMediaMetadata?.id?.trim().orEmpty()
            val existingSeed = automixRuntime.seedMediaId?.trim().orEmpty()
            val existingAutomix =
                if (currentMediaId.isNotBlank() && existingSeed == currentMediaId) {
                    automixItems.value
                } else {
                    if (automixItems.value.isNotEmpty()) {
                        clearAutomix()
                    }
                    emptyList()
                }
            if (existingAutomix.isNotEmpty()) {
                val filteredAutomix = existingAutomix.filter { it.mediaId !in queueIds }
                if (filteredAutomix.isNotEmpty()) {
                    player.addMediaItems(filteredAutomix)
                    filteredAutomix.forEach { autoAddedMediaIds.add(it.mediaId) }
                }
                clearAutomix()
            } else {
                if (currentMediaMetadata != null) {
                    refreshAutomixForCurrentMedia()
                }
            }
        }
    }

    if (player.playWhenReady && player.playbackState == Player.STATE_READY) {
        scrobbleCoordinator.onSongStart(player.currentMetadata, duration = player.duration)
    }

    playbackPersistence.scheduleQueueSave()
    discordPresenceOwner.ensure()

    // A media item's "original video" flag must not trigger VIDEO mode.
    // VIDEO starts only from an explicit user action on the AUDIO/VIDEO toggle.
}

    /**
     * The downloader is a separate Media3 worker. Give this foreground media
     * session temporary network priority without cancelling partial files,
     * touching shared URLs, or waiting on the playback application looper.
     */
    private fun updateDownloadNetworkPriority() {
        if (!::player.isInitialized) return
        DownloadPlaybackCoexistence.priority.observe(
            mediaId = player.currentMediaItem?.mediaId,
            playWhenReady = player.playWhenReady,
            buffering = player.playbackState == Player.STATE_BUFFERING,
            ready = player.playbackState == Player.STATE_READY,
            bufferedAheadMs = AudioBufferStallPolicy.currentItemHeadroomMs(player.bufferedPosition, player.currentPosition),
        )
    }

    override fun onPlaybackStateChanged(@Player.State playbackState: Int) {
    updateDownloadNetworkPriority()
    super.onPlaybackStateChanged(playbackState)
    if (player.currentMediaItem?.mediaId?.startsWith(EXPERIMENTAL_MEDIA_PREFIX) == true) {
        // Neither YouTube CDN readiness nor YouTube automix applies.
        return
    }

    // Diagnostic-only bridge between CDN 206/403 lines and *audible* buffering. A 206 whose
    // body was read slowly is not, by itself, evidence of a slow server: Media3 may have stopped
    // reading because its buffer was already full. Log player state at transitions, not per frame.
    if (GlobalLog.isEnabled && !isCurrentCapsuleVideoItem() &&
        (playbackState == Player.STATE_BUFFERING || playbackState == Player.STATE_READY)
    ) {
        Timber.tag("AudioCDN").i(
            "cdn-player-state id=%s state=%s playWhenReady=%s isPlaying=%s isLoading=%s " +
                "positionMs=%d bufferedPositionMs=%d bufferedAheadMs=%d",
            player.currentMediaItem?.mediaId ?: "unknown",
            if (playbackState == Player.STATE_BUFFERING) "BUFFERING" else "READY",
            player.playWhenReady,
            player.isPlaying,
            player.isLoading,
            player.currentPosition,
            player.bufferedPosition,
            player.totalBufferedDuration,
        )
    }

    if (playbackState == Player.STATE_BUFFERING && player.playWhenReady &&
        player.currentMediaItem?.mediaId == audioBufferLastReadyMediaId &&
        !isCurrentCapsuleVideoItem()
    ) {
        // A speculative resolve admitted while READY can still be active
        // when the current song starves. Protect actual loader demands.
        val cancelled = audioResolveCoordinator.cancelSpeculativeExcept(
            setOfNotNull(activeAudioSourceId()),
        )
        if (cancelled.isNotEmpty()) {
            prefetchUpcomingAudio()
            Timber.tag(CAPSULE_RESOLVE_TAG).i("prefetch yielded to AUDIO rebuffer count=%d", cancelled.size)
        }
    }

    if (playbackState == Player.STATE_READY && !isCurrentCapsuleVideoItem()) {
        audioBufferLastReadyMediaId = player.currentMediaItem?.mediaId
        cancelledLoadRecoveredId = null
        cancelledLoadRecoveredGeneration = -1L
        audioCdnSkipBurstPolicy.onReady(
            player.currentMediaItem?.mediaId,
            player.playWhenReady,
        )
        if (!startupWebWarmRetryScheduled && !CapsuleAudioEngine.isStartupWebReady()) {
            startupWebWarmRetryScheduled = true
            // Startup settings/locale may settle after the app's first prewarm attempt.
            // Retry once only after audio is READY, so this cannot delay first sound.
            ioScope.launch {
                CapsuleAudioEngine.prewarmWebRemixForStartup()
            }
        }
    }
    updateAudioBufferStallWatch()
    val activeMediaId = player.currentMediaItem?.mediaId
    playbackRecoveryCoordinator.onPlaybackActivity(
        mediaId = activeMediaId,
        ready = playbackState == Player.STATE_READY,
        playing = player.isPlaying,
    )

    // Anything that reaches the point of playing proves this route is served, whatever it turned
    // away before.
    if (playbackState == Player.STATE_READY) authWallDetector.recordPlayable()

    if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
        crossfadeAudio?.stop(resetMainFade = true)
        scrobbleCoordinator.onSongStop()
    }

    if (!suppressAutoPlayback && !videoAudioOwned &&
        playbackState == Player.STATE_ENDED &&
        dataStore.get(AutoLoadMoreKey, true) &&
        player.repeatMode == REPEAT_MODE_OFF &&
        player.currentMediaItem != null
    ) {
        scope.launch(SilentHandler) {
            if (suppressAutoPlayback || videoAudioOwned || player.playbackState != Player.STATE_ENDED || player.mediaItemCount == 0) return@launch
            val lastMediaMetadata = player.currentMetadata
            val existingAutomix = automixItems.value
            if (existingAutomix.isNotEmpty()) {
                val filteredAutomix = existingAutomix.filter { it.mediaId != lastMediaMetadata?.id }
                if (filteredAutomix.isNotEmpty()) {
                    automixCoordinator.clearOwnedIds()
                    player.setMediaItems(filteredAutomix, 0, 0)
                    player.prepare()
                    player.play()
                    automixCoordinator.markAutoAdded(filteredAutomix)
                }
                clearAutomix()
            } else if (lastMediaMetadata != null) {
                val hideExplicit = dataStore.get(HideExplicitKey, false)
                automixCoordinator.recoverAfterQueueEnded(
                    seedMediaId = lastMediaMetadata.id,
                    hideExplicit = hideExplicit,
                    isBeforeApplyRelevant = {
                        !suppressAutoPlayback && player.playbackState != STATE_IDLE && player.mediaItemCount > 0
                    },
                    isAfterApplyRelevant = {
                        !suppressAutoPlayback && player.playbackState != STATE_IDLE
                    },
                    onReplaceQueue = { radioItems ->
                        player.setMediaItems(radioItems, 0, 0)
                        player.prepare()
                        player.play()
                    },
                    noSimilarSongsMessage = { getString(R.string.error_no_similar_songs) },
                    failureMessage = { getString(R.string.error_automix_failed) },
                )
            }
        }
    }

    discordPresenceOwner.ensure()
    playbackPresenceCoordinator.requestImmediateUpdate()
}

    private fun pausePlaybackFor(source: String) {
        Timber.tag("PlaybackIntent").i("pause source=%s id=%s state=%d positionMs=%d",
            source, player.currentMediaItem?.mediaId, player.playbackState, player.currentPosition)
        player.pause()
    }

    override fun onPositionDiscontinuity(
        oldPosition: Player.PositionInfo,
        newPosition: Player.PositionInfo,
        reason: Int,
    ) {
        if (reason == Player.DISCONTINUITY_REASON_SEEK) {
            streamRetryIntentGeneration.markDiscontinuity()
        }
    }

    override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
        if (!playWhenReady) streamRetryIntentGeneration.markDiscontinuity()
        Timber.tag("PlaybackIntent").i(
            "intent play=%s reason=%d id=%s state=%d positionMs=%d focus=%s " +
                "deviceVolume=%d deviceMuted=%s systemVolume=%d systemMuted=%s videoOwns=%s",
            playWhenReady, reason, player.currentMediaItem?.mediaId, player.playbackState,
            player.currentPosition, playbackFocusController.hasFocus,
            player.deviceVolume, player.isDeviceMuted,
            runCatching { audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) }.getOrDefault(-1),
            runCatching { audioManager.isStreamMute(AudioManager.STREAM_MUSIC) }.getOrNull(), videoAudioOwned,
        )
    }

    override fun onIsPlayingChanged(isPlaying: Boolean) {
        super.onIsPlayingChanged(isPlaying)
        sponsorBlockPlaying.value = isPlaying
        // The paused lookahead can sleep for 30 s. Real audio resuming
        // re-evaluates its deadline immediately without a wake-up timer.
        if (isPlaying && prefetchScheduleJob?.isActive == true) prefetchUpcomingAudio()
        updateDownloadNetworkPriority()
        updateVideoPauseCollapse()
        val activeMediaId = player.currentMediaItem?.mediaId
        playbackRecoveryCoordinator.onPlaybackActivity(
            mediaId = activeMediaId,
            ready = player.playbackState == Player.STATE_READY,
            playing = isPlaying,
        )
    }




    private var startupTraceSelection: Pair<String, Int>? = null
    private var startupTraceStartedAtMs = 0L

    private fun updateStartupTrace() {
        if (!GlobalLog.isEnabled || !player.playWhenReady || isCurrentCapsuleVideoItem()) {
            startupTraceSelection = null
            return
        }
        val id = player.currentMediaItem?.mediaId ?: return
        val selection = id to player.currentMediaItemIndex
        if (startupTraceSelection != selection) startupTraceSelection = null
        if (player.playbackState == Player.STATE_BUFFERING && startupTraceSelection == null) {
            startupTraceSelection = selection
            startupTraceStartedAtMs = android.os.SystemClock.elapsedRealtime()
        } else if (player.playbackState == Player.STATE_READY && startupTraceSelection == selection) {
            Timber.tag("PlaybackHealth").i(
                "audio-ready-total id=%s elapsedMs=%d",
                id, android.os.SystemClock.elapsedRealtime() - startupTraceStartedAtMs,
            )
            startupTraceSelection = null
        }
    }

    override fun onEvents(player: Player, events: Player.Events) {
        updateStartupTrace()
        if (events.containsAny(
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                Player.EVENT_PLAYBACK_STATE_CHANGED,
            )
        ) {
            updateDownloadNetworkPriority()
            ensurePlaybackServiceStarted()
            scheduleNativeMediaCardCheck()
        }
        if (events.containsAny(
                Player.EVENT_IS_PLAYING_CHANGED,
                Player.EVENT_MEDIA_METADATA_CHANGED,
                Player.EVENT_TIMELINE_CHANGED,
            )
        ) scheduleNativeMediaCardCheck()
        if (events.containsAny(Player.EVENT_PLAY_WHEN_READY_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) {
            updateVideoPauseCollapse()
        }
        if (events.contains(EVENT_POSITION_DISCONTINUITY)) {
            playbackPositionGeneration.markDiscontinuity()
            // Native OEM progress UI otherwise sometimes keeps the pre-seek clock.
        }
        // Seek and playback-speed changes move the next-track preload deadline.
        if (prefetchScheduleJob?.isActive == true &&
            events.containsAny(EVENT_POSITION_DISCONTINUITY, Player.EVENT_PLAYBACK_PARAMETERS_CHANGED)
        ) prefetchUpcomingAudio()
        if (events.containsAny(
                Player.EVENT_PLAY_WHEN_READY_CHANGED,
                Player.EVENT_MEDIA_ITEM_TRANSITION,
                EVENT_POSITION_DISCONTINUITY,
            )
        ) updateAudioBufferStallWatch()
    val joined = togetherSessionState.value as? com.nikhil.yt.together.TogetherSessionState.Joined
    if (joined?.role is com.nikhil.yt.together.TogetherRole.Guest &&
        events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED)
    ) {
        if (!joined.roomState.settings.allowGuestsToControlPlayback) {
            scope.launch(SilentHandler) { applyRemoteRoomState(joined.roomState) }
        } else {
            val now = android.os.SystemClock.elapsedRealtime()
            val playWhenReady = this.player.playWhenReady
            val isEcho =
                isTogetherApplyingRemote() ||
                    (now < togetherRuntime.suppressEchoUntilElapsedMs &&
                        togetherRuntime.lastRemoteAppliedPlayWhenReady != null &&
                        togetherRuntime.lastRemoteAppliedPlayWhenReady == playWhenReady)
            if (!isEcho) {
                val action =
                    if (playWhenReady) {
                        com.nikhil.yt.together.ControlAction.Play
                    } else {
                        com.nikhil.yt.together.ControlAction.Pause
                    }
                requestTogetherControl(action)
            }
        }
    }
    if (events.contains(Player.EVENT_DEVICE_VOLUME_CHANGED)) {
        handleDeviceMuteStateChanged()
    }
    if (events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED) && isDeviceMutedNow() && this.player.playWhenReady) {
        wasAutoPausedByDeviceMute = false
    }
    if (events.contains(Player.EVENT_PLAYBACK_STATE_CHANGED) &&
        (this.player.playbackState == Player.STATE_IDLE || this.player.playbackState == Player.STATE_ENDED)
    ) {
        wasAutoPausedByDeviceMute = false
    }
    if (events.contains(Player.EVENT_AUDIO_SESSION_ID)) {
        val newSessionId = this.player.audioSessionId
        val oldSessionId = openedAudioSessionId
        if (isAudioEffectSessionOpened && newSessionId > 0 && oldSessionId != null && oldSessionId > 0 && oldSessionId != newSessionId) {
            sendBroadcast(
                Intent(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION).apply {
                    putExtra(AudioEffect.EXTRA_AUDIO_SESSION, oldSessionId)
                    putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                },
            )
            openedAudioSessionId = newSessionId
            sendBroadcast(
                Intent(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION).apply {
                    putExtra(AudioEffect.EXTRA_AUDIO_SESSION, newSessionId)
                    putExtra(AudioEffect.EXTRA_PACKAGE_NAME, packageName)
                    putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                },
            )
        }
    }
    if (events.containsAny(EVENT_TIMELINE_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) {
        playbackPersistence.scheduleQueueSave()
    } else if (events.contains(EVENT_POSITION_DISCONTINUITY)) {
        playbackPersistence.schedulePlayerStateSave(syncToDisk = true)
    }
    if (events.containsAny(
            Player.EVENT_PLAYBACK_STATE_CHANGED,
            Player.EVENT_PLAY_WHEN_READY_CHANGED
        )
    ) {
        val isBufferingOrReady =
            player.playbackState == Player.STATE_BUFFERING || player.playbackState == Player.STATE_READY
        if (isBufferingOrReady && player.playWhenReady) {
            val focusGranted = playbackFocusController.requestFocus()
            if (focusGranted) openAudioEffectSession()
        } else {
            closeAudioEffectSession()
        }
    }

       if (events.containsAny(EVENT_TIMELINE_CHANGED, EVENT_POSITION_DISCONTINUITY)) {
            currentMediaMetadata.value = player.currentMetadata
            playbackPresenceCoordinator.requestImmediateUpdate()
        }

        if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED, Player.EVENT_MEDIA_ITEM_TRANSITION)) {
            if (events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION)) {
                currentMediaMetadata.value = player.currentMetadata
            }
            val currentMediaId = player.currentMediaItem?.mediaId
            val currentMetadata = player.currentMetadata
            val isPlaying = player.isPlaying

            updateCapsuleWidgets(
                context = this@MusicService,
                title = currentMetadata?.title ?: "Not Playing",
                artist = currentMetadata?.artists?.joinToString(", ") { it.name }.orEmpty(),
                isPlaying = isPlaying,
                thumbnailUrl = currentMetadata?.thumbnailUrl,
            )





            playbackPresenceCoordinator.requestImmediateUpdate()
        }

   if (events.containsAny(Player.EVENT_IS_PLAYING_CHANGED)) {
        playbackPersistence.updateProgressCheckpoint(player.isPlaying)
        scrobbleCoordinator.onPlayerStateChanged(player.isPlaying, player.currentMetadata, duration = player.duration)
    }
    // Discord is reconciled on preference/current-song changes, not on
    // every Media3 events batch. The unsupported gateway does no work.
  }


    override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
        updateNotification()
        val joined = togetherSessionState.value as? com.nikhil.yt.together.TogetherSessionState.Joined
        if (joined?.role is com.nikhil.yt.together.TogetherRole.Guest) {
            if (!isTogetherApplyingRemote()) {
                if (!joined.roomState.settings.allowGuestsToControlPlayback) {
                    scope.launch(SilentHandler) { applyRemoteRoomState(joined.roomState) }
                    return
                }
                requestTogetherControl(
                    com.nikhil.yt.together.ControlAction.SetShuffleEnabled(
                        shuffleEnabled = shuffleModeEnabled,
                    ),
                )
            }
            return
        }
        if (shuffleModeEnabled) {
            applyCurrentFirstShuffleOrder()
        }

        playbackPersistence.scheduleQueueSave()
    }

    override fun onRepeatModeChanged(repeatMode: Int) {
        updateNotification()
        val joined = togetherSessionState.value as? com.nikhil.yt.together.TogetherSessionState.Joined
        if (joined?.role is com.nikhil.yt.together.TogetherRole.Guest) {
            if (!isTogetherApplyingRemote()) {
                if (!joined.roomState.settings.allowGuestsToControlPlayback) {
                    scope.launch(SilentHandler) { applyRemoteRoomState(joined.roomState) }
                    return
                }
                requestTogetherControl(
                    com.nikhil.yt.together.ControlAction.SetRepeatMode(
                        repeatMode = repeatMode,
                    ),
                )
            }
            return
        }
        scope.launch {
            dataStore.edit { settings ->
                settings[RepeatModeKey] = repeatMode
            }
        }

        playbackPersistence.schedulePlayerStateSave(syncToDisk = true)
    }

    override fun onTracksChanged(tracks: Tracks) {
        if (tracks.groups.isEmpty() || !player.isAudioOffloadRequested()) return
        if (player.currentAudioOffloadAvailability() != CapsuleAudioOffloadAvailability.UNSUPPORTED) return

        // The route or selected format changed after the user enabled offload.
        // Keep runtime state and persisted UI state honest: unsupported means OFF.
        player.setOffloadEnabled(false)
        scope.launch(Dispatchers.IO) {
            dataStore.edit { preferences ->
                if (preferences[AudioOffload] == true) {
                    preferences[AudioOffload] = false
                }
            }
        }
        Timber.tag("AudioOffload").i(
            "Disabled audio offload after current format/output became unsupported",
        )
    }

    override fun onPlayerError(error: PlaybackException) {
        super.onPlayerError(error)
        if (GlobalLog.isEnabled) {
            // Record the failure before any early return or queue advance.
            // No exception messages, request URLs, response bodies or credentials.
            Timber.tag("PlaybackFailure").w(
                "code=%d mode=%s positionMs=%d bufferedMs=%d http=%s stage=%s causes=%s",
                error.errorCode,
                if (isCurrentCapsuleVideoItem()) "video" else "audio",
                player.currentPosition,
                player.bufferedPosition,
                error.httpFailureStatus()?.toString() ?: "none",
                audioFailureStage(error, PlaybackFailureClassifier.classify(error, isSignedIntoYouTube())),
                playbackFailureFingerprint(error),
            )
        }
        val karaokeId = player.currentMediaItem?.mediaId
        val karaokeChoice = karaokeId?.let(karaokeRouter::decision)
        if (karaokeRouter.enabled() && karaokeChoice?.version != null) {
            val sourceId = karaokeChoice.sourceId
            // Respect access gates: never try another track after a server refusal.
            if (error.httpStatusCodeOrNull() in setOf(401, 403, 429) ||
                com.nikhil.yt.playback.audio.AudioAccessGate.discipline.stopFor(sourceId) != null ||
                CapsuleAudioEngine.playbackBlockedExceptionOrNull() != null ||
                CapsuleAudioEngine.isBotDetectionException(error) || CapsuleAudioEngine.isRateLimitedException(error)) {
                audioResolveCoordinator.cancelAll()
                pausePlaybackFor("karaoke-access-stop")
                return
            }
            if (error.isExpectedAudioCdnInterruption()) {
                val selection = playbackPositionGeneration.snapshot()
                val index = player.currentMediaItemIndex
                if (cancelledLoadRecoveredId != karaokeId || cancelledLoadRecoveredGeneration != selection) {
                    cancelledLoadRecoveredId = karaokeId
                    cancelledLoadRecoveredGeneration = selection
                    scope.launch {
                        delay(100L)
                        if (player.currentMediaItemIndex == index && player.currentMediaItem?.mediaId == karaokeId &&
                            player.playWhenReady && player.playbackState == Player.STATE_IDLE &&
                            playbackPositionGeneration.isCurrent(selection)) player.prepare()
                    }
                    return
                }
            }
            if (karaokeRouter.fallback(requireNotNull(karaokeId))) {
                audioResolveCoordinator.cancelMedia(sourceId) { playbackUrlCache.remove(sourceId) }
                publishKaraokeSelection()
                recreateAudioSources()
                return
            }
        }

        if (player.currentMediaItem?.mediaId?.startsWith(EXPERIMENTAL_MEDIA_PREFIX) == true) {
            // Never classify an external source failure as a YouTube 403/bot check.
            Timber.tag("CapsuleDiscovery").w(error, "External catalog playback failed")
            pausePlaybackFor("external-source-error")
            return
        }

        if (isCurrentCapsuleVideoItem()) {
            if (error.errorCode == PlaybackException.ERROR_CODE_DECODING_FAILED) {
                // A local MediaCodec failure (e.g. c2.android.opus.decoder after
                // the video surface detaches) does not mean the CDN bytes are bad.
                // Preserve the VIDEO cache and recover the normal AUDIO item.
                Timber.tag("CapsuleVideo").w(error, "VIDEO decoder failed; returning to audio")
                restoreOriginalAudioItem(
                    failureMessage = error.message ?: "Video decoder unavailable",
                    preferredModeAfter = CapsulePlaybackMode.AUDIO,
                    failurePhase = CapsuleVideoPhase.REQUEST_ERROR,
                    invalidateFailedVideo = false,
                )
            } else {
                Timber.tag("CapsuleVideo").w(error, "Video mode failed; restoring original audio item")
                restoreAudioFromVideoFailure(
                    error.message ?: error.cause?.message ?: "Video stream unavailable",
                )
            }
            return
        }

        val currentMediaId = player.currentMediaItem?.mediaId
        val httpStatusCode = error.httpStatusCodeOrNull()
        val accessStop = com.nikhil.yt.playback.audio.audioAccessStopFrom(error)
        val itemUnavailable = currentMediaId != null &&
            (PlaybackFailureClassifier.classify(error, isSignedIntoYouTube()) == PlaybackFailureKind.UNAVAILABLE ||
                (accessStop?.reason == com.nikhil.yt.playback.audio.AudioAccessStopReason.TRACK_REFUSED &&
                    player.currentMediaItem?.let(::isKnownUnavailable) == true))
        if (currentMediaId != null && itemUnavailable &&
            connectivityObserver.isCurrentlyConnected() &&
            com.nikhil.yt.playback.audio.AudioAccessGate.discipline.stopFor() == null &&
            CapsuleAudioEngine.playbackBlockedExceptionOrNull() == null &&
            !CapsuleAudioEngine.isBotDetectionException(error) &&
            !CapsuleAudioEngine.isRateLimitedException(error)
        ) {
            TrackAvailability.record(currentMediaId, PlaybackFailureKind.UNAVAILABLE)
            audioResolveCoordinator.cancelMedia(currentMediaId) { playbackUrlCache.remove(currentMediaId) }
            playbackRecoveryCoordinator.cancelNetworkRecovery()
            handleTerminalPlaybackError(confirmedUnavailable = true)
            return
        }
        // A route can lose validated Internet while an HTTP refusal is
        // already in flight. Never attach that refusal to this song.
        if (currentMediaId != null && httpStatusCode in setOf(401, 403, 410) &&
            !connectivityObserver.isCurrentlyConnected() && accessStop == null
        ) {
            audioResolveCoordinator.cancelMedia(currentMediaId) { playbackUrlCache.remove(currentMediaId) }
            playbackRecoveryCoordinator.recoverFromNetworkError()
            return
        }
        // A single rejected, format-bound CDN URL is not an API entitlement
        // verdict. Renew the URL once, with the same account and client policy,
        // just as an ordinary manual retry would. Never retry a challenge,
        // server waiting period, or ambiguous extraction-level 403.
        if (currentMediaId != null && player.playWhenReady && !forceSabrAudio &&
            connectivityObserver.isCurrentlyConnected() &&
            error.isRecoverableSignedAudio403(currentMediaId) &&
            com.nikhil.yt.playback.audio.AudioAccessGate.discipline.stopFor(currentMediaId) == null &&
            CapsuleAudioEngine.playbackBlockedExceptionOrNull() == null &&
            !CapsuleAudioEngine.isBotDetectionException(error) &&
            !CapsuleAudioEngine.isRateLimitedException(error)
        ) {
            queueSkipBlockedForMediaId = currentMediaId
            if (playbackRecoveryCoordinator.onCdnFailure(currentMediaId, signedUrlRejected = true) ==
                AudioCdnRecoveryAction.TRY_FRESH_URL_SAME_CLIENT
            ) {
                val retryDelay = playbackRecoveryCoordinator.nextRetryDelayMs(currentMediaId)
                if (retryDelay != null) {
                    playbackRecoveryCoordinator.cancelNetworkRecovery()
                    audioResolveCoordinator.cancelMedia(currentMediaId) { playbackUrlCache.remove(currentMediaId) }
                    Timber.tag("PlaybackRecovery").i("CDN 403: renewing one rejected audio URL id=%s", currentMediaId)
                    scheduleStreamRefreshRetry(
                        mediaId = currentMediaId,
                        refreshCipherConfig = false,
                        retryReason = "cdn signed URL rejected (403)",
                        retryDelayMs = minOf(FIRST_SIGNED_URL_REJECTION_DELAY_MS, retryDelay),
                        idleResumeOnly = true,
                    )
                    return
                }
            }
        }
        // Only a verified item-bound CDN 403 after its existing single recovery,
        // or a confirmed track-only stop, may advance the queue. No raw API
        // refusal, challenge, Retry-After or active route gate is eligible.
        if (currentMediaId != null &&
            com.nikhil.yt.playback.audio.AudioAccessGate.discipline.stopFor() == null &&
            CapsuleAudioEngine.playbackBlockedExceptionOrNull() == null &&
            !CapsuleAudioEngine.isBotDetectionException(error) &&
            !CapsuleAudioEngine.isRateLimitedException(error) &&
            (accessStop?.reason == com.nikhil.yt.playback.audio.AudioAccessStopReason.TRACK_REFUSED ||
                (httpStatusCode == 403 && error.isRecoverableSignedAudio403(currentMediaId) &&
                    playbackRecoveryCoordinator.hasUsedCdnRecovery(currentMediaId)))
        ) {
            streamRetryJob?.cancel()
            playbackRecoveryCoordinator.cancelNetworkRecovery()
            audioResolveCoordinator.cancelMedia(currentMediaId) { playbackUrlCache.remove(currentMediaId) }
            handleTerminalPlaybackError(
                autoSkipAfterCdnExhaustion = true,
                allowQueueWrap = false,
            )
            return
        }
        if (httpStatusCode in setOf(401, 403) || accessStop != null) {
            // Raw refusals stop this attempt, not the track. A manually
            // restored network may play it normally; explicit server-wide
            // cooldowns remain enforced by the independent access gate.
            queueSkipBlockedForMediaId = currentMediaId
            streamRetryJob?.cancel()
            playbackRecoveryCoordinator.cancelNetworkRecovery()
            audioResolveCoordinator.cancelAll()
            currentMediaId?.let(playbackUrlCache::remove)
            Timber.tag("PlaybackRecovery").w("AUDIO access-stop id=%s status=%s reason=%s origin=%s remainingMs=%d; no automatic retry",
                currentMediaId ?: "none", httpStatusCode, accessStop?.reason, accessStop?.cooldownOrigin, accessStop?.remainingMs ?: 0L)
            pausePlaybackFor("audio-access-stop")
            return
        }
        if (currentMediaId != null && httpStatusCode == 410) {
            // A CDN 403/410 may still recover on this song. But if all same-song
            // recovery fails, never advance into the next queued song.
            queueSkipBlockedForMediaId = currentMediaId
        }

        // A cancelled obsolete resolve is not a failed CDN request or a rejected
        // extraction client. Media3 can still surface it as Source error when a
        // skip races with source replacement; do not consume the CDN failover or
        // terminal queue-skip budget for that cancellation.
        if (error.isExpectedAudioCdnInterruption()) {
            val selectionGeneration = playbackPositionGeneration.snapshot()
            val selectionIndex = player.currentMediaItemIndex
            Timber.tag("PlaybackRecovery").d(
                "Discarded cancelled AUDIO load id=%s; keeping client recovery budget",
                currentMediaId ?: "none",
            )
            if (currentMediaId != null && player.playWhenReady &&
                (cancelledLoadRecoveredId != currentMediaId ||
                    cancelledLoadRecoveredGeneration != selectionGeneration)
            ) {
                cancelledLoadRecoveredId = currentMediaId
                cancelledLoadRecoveredGeneration = selectionGeneration
                scope.launch {
                    delay(100L)
                    // Only the surviving selected item can be re-prepared, once.
                    // Never resurrect something the listener skipped or paused.
                    if (player.currentMediaItem?.mediaId == currentMediaId &&
                        player.currentMediaItemIndex == selectionIndex &&
                        playbackPositionGeneration.isCurrent(selectionGeneration) &&
                        player.playWhenReady &&
                        player.playbackState == Player.STATE_IDLE
                    ) {
                        Timber.tag("PlaybackRecovery").i(
                            "Recovering current item after obsolete AUDIO load cancellation id=%s",
                            currentMediaId,
                        )
                        player.prepare()
                    }
                }
            }
            return
        }

        if (generateSequence<Throwable>(error) { it.cause }.take(8).any { it is AudioFormatChangedException }) {
            if (currentMediaId != null && playbackRecoveryCoordinator.nextRetryDelayMs(currentMediaId) != null) {
                recreateAudioSources()
            } else pausePlaybackFor("audio-format-recovery-exhausted")
            return
        }

        if (
            currentMediaId != null &&
            CapsuleAudioEngine.isBotDetectionException(error)
        ) {
            /*
             * An explicit bot-check is not a reason to cycle through more
             * identities. Stop this resolve; optional traffic observes its own cooldown.
             */
            CapsuleAudioEngine.markBotDetectionFailure(
                "AUDIO client fallback exhausted",
            )

            playbackUrlCache.remove(currentMediaId)
            audioResolveCoordinator.cancelAll()
            streamRetryJob?.cancel()
            playbackRecoveryCoordinator.cancelNetworkRecovery()

            Timber.tag("MusicService").w(
                "YouTube bot-check for $currentMediaId — optional AUDIO requests cooling down",
            )

            pausePlaybackFor("audio-bot-check")
            return
        }

        if (httpStatusCode == 429 || CapsuleAudioEngine.isRateLimitedException(error) ||
            CapsuleAudioEngine.playbackBlockedExceptionOrNull() != null
        ) {
            if (httpStatusCode == 429 || CapsuleAudioEngine.isRateLimitedException(error)) {
                CapsuleAudioEngine.markRateLimitedFailure()
            }
            streamRetryJob?.cancel()
            playbackRecoveryCoordinator.cancelNetworkRecovery()
            audioResolveCoordinator.cancelAll()
            currentMediaId?.let(playbackUrlCache::remove)
            pausePlaybackFor("audio-rate-limit")
            return
        }

        // A newly observed server gate wins even when the exception itself was local.
        if (currentMediaId != null &&
            audioFailureStage(error, PlaybackFailureKind.GENERIC) == AudioFailureStage.PREPARATION &&
            com.nikhil.yt.playback.audio.AudioAccessGate.discipline.stopFor(currentMediaId) != null
        ) {
            pausePlaybackFor("audio-preparation-access-stop")
            return
        }
        if (audioFailureStage(error, PlaybackFailureKind.GENERIC) == AudioFailureStage.PREPARATION) {
            if (lastPreparationFailure === error) return
            lastPreparationFailure = error
        }
        if (currentMediaId != null && error.isNoPlayableStreamFailure() &&
            !mayRetryAudioPreparation(error, PlaybackFailureClassifier.classify(error, isSignedIntoYouTube()))
        ) {
            /*
             * An answer of "this needs an account" is settled, and asking the same way again gets
             * the same answer. A capture spent eight seconds per song doing exactly that, three
             * songs running, before stopping — and the songs were fine; the VPN exit was not.
             * So the retry is skipped and the verdict recorded, which is what lets the message at
             * the end name the route rather than blame the queue.
             */
            val failureKind = PlaybackFailureClassifier.classify(error, isSignedIntoYouTube())
            val authRequired = failureKind == PlaybackFailureKind.AUTH_REQUIRED
            if (failureKind in setOf(PlaybackFailureKind.AUTH_REQUIRED, PlaybackFailureKind.AGE_RESTRICTED,
                    PlaybackFailureKind.ACCESS_RESTRICTED)) {
                // A track-specific entitlement is never retried or circumvented.
                // Distinct anonymous account walls trigger the existing route guard.
                val routeWide = authRequired && authWallDetector.recordAuthRequired(currentMediaId)
                if (routeWide) queueSkipBlockedForMediaId = currentMediaId
                TrackAvailability.record(currentMediaId, failureKind)
                Timber.tag(CAPSULE_RESOLVE_TAG).w(
                    "AUDIO access denied id=%s kind=%s routeWide=%s; no transport retry",
                    currentMediaId, failureKind, routeWide,
                )
                handleTerminalPlaybackError(
                    confirmedUnavailable = !routeWide,
                    allowQueueWrap = false,
                )
                return
            }

            // If an alternate extractor has already been tried after a CDN
            // failure, do not restart the whole waterfall on "no playable
            // stream". Let the bounded queue-failure guard choose the next song.
            if (playbackRecoveryCoordinator.hasUsedCdnRecovery(currentMediaId)) {
                Timber.tag("PlaybackRecovery").w(
                    "cdn-failover-exhausted id=%s alternate=no-playable-stream; terminal policy",
                    currentMediaId,
                )
                handleTerminalPlaybackError(autoSkipAfterCdnExhaustion = true)
                return
            }

            Timber.tag(CAPSULE_RESOLVE_TAG).w(
                "Audio preparation failed id=%s; no evidence of a temporary failure",
                currentMediaId,
            )
            handleTerminalPlaybackError(allowQueueWrap = false)
            return
        }

        // Resolve failures and CDN read failures have different retry budgets.
        // Access, bot, rate-limit and confirmed unavailability handling above wins.
        if (currentMediaId != null && !forceSabrAudio && error.httpStatusCodeOrNull() == null) {
            val kind = PlaybackFailureClassifier.classify(error, isSignedIntoYouTube())
            if (audioFailureStage(error, kind) == AudioFailureStage.PREPARATION &&
                kind in setOf(PlaybackFailureKind.NETWORK, PlaybackFailureKind.GENERIC)
            ) {
                if (player.playWhenReady && connectivityObserver.isCurrentlyConnected() &&
                    mayRetryAudioPreparation(error, kind) &&
                    com.nikhil.yt.playback.audio.AudioAccessGate.discipline.stopFor(currentMediaId) == null &&
                    !playbackRecoveryCoordinator.hasUsedCdnRecovery(currentMediaId) &&
                    playbackRecoveryCoordinator.claimNoPlayableFreshResolve(currentMediaId)
                ) {
                    playbackRecoveryCoordinator.cancelNetworkRecovery()
                    audioResolveCoordinator.cancelMedia(currentMediaId) { playbackUrlCache.remove(currentMediaId) }
                    scheduleStreamRefreshRetry(
                        mediaId = currentMediaId,
                        refreshCipherConfig = false,
                        retryReason = "temporary audio preparation failure",
                        retryDelayMs = 1500L,
                        idleResumeOnly = true,
                    )
                    return
                }
                Timber.tag("PlaybackRecovery").w("Audio preparation stopped id=%s kind=%s", currentMediaId, kind)
                handleTerminalPlaybackError(allowQueueWrap = false)
                return
            }
        }

        val requiresFreshCdnUrl = error.requiresFreshAudioUrlFor(currentMediaId)
        val sabrTransportFailure = error.sabrTransportFailureFor(currentMediaId)
        if (!isNetworkConnected.value ||
            (error.isTransientNetworkFailure() && !requiresFreshCdnUrl && sabrTransportFailure == null)
        ) {
            // A CDN failure can arrive just as connectivity disappears. Do not leave its rejected
            // generation cached for the eventual reconnect, but do not resolve while offline.
            if (requiresFreshCdnUrl && currentMediaId != null) {
                audioResolveCoordinator.cancelMedia(currentMediaId) { playbackUrlCache.remove(currentMediaId) }
            }
            if (currentMediaId != null && isNetworkConnected.value && error.isTransientNetworkFailure()) {
                weakRoute.onTransportFailure(connectivityManager.activeNetwork?.networkHandle)
                // Do not skip playable music merely because the current link is weak.
                queueSkipBlockedForMediaId = currentMediaId
            }
            playbackRecoveryCoordinator.recoverFromNetworkError()
            return
        }

        // SABR is explicit developer diagnosis only; never turn a failed
        // experimental transport into an automatic client cascade.
        if (currentMediaId != null && sabrTransportFailure != null) {
            audioResolveCoordinator.cancelMedia(currentMediaId) { playbackUrlCache.remove(currentMediaId) }
            pausePlaybackFor("sabr-transport-failed")
            return
        }

        val shouldAttemptStreamRefresh =
            currentMediaId != null && (
                requiresFreshCdnUrl ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ||
                    error.errorCode == PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE ||
                    httpStatusCode in setOf(403, 404, 410, 416, 429, 500, 502, 503)
                )

        if (currentMediaId != null && error.errorCode == PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND) {
            scope.launch(Dispatchers.IO) {
                runCatching { downloadCache.removeResource(currentMediaId) }
                runCatching { AudioCacheIdentity.remove(playerCache, currentMediaId) }
            }
        }

        if (shouldAttemptStreamRefresh && currentMediaId != null) {
            val signedUrlRejected = httpStatusCode == 410
            val cdnTransportFailure = requiresFreshCdnUrl
            // Only actual signed-URL rejections and typed CDN transport failures
            // use the compact two-client failover. HTTP 429/bot/offline have
            // already returned above and must never rotate identities.
            if (signedUrlRejected || cdnTransportFailure) {
                // Only a transient connection reset is eligible for one
                // reconnect. A refused signed URL or no-byte open timeout
                // immediately switches the extractor client, never the same URL.
                val unresponsiveOpen = error.isUnresponsiveCdnOpenFor(currentMediaId)
                if (cdnTransportFailure) {
                    weakRoute.onTransportFailure(connectivityManager.activeNetwork?.networkHandle)
                    queueSkipBlockedForMediaId = currentMediaId
                }
                val recoveryAction = playbackRecoveryCoordinator.onCdnFailure(
                    currentMediaId,
                    signedUrlRejected = signedUrlRejected ||
                        error.audioCdnRefreshRequiredOrNull()?.refreshReason ==
                            com.nikhil.yt.playback.audio.AudioCdnRefreshReason.HOST_COOLDOWN,
                    unresponsiveOpen = unresponsiveOpen,
                )
                if (unresponsiveOpen) {
                    Timber.tag("PlaybackRecovery").w(
                        "cdn-open-timeout id=%s; no same-route reconnect action=%s",
                        currentMediaId, recoveryAction,
                    )
                }

                if (recoveryAction == AudioCdnRecoveryAction.SKIP_TRACK) {
                    audioResolveCoordinator.cancelMedia(currentMediaId) { playbackUrlCache.remove(currentMediaId) }
                    Timber.tag("PlaybackRecovery").w(
                        "cdn-failover-exhausted id=%s status=%s; terminal policy",
                        currentMediaId, httpStatusCode?.toString() ?: "transport",
                    )
                    handleTerminalPlaybackError(autoSkipAfterCdnExhaustion = true)
                    return
                }
                val retryDelay = playbackRecoveryCoordinator.nextRetryDelayMs(currentMediaId)
                if (retryDelay == null) {
                    audioResolveCoordinator.cancelMedia(currentMediaId) { playbackUrlCache.remove(currentMediaId) }
                    handleTerminalPlaybackError(autoSkipAfterCdnExhaustion = true)
                    return
                }

                if (recoveryAction == AudioCdnRecoveryAction.TRY_FRESH_URL_SAME_CLIENT) {
                    // A 403 on one CDN URL does not condemn the issuing client.
                    // Preserve BotGuard/visitor state and the user's client order,
                    // but remove the rejected generation before re-resolving.
                    audioResolveCoordinator.cancelMedia(currentMediaId) {
                        playbackUrlCache.remove(currentMediaId)
                    }
                    Timber.tag("PlaybackRecovery").i(
                        "cdn-recovery id=%s action=fresh-url-same-client delayMs=%d",
                        currentMediaId, minOf(FIRST_SIGNED_URL_REJECTION_DELAY_MS, retryDelay),
                    )
                    scheduleStreamRefreshRetry(
                        mediaId = currentMediaId,
                        refreshCipherConfig = false,
                        retryReason = "cdn fresh signed URL",
                        retryDelayMs = minOf(FIRST_SIGNED_URL_REJECTION_DELAY_MS, retryDelay),
                        forceRecreateSources = true,
                    )
                    return
                }

                if (recoveryAction == AudioCdnRecoveryAction.RETRY_SAME_URL) {
                    // Do not invalidate the signed URL or session; rebuild the
                    // failed Media3 source so it reopens the exact stream once.
                    Timber.tag("PlaybackRecovery").i(
                        "cdn-recovery id=%s action=same-url delayMs=%d",
                        currentMediaId, minOf(250L, retryDelay),
                    )
                    scheduleStreamRefreshRetry(
                        mediaId = currentMediaId,
                        refreshCipherConfig = false,
                        retryReason = "cdn same-url reconnect",
                        retryDelayMs = minOf(250L, retryDelay),
                        forceRecreateSources = true,
                    )
                    return
                }

                // The two recovery actions above exhaust the only allowed recovery.
                handleTerminalPlaybackError(autoSkipAfterCdnExhaustion = true)
                return
            }

            // Non-CDN HTTP errors keep the existing conservative retry rules.
            if (playbackRecoveryCoordinator.hasUsedCdnRecovery(currentMediaId)) {
                handleTerminalPlaybackError(autoSkipAfterCdnExhaustion = true)
                return
            }
            val retryDelay = playbackRecoveryCoordinator.nextRetryDelayMs(currentMediaId)
            if (
                retryDelay == null ||
                !shouldRetryRejectedSignedUrl(httpStatusCode, retryDelay)
            ) {
                handleTerminalPlaybackError()
                return
            }
            CapsuleAudioEngine.clearTrackClientFailures(currentMediaId)
            audioResolveCoordinator.cancelMedia(currentMediaId) {
                playbackUrlCache.remove(currentMediaId)
            }
            scheduleStreamRefreshRetry(
                mediaId = currentMediaId,
                refreshCipherConfig = false,
                retryReason = "http=$httpStatusCode code=${error.errorCode}",
                retryDelayMs = retryDelay,
                forceRecreateSources = true,
            )
            return
        }

        val skipSilenceCurrentlyEnabled = dataStore.get(SkipSilenceKey, false)
        val causeText = (error.cause?.stackTraceToString() ?: error.stackTraceToString()).lowercase()
        val looksLikeSilenceProcessor = skipSilenceCurrentlyEnabled && (
            "silenceskippingaudioprocessor" in causeText || "silence" in causeText
        )

        if (looksLikeSilenceProcessor) {
            scope.launch {
                try {
                    dataStore.edit { settings ->
                        settings[SkipSilenceKey] = false
                    }
                    player.skipSilenceEnabled = false
                    val currentPos = player.currentPosition
                    val targetPos = min(currentPos + 1500L, if (player.duration > 0) player.duration - 1000L else currentPos + 1500L)
                    player.seekTo(targetPos)
                    player.prepare()
                    player.play()
                    return@launch
                } catch (t: Throwable) {
                    if (t is kotlinx.coroutines.CancellationException) throw t
                    Timber.tag("MusicService").e(t, "failed to recover from silence-skipper error")
                }
                handleTerminalPlaybackError()
            }

            return
        }
        handleTerminalPlaybackError()
    }



    private fun createCacheDataSource(): DataSource.Factory {
        val audioHttpClient =
            mediaOkHttpClient
                .newBuilder()
                // Safe transport-level reconnect for an already-resolved CDN GET.
                // No player/InnerTube request or client rotation happens here.
                // Ask for HTTP/2, out loud.
                //
                // This is OkHttp's own default, and saying it changes nothing today. It is here
                // because it is the one thing in this client that decides how many cold sockets a
                // session opens, and a default is the kind of thing a later newBuilder() chain
                // silently takes away.
                //
                // Two captures have every one of 240 googlevideo requests on http/1.1, at 2.0
                // requests per socket. Yet this exact library, at this version, with these
                // headers, negotiates h2 against these same hosts when asked directly -- so the
                // server offers it and something between here and the wire is not taking it.
                // Under h2 a track's slices share one connection instead of opening a new one
                // every other request, and a connection's first request is the only place a
                // refusal has ever landed: 15 of 120 against 0 of 120.
                //
                // AudioCdnSessionStats now reports the protocol mix in its summary line, so the
                // next capture says whether this is ever negotiated without anyone grepping for
                // it.
                .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
                // Direct CDN GETs are idempotent. Restore OkHttp's standard
                // route recovery (DNS alternatives and stale pooled sockets).
                // This neither changes a signed URL nor issues a /player call.
                // HTTP 401/403/429 still reach the existing access policy.
                .retryOnConnectionFailure(true)
                // Preserve the per-operation allowance for slow working routes. Failed opens and
                // reads exit through the bounded fresh-URL recovery path instead of repeating here.
                // See AUDIO_CDN_TIMEOUT_SECONDS for why the allowance is deliberately generous: a
                // dead host and a slow one are indistinguishable until one answers, so abandoning
                // a group is AudioCdnHostHealth's job on evidence, not this stopwatch's.
                .connectTimeout(AUDIO_CDN_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .readTimeout(AUDIO_CDN_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                // A pool of this app's own, because the shared default outlives what googlevideo
                // keeps a socket open for. See AUDIO_CDN_IDLE_CONNECTION_SECONDS.
                .connectionPool(audioCdnConnectionPool)
                .eventListenerFactory { call ->
                    com.nikhil.yt.playback.audio.AudioCdnConnectDiagnostics.forCall(call)
                }
                // Redirects are followed by AudioCdnRedirectInterceptor instead, which declines
                // the ones that would carry a signed link out of the group that issued it. In the
                // capture that found this, every failed open was on the hop after a redirect;
                // later captures showed refusals arriving on direct requests too, so this is one
                // cause of them rather than the only one.
                .followRedirects(false)
                .followSslRedirects(false)
                .addInterceptor(CapsuleAudioRequestInterceptor(guardStreams = true))
                .addInterceptor(
                    AudioCdnRedirectInterceptor(
                        targets = audioCdnRedirectTargets,
                        health = audioCdnHostHealth,
                    ),
                )
                .addNetworkInterceptor(
                    AudioCdnConnectionDiagnosticInterceptor(ledger = audioCdnConnectionLedger),
                )
                .build()
        val networkUpstream =
            // Chunking sits outermost so each bounded request still appears in the CDN diagnostics
            // as its own open, which is how a paced stream is recognised in a capture.
            AudioChunkedDataSource.Factory(
                AudioCdnHostHealthDataSource.Factory(
                    AudioNetworkDiagnosticDataSource.Factory(
                        upstreamFactory =
                            DefaultDataSource.Factory(this, OkHttpDataSource.Factory(audioHttpClient)),
                        beforeNetworkOpen = ::awaitAudioNetworkOpenPermit,
                        onRejectedLink = { spec, status ->
                            val context = spec.customData as? AudioCdnOpenContext
                            if (context != null) {
                                playbackUrlCache.reject(context.mediaId, spec.uri.toString())
                                Timber.tag("PlaybackRecovery").i(
                                    "cdn-link-retired id=%s status=%d", context.mediaId, status,
                                )
                            }
                        },
                        onFirstAudioBytes = { dataSpec ->
                            val context = dataSpec.customData as? AudioCdnOpenContext
                            if (context != null) {
                                audioCdnSkipBurstPolicy.onFirstByte(context.mediaId)
                                playbackUrlCache.markDeliveredAudioBytes(
                                    mediaId = context.mediaId,
                                    streamUrl = dataSpec.uri.toString(),
                                )
                            }
                        },
                    ),
                    health = audioCdnHostHealth,
                ),
                initialChunkBytes = { spec ->
                    val id = spec.key?.let(AudioCacheIdentity::mediaId)
                    audioCdnSkipBurstPolicy.stagedFirstChunkBytes(id, spec.position)
                },
                // A new Wi-Fi/VPN/mobile default route may change the public
                // exit IP that the signed URL was issued to. Do not perform
                // the one-shot same-link read retry across that boundary.
                currentNetworkIdentity = { connectivityManager.activeNetwork?.networkHandle },
                retryTransientOpen = true,
                // A response held by Media3 is not idle in OkHttp's pool,
                // even if its socket has seen no traffic for a minute. Retire
                // released idle connections at every range close, including EOF.
                retireIdleConnections = {
                    audioCdnConnectionPool.evictAll()
                    Timber.tag("AudioCDN").d("cdn-pool-retire reason=long-range-loader-idle")
                },
            )
        val audioTransport = DataSource.Factory {
            CapsuleAudioTransportDataSource(
                direct = networkUpstream.createDataSource(),
                sabr = CapsuleSabrAudioDataSource(beforeNetworkOpen = ::awaitAudioNetworkOpenPermit),
            )
        }
        val streaming = CacheDataSource.Factory().setCache(playerCache)
            .setUpstreamDataSourceFactory(audioTransport)
            .setFlags(FLAG_IGNORE_CACHE_ON_ERROR)
        val offline = CacheDataSource.Factory().setCache(downloadCache).setCacheWriteDataSinkFactory(null)
        return DataSource.Factory { AudioCacheDataSource(streaming.createDataSource(), offline.createDataSource()) }
    }

    private val videoTransportClient: OkHttpClient by lazy {
        val defaultProxySelector = java.net.ProxySelector.getDefault()
        OkHttpClient.Builder()
            .proxySelector(object : java.net.ProxySelector() {
                override fun select(uri: java.net.URI): List<java.net.Proxy> {
                    YouTube.streamProxy?.let { return listOf(it) }
                    return defaultProxySelector?.select(uri)?.takeIf { it.isNotEmpty() }
                        ?: listOf(java.net.Proxy.NO_PROXY)
                }
                override fun connectFailed(uri: java.net.URI, sa: java.net.SocketAddress, ioe: java.io.IOException) {
                    defaultProxySelector?.connectFailed(uri, sa, ioe)
                }
            })
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .dispatcher(okhttp3.Dispatcher().apply {
                maxRequests = 4
                maxRequestsPerHost = 4
            })
            .connectionPool(okhttp3.ConnectionPool(4, 60L, TimeUnit.SECONDS))
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(12, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            // Standard idempotent GET reconnect for a stale socket or route.
            // HTTP access refusals still reach the existing terminal policy.
            .retryOnConnectionFailure(true)
            .addInterceptor { chain ->
                chain.proceed(StreamClientUtils.withFallbackHeaders(chain.request()))
            }
            .addInterceptor(CapsuleVideoStreamInterceptor())
            .addInterceptor(com.nikhil.yt.playback.video.VideoCdnRedirectInterceptor {
                connectivityManager.activeNetwork?.networkHandle
            })
            .build()
    }

    private fun createVideoCacheDataSource(boundedProgressive: Boolean = true): CacheDataSource.Factory {
        // DASH/HLS and progressive share the same VIDEO-only pool and routing memory.
        val rawVideoUpstream = DefaultDataSource.Factory(this, OkHttpDataSource.Factory(videoTransportClient))
        val httpUpstream = DataSource.Factory {
            com.nikhil.yt.playback.video.CapsuleVideoLinkDataSource(rawVideoUpstream.createDataSource())
        }
        return CacheDataSource
            .Factory()
            .setCache(videoCache)
            .setUpstreamDataSourceFactory(
                // VIDEO only: every large CDN read is split into bounded
                // Range requests. Media3 still receives one continuous source;
                // the existing AUDIO cache/stream factory is untouched.
                // HLS already loads bounded media segments and manifests.
                // A progressive Range wrapper must never wrap an m3u8 file.
                if (boundedProgressive) CapsuleVideoChunkedDataSource.Factory(
                    httpUpstream,
                    retireIdleConnections = { videoTransportClient.connectionPool.evictAll() },
                ) {
                    connectivityManager.activeNetwork?.networkHandle
                } else httpUpstream,
            )
            .setFlags(FLAG_IGNORE_CACHE_ON_ERROR)
    }

    private fun createDataSourceFactory(): DataSource.Factory {
        val audioCacheFactory = createCacheDataSource()

        return DataSource.Factory {
            val contract = AudioStreamContract()
            ResolvingDataSource(audioCacheFactory.createDataSource()) { originalSpec ->
                val dataSpec = karaokeSourceSpec(originalSpec)
                // VIDEO never enters the MUSIC loader. A persisted old
                // synthetic item is normalized to its canonical AUDIO ID by
                // createMediaSourceFactory before reaching this resolver.
                val mediaId = dataSpec.key ?: error("No media id")
                // Only a complete legacy file can be trusted without resolving its byte format.
                // Current format-aware caches carry their own length. Consult Room only
                // when an old media-id cache entry without that metadata actually exists.
                val needsLegacyLength = listOf(downloadCache, playerCache).any { cache ->
                    mediaId in cache.keys &&
                        androidx.media3.datasource.cache.ContentMetadata.getContentLength(cache.getContentMetadata(mediaId)) <= 0
                }
                val legacyLength = if (needsLegacyLength) {
                    runBlocking(Dispatchers.IO) { database.format(mediaId).first()?.contentLength }
                } else null
                val downloadedKey = AudioCacheIdentity.completeKey(downloadCache, mediaId, legacyLength)
                val completeKey = downloadedKey ?: AudioCacheIdentity.completeKey(playerCache, mediaId, legacyLength)
                // A fully downloaded offline item still wins. A complete Direct
                // player-cache item cannot silently replace forced SABR.
                if (completeKey != null && (!forceSabrAudio || downloadedKey != null)) {
                    contract.bind(completeKey)
                    songMetadataRecoveryCoordinator.schedule(mediaId)
                    return@ResolvingDataSource dataSpec.buildUpon().setKey(completeKey)
                        .setCustomData(if (downloadedKey != null) AudioCacheSource.DOWNLOAD else AudioCacheSource.PLAYER)
                        .build()
                }

                if (!connectivityObserver.isCurrentlyConnected()) {
                    throw java.io.IOException("Audio is not available locally while offline")
                }

                playbackUrlCache
                    .getForPlayback(
                        mediaId = mediaId,
                        maxPrefetchedAgeMs = AUDIO_PREFETCHED_URL_MAX_AGE_MS,
                    )
                    ?.let { cached ->
                        songMetadataRecoveryCoordinator.schedule(mediaId, cached)
                        return@ResolvingDataSource resolvedAudioDataSpec(
                            dataSpec = dataSpec,
                            playback = cached,
                            contract = contract,
                            source = AudioCdnOpenSource.CACHED,
                        )
                    }

                /*
                 * Await the shared resolve rather than starting one here. The work
                 * itself lives in ioScope, so every caller for this track shares
                 * the same job. A media transition keeps jobs for the current and
                 * next track, while older abandoned prefetches are cancelled
                 * to avoid request bursts during rapid skipping.
                 *
                 * InnerTubeX owns an 18-second engine budget. This 20-second
                 * ceiling only catches a stuck job outside that engine.
                 */
                val loaderWaitStartedAt = System.currentTimeMillis()
                val alreadyRunning = audioResolveCoordinator.hasInFlight(mediaId)

                val playbackData = runBlocking {
                    kotlin.runCatching {
                        withTimeout(AUDIO_RESOLVE_TIMEOUT_MS) {
                            CapsuleAudioEngine.prioritizePlayback(mediaId)
                            Result.success(awaitForegroundAudioResolve(
                                isRelevant = {
                                    withContext(Dispatchers.Main.immediate) {
                                        // Actual period demand and CDN opens share timeline relevance;
                                        // they must not inherit the speculative prefetch eligibility gate.
                                        isAudioLoaderSelectionRelevant(mediaId)
                                    }
                                },
                                resolve = {
                                    CapsuleAudioEngine.prioritizePlayback(mediaId)
                                    audioResolveJob(mediaId, loaderDemand = true).await()
                                },
                            ))
                        }
                    }.getOrElse { failure ->
                        val waitedMs = System.currentTimeMillis() - loaderWaitStartedAt
                        if (failure is TimeoutCancellationException) {
                            Timber.tag(CAPSULE_RESOLVE_TAG).w(
                                failure,
                                "loader ceiling timeout id=%s waitedMs=%d budgetMs=%d",
                                mediaId,
                                waitedMs,
                                AUDIO_RESOLVE_TIMEOUT_MS,
                            )
                        } else if (failure is kotlinx.coroutines.CancellationException) {
                            Timber.tag(CAPSULE_RESOLVE_TAG).d(
                                "loader cancelled id=%s waitedMs=%d",
                                mediaId,
                                waitedMs,
                            )
                        } else {
                            Timber.tag(CAPSULE_RESOLVE_TAG).w(
                                "loader gave up id=%s waitedMs=%d cause=%s",
                                mediaId,
                                waitedMs,
                                failure::class.java.simpleName,
                            )
                        }
                        Result.failure(failure)
                    }
                }.also {
                    val waited = System.currentTimeMillis() - loaderWaitStartedAt
                    /*
                     * "blocked" was a lie for most of these, and it was written at info.
                     *
                     * A capture carried four of them in three seconds for one track, waiting 30,
                     * 14, 9 and 3 milliseconds — the loader asking for a URL it already had.
                     * Nothing was blocked and nobody could have noticed. The word and the level
                     * both said "look here" about the ordinary path, which is how a reader ends
                     * up mistrusting the lines that do matter.
                     *
                     * A wait long enough to be heard is still reported; the rest is debug.
                     */
                    if (waited >= LOADER_WAIT_WORTH_REPORTING_MS) {
                        Timber.tag(CAPSULE_RESOLVE_TAG).i(
                            "loader waited id=%s waitedMs=%d joinedExisting=%s",
                            mediaId,
                            waited,
                            alreadyRunning,
                        )
                    } else {
                        Timber.tag(CAPSULE_RESOLVE_TAG).d(
                            "loader waited id=%s waitedMs=%d joinedExisting=%s",
                            mediaId,
                            waited,
                            alreadyRunning,
                        )
                    }
                }.getOrElse { throwable ->
                    throw com.nikhil.yt.playback.audio.audioResolveLoadFailure(throwable)
                }

                songMetadataRecoveryCoordinator.schedule(mediaId, playbackData)
                return@ResolvingDataSource resolvedAudioDataSpec(
                    dataSpec = dataSpec,
                    playback = playbackData,
                    contract = contract,
                    source =
                        if (alreadyRunning) AudioCdnOpenSource.JOINED_INFLIGHT
                        else AudioCdnOpenSource.ON_DEMAND,
                )
            }
        }
    }

    private fun resolvedAudioDataSpec(
        dataSpec: androidx.media3.datasource.DataSpec,
        playback: CapsuleAudioEngine.PlaybackData,
        contract: AudioStreamContract,
        source: AudioCdnOpenSource,
    ): androidx.media3.datasource.DataSpec {
        val mediaId = requireNotNull(dataSpec.key)
        if (playback.sabrBootstrap == null && playbackUrlCache.isRejected(mediaId, playback.streamUrl)) {
            throw com.nikhil.yt.playback.audio.AudioResolveLoadException(
                java.io.IOException("Resolver returned a previously refused audio link"),
            )
        }
        // Avoid cross-transport partial cache spans and accidental Direct
        // cache hits in the forced SABR experiment.
        val key = AudioCacheIdentity.key(mediaId, playback) +
            if (playback.sabrBootstrap != null) ":sabr" else ""
        contract.bind(key)
        AudioCacheIdentity.setLength(playerCache, key, playback.format.contentLength)
        val sabr = playback.sabrBootstrap
        val uri = if (sabr != null) {
            android.net.Uri.parse("$CAPSULE_AUDIO_SABR_SCHEME://audio/${sabr.videoId}")
        } else playback.streamUrl.toUri()
        // Correlate the extractor's exact link with the existing salted wire
        // diagnostics. Never export a signed URL, token or proxy address.
        if (GlobalLog.isEnabled && sabr == null) {
            Timber.tag("AudioCDN").d(
                "resolve-contract id=%s linkRef=%s source=%s metadataProxy=%s streamProxy=%s",
                mediaId,
                com.nikhil.yt.playback.audio.AudioCdnLinkIdentity.ref(playback.streamUrl),
                source,
                YouTube.proxy?.type()?.name ?: "SYSTEM",
                YouTube.streamProxy?.type()?.name ?: "SYSTEM",
            )
        }
        val openContext: Any = if (sabr != null) {
            CapsuleSabrAudioOpenContext(sabr)
        } else {
            AudioCdnOpenContext(
                mediaId = mediaId,
                resolvedAtElapsedMs = playback.resolvedAtElapsedMs,
                source = source,
                streamClient = playback.streamClient,
                rangeChunkSizeBytes = playback.rangeChunkSizeBytes,
            )
        }
        return dataSpec.buildUpon()
            .setKey(key)
            .setUri(uri)
            .setCustomData(openContext)
            .setHttpRequestHeaders(dataSpec.httpRequestHeaders + playback.streamHeaders)
            .build()
    }

    private suspend fun cacheResolvedPlayback(
        mediaId: String,
        playback: CapsuleAudioEngine.PlaybackData,
        generation: Long,
        resolutionContext: AudioResolutionContext,
        priority: AudioResolvePriority,
    ) {
        val format = playback.format
        var loudness = TrackLoudness(
            playback.audioConfig?.loudnessDb ?: format.loudnessDb,
            playback.audioConfig?.perceptualLoudnessDb ?: format.perceptualLoudnessDb,
        )
        if (!audioResolveCoordinator.isPolicyGenerationCurrent(generation)) return
        try {
            val stored = database.format(mediaId).first()
            loudness = TrackLoudness(
                loudness.loudnessDb ?: stored?.loudnessDb,
                loudness.perceptualLoudnessDb ?: stored?.perceptualLoudnessDb,
            )
            database.upsert(
                FormatEntity(
                    id = mediaId,
                    itag = format.itag,
                    mimeType = format.mimeType.substringBefore(';'),
                    codecs = format.mimeType.substringAfter("codecs=", "").removeSurrounding("\""),
                    bitrate = format.bitrate,
                    sampleRate = format.audioSampleRate,
                    contentLength = format.contentLength ?: C.LENGTH_UNSET.toLong(),
                    loudnessDb = loudness.loudnessDb,
                    perceptualLoudnessDb = loudness.perceptualLoudnessDb,
                    playbackUrl = playback.playbackTracking?.videostatsPlaybackUrl?.baseUrl,
                ),
            )
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (failure: Exception) {
            reportRecoverableException("MusicService", "store resolved audio metadata", failure)
        }
        val resolveContext = currentCoroutineContext()
        audioResolveCoordinator.publishIfCurrent(generation) {
            resolveContext.ensureActive()
            if (resolutionContext != audioResolutionContext()) {
                throw kotlinx.coroutines.CancellationException("Playback context changed before URL publication")
            }
            publishResolvedLoudness(mediaId, loudness)
            playbackUrlCache.put(
                mediaId = mediaId,
                data = playback,
                context = resolutionContext,
            )
        }
    }

    private fun publishResolvedLoudness(
        mediaId: String,
        loudness: TrackLoudness,
    ) {
        freshlyResolvedLoudness[mediaId] = loudness

        if (freshlyResolvedLoudness.size > 128) {
            freshlyResolvedLoudness.keys
                .asSequence()
                .filterNot { it == mediaId }
                .take(freshlyResolvedLoudness.size - 96)
                .forEach(freshlyResolvedLoudness::remove)
        }

        freshlyResolvedLoudnessVersion.update { it + 1L }
    }

    fun resetYouTubeVideoTimeout() {
        CapsuleVideoGuardStore.reset(applicationContext)
        val state = videoPlaybackState.value
        if (state.requestBlockedUntilMs > 0L && state.mode == CapsulePlaybackMode.AUDIO) {
            videoModeSwitchJob?.cancel()
            videoModeSwitchJob = null
            videoResolveCoordinator.cancel()
            cancelVideoRecovery()
            videoPlaybackState.value = state.copy(
                preferredMode = CapsulePlaybackMode.AUDIO,
                phase = CapsuleVideoPhase.IDLE,
                requestBlockedUntilMs = 0L, requestBlockReason = null, message = null,
            )
        } else {
            videoPlaybackState.value = state.copy(requestBlockedUntilMs = 0L, requestBlockReason = null)
        }
        Timber.tag("CapsuleVideoGuard").i("VIDEO cooldown reset by user")
    }

    fun setCapsulePlaybackMode(mode: CapsulePlaybackMode) {
        if (mode == CapsulePlaybackMode.VIDEO && karaokeRouter.enabled()) setKaraokeVersionEnabled(false)
        if (mode == CapsulePlaybackMode.VIDEO) {
            val current = videoPlaybackState.value
            val mediaId = player.currentMediaItem?.mediaId ?: return
            // These checks happen BEFORE publishing preferredMode=VIDEO. A
            // rejected request must never flash RESOLVING in the toggle.
            if (current.videoRequestAlreadyActive ||
                current.hasStableVideoBlock(mediaId, System.currentTimeMillis())
            ) return
            if (CapsuleVideoRequestGuard.isBlocked()) {
                val guard = CapsuleVideoRequestGuard.snapshot()
                val remainingMs = CapsuleVideoRequestGuard.remainingBackoffMs()
                videoPlaybackState.value = current.copy(
                    preferredMode = CapsulePlaybackMode.AUDIO,
                    mode = CapsulePlaybackMode.AUDIO,
                    phase = CapsuleVideoPhase.REQUEST_ERROR,
                    mediaId = mediaId,
                    requestBlockedUntilMs = guard.blockedUntilMs,
                    requestBlockReason = guard.reason,
                    message = "VIDEO requests paused: ${guard.reason}; retry in ${(remainingMs + 999L) / 1000L}s",
                )
                return
            }
        }
        val requestLease = ++videoModeSwitchGeneration
        val requestMediaId = player.currentMediaItem?.mediaId
        when (mode) {
            CapsulePlaybackMode.AUDIO -> {
                videoModeSwitchJob?.cancel()
                videoModeSwitchJob = null
                val current = videoPlaybackState.value
                if (current.preferredMode == CapsulePlaybackMode.AUDIO &&
                    current.mode == CapsulePlaybackMode.AUDIO
                ) return
                lastVideoExitElapsedMs = android.os.SystemClock.elapsedRealtime()
                val video = videoRenderPlayer
                val currentId = player.currentMediaItem?.mediaId
                if (currentId != null && current.presentingVideo && current.mediaId == currentId &&
                    video != null && video.currentMediaItem?.mediaId == currentId &&
                    capsuleVideoSeekCompletes(video.currentPosition, player.duration)
                ) {
                    finishCapsuleVideoTrack(currentId)
                    return
                }
                videoPauseCollapseJob?.cancel()
                videoPauseCollapseJob = null
                videoPlaybackState.value =
                    videoPlaybackState.value.copy(
                        preferredMode = CapsulePlaybackMode.AUDIO,
                    )
                leaveCapsuleVideoMode()
            }
            CapsulePlaybackMode.VIDEO -> {
                if (videoPlaybackState.value.videoRequestAlreadyActive) return
                videoPlaybackState.value =
                    videoPlaybackState.value.copy(
                        preferredMode = CapsulePlaybackMode.VIDEO,
                        preparedVideoReady = player.currentMediaItem?.mediaId?.let {
                            videoCompanion?.hasPreparedClip(it)
                        } == true,
                    )
                // A rapid AUDIO→VIDEO reversal coalesces into one fresh resolve,
                // after the old decoder and recovery job have finished tearing down.
                val elapsed = android.os.SystemClock.elapsedRealtime() - lastVideoExitElapsedMs
                val settleMs = (VIDEO_SWITCH_SETTLE_MS - elapsed).coerceIn(0L, VIDEO_SWITCH_SETTLE_MS)
                if (settleMs == 0L) enterCapsuleVideoMode()
                else {
                    videoPlaybackState.value = videoPlaybackState.value.copy(
                        mode = CapsulePlaybackMode.AUDIO,
                        phase = CapsuleVideoPhase.RESOLVING,
                    )
                    videoModeSwitchJob?.cancel()
                    videoModeSwitchJob = scope.launch {
                        delay(settleMs)
                        videoModeSwitchJob = null
                        if (videoModeSwitchGeneration == requestLease &&
                            player.currentMediaItem?.mediaId == requestMediaId &&
                            videoPlaybackState.value.preferredMode == CapsulePlaybackMode.VIDEO
                        ) {
                            enterCapsuleVideoMode()
                        }
                    }
                }
            }
        }
    }

    /**
     * Activity backgrounding preserves VIDEO selection and clip soundtrack.
     * Media3 owns codec output while the rendering surface is absent.
     */
    fun suspendCapsuleVideoForAppBackground() {
        // Backgrounding is only a visibility change. Keep the committed
        // clip soundtrack and timeline; the screen receiver alone parks VIDEO.
        setVideoAppForeground(false)
    }

    private fun enterCapsuleVideoMode() {
        DownloadPlaybackCoexistence.priority.clear("video-resolve")
        videoRequestedAtMs = android.os.SystemClock.elapsedRealtime()
        cancelVideoRecovery()
        videoResolveCoordinator.cancel()
        videoCompanion?.stop()
        com.nikhil.yt.playback.video.sabr.SabrVideoRegistry.clear()
        if (!canUseCapsuleVideoForScreen()) {
            val currentId = player.currentMediaItem?.mediaId
            videoPlaybackState.value =
                videoPlaybackState.value.copy(
                    preferredMode = CapsulePlaybackMode.VIDEO,
                    mode = CapsulePlaybackMode.AUDIO,
                    phase = CapsuleVideoPhase.IDLE,
                    mediaId = currentId,
                    message = null,
                )
            return
        }

        if (CapsuleVideoRequestGuard.isBlocked()) {
            val guard = CapsuleVideoRequestGuard.snapshot()
            val remainingMs = CapsuleVideoRequestGuard.remainingBackoffMs()
            Timber.tag("CapsuleVideoGuard").w("request-denied id=%s reason=%s remainingMs=%s untilMs=%s",
                player.currentMediaItem?.mediaId, guard.reason, remainingMs, guard.blockedUntilMs)
            videoPlaybackState.value =
                videoPlaybackState.value.copy(
                    preferredMode = CapsulePlaybackMode.AUDIO,
                    mode = CapsulePlaybackMode.AUDIO,
                    phase = CapsuleVideoPhase.REQUEST_ERROR,
                    mediaId = player.currentMediaItem?.mediaId,
                    message = "VIDEO requests paused: ${guard.reason}; retry in ${(remainingMs + 999L) / 1000L}s",
                    requestBlockedUntilMs = guard.blockedUntilMs,
                    requestBlockReason = guard.reason,
                )
            return
        }

        val currentItem = player.currentMediaItem ?: return
        if (isCurrentCapsuleVideoItem()) return

        val canonicalMediaId = currentItem.mediaId.trim()
        if (canonicalMediaId.isBlank()) return

        val currentIndex = player.currentMediaItemIndex
        if (currentIndex < 0) return

        val sourceMetadata = currentItem.metadata ?: player.currentMetadata
        val sourceTitle =
            sourceMetadata?.title
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: currentItem.mediaMetadata.title
                    ?.toString()
                    ?.trim()
                    .orEmpty()
        // A playlist may carry the title without the artist credits.
        // Try the live player metadata before declaring every clip unavailable.
        val sourceArtists = capsuleVideoSourceArtists(
            primary = sourceMetadata?.artists?.map { it.name }.orEmpty(),
            secondary = player.currentMetadata?.artists?.map { it.name }.orEmpty(),
            media3Artist = currentItem.mediaMetadata.artist?.toString()
                ?: player.mediaMetadata.artist?.toString(),
        )
        val sourceDurationSeconds =
            sourceMetadata
                ?.duration
                ?.takeIf { it > 0 }
                ?: player.duration
                    .takeIf { it > 0L && it != C.TIME_UNSET }
                    ?.div(1000L)
                    ?.toInt()

        videoResolveCoordinator.cancel()
        videoOriginalMediaItem = currentItem
        videoOriginalMediaId = canonicalMediaId

        videoPlaybackState.value =
            CapsuleVideoPlaybackState(
                preferredMode = CapsulePlaybackMode.VIDEO,
                mode = CapsulePlaybackMode.AUDIO,
                phase = CapsuleVideoPhase.RESOLVING,
                mediaId = canonicalMediaId,
                videoId = null,
                preparedVideoReady = videoCompanion?.hasPreparedClip(canonicalMediaId) == true,
                message = null,
            )

        // Drop only speculative next-song work before the VIDEO metadata and
        // extractor stages begin. Media3's actual next-period loads remain live.
        audioResolveCoordinator.cancelSpeculativeExcept(setOf(canonicalMediaId)).forEach { id ->
            Timber.tag("CapsuleVideo").i("VIDEO admission: cancelled speculative AUDIO resolve id=%s", id)
        }
        // VIDEO clip matching + extraction is foreground traffic too, even
        // before the separate Media3 VIDEO player reaches BUFFERING. Pause
        // optional file downloads for at most 12s, never AUDIO playback.
        DownloadPlaybackCoexistence.priority.observe(
            mediaId = canonicalMediaId, playWhenReady = player.playWhenReady,
            buffering = true, ready = false, owner = "video-resolve",
        )

        videoResolveCoordinator.resolve(
            request =
                CapsuleVideoResolveRequest(
                    sourceMediaId = canonicalMediaId,
                    title = sourceTitle,
                    artists = sourceArtists,
                    durationSeconds = sourceDurationSeconds,
                    quality = weakRoute.videoQuality(connectivityManager.activeNetwork?.networkHandle, capsuleVideoQuality),
                    artistBrowseIds = (
                        sourceMetadata?.artists.orEmpty() +
                            player.currentMetadata?.artists.orEmpty()
                    ).mapNotNull { it.id?.trim()?.takeIf(String::isNotBlank) }
                        .distinct().take(3),
                    originalVideo = com.nikhil.yt.playback.video.shouldUseCanonicalVideo(
                        sourceMetadata?.isOriginalVideo == true,
                        playbackUrlCache.get(canonicalMediaId)?.videoDetails?.musicVideoType,
                    ),
                ),
            isRelevant = {
                player.currentMediaItem?.mediaId == canonicalMediaId &&
                    videoPlaybackState.value.preferredMode == CapsulePlaybackMode.VIDEO &&
                    videoPlaybackState.value.phase == CapsuleVideoPhase.RESOLVING
            },
            onResult = { resolved ->
                DownloadPlaybackCoexistence.priority.clear("video-resolve")
                resolved.onFailure { throwable ->

                    val noMatchingVideo =
                        isDefiniteNoVideoMatch(throwable)
                    val guard = CapsuleVideoRequestGuard.snapshot().takeIf { it.blockedUntilMs > System.currentTimeMillis() }

                    Timber.tag("CapsuleVideo").w(
                        throwable,
                        if (noMatchingVideo) {
                            "No trustworthy YouTube Music video available for $canonicalMediaId"
                        } else {
                            "YouTube VIDEO request failed for $canonicalMediaId"
                        },
                    )

                    videoOriginalMediaItem = null
                    videoOriginalMediaId = null
                    videoPlaybackState.value =
                        CapsuleVideoPlaybackState(
                            preferredMode = CapsulePlaybackMode.AUDIO,
                            mode = CapsulePlaybackMode.AUDIO,
                            phase =
                                if (noMatchingVideo) {
                                    CapsuleVideoPhase.UNAVAILABLE
                                } else {
                                    CapsuleVideoPhase.REQUEST_ERROR
                                },
                            mediaId = canonicalMediaId,
                            videoId = null,
                            requestBlockedUntilMs = guard?.blockedUntilMs ?: 0L,
                            requestBlockReason = guard?.reason,
                            message =
                                throwable.message
                                    ?: if (noMatchingVideo) {
                                        "Official YouTube Music video unavailable"
                                    } else {
                                        "VIDEO temporarily unavailable — continuing with audio"
                                    },
                        )
                }.onSuccess { video ->
                    // No second NewPipe call and no redundant HTTP warmup.
                    // The VIDEO companion buffers its own bounded Range CDN
                    // stream while the untouched MUSIC player stays audible.
                    if (player.currentMediaItem?.mediaId != canonicalMediaId ||
                        videoPlaybackState.value.preferredMode != CapsulePlaybackMode.VIDEO ||
                        videoPlaybackState.value.phase != CapsuleVideoPhase.RESOLVING
                    ) return@onSuccess

                    startVideoSession(canonicalMediaId, video)
                }
            },
        )
    }

    private fun leaveCapsuleVideoMode() {
        DownloadPlaybackCoexistence.priority.clear("video-resolve")
        com.nikhil.yt.playback.video.sabr.SabrVideoRegistry.clear()
        cancelVideoRecovery()
        // The companion invokes the sound-handoff callback itself. Do not
        // instantly restore volume here: it would erase the 150 ms AUDIO
        // return gap when the user explicitly taps AUDIO.
        videoCompanion?.stop()
        videoResolveCoordinator.cancel()

        val currentItem = player.currentMediaItem ?: run {
            videoPlaybackState.value =
                CapsuleVideoPlaybackState(
                    preferredMode = CapsulePlaybackMode.AUDIO,
                )
            return
        }

        if (!isCurrentCapsuleVideoItem()) {
            videoOriginalMediaItem = null
            videoOriginalMediaId = null
            // Keep the last VIDEO status when going back to AUDIO. A fresh
            // track transition is the only operation that resets diagnostics.
            videoPlaybackState.value = videoPlaybackState.value.copy(
                preferredMode = CapsulePlaybackMode.AUDIO,
                mode = CapsulePlaybackMode.AUDIO,
                firstFrameReady = false,
                preparedVideoReady = videoCompanion?.hasPreparedClip(currentItem.mediaId) == true,
                mediaId = currentItem.mediaId,
            )
            return
        }

        restoreOriginalAudioItem(
            failureMessage = null,
            preferredModeAfter = CapsulePlaybackMode.AUDIO,
        )
    }

    private fun restoreAudioFromVideoFailure(message: String) {
        restoreOriginalAudioItem(
            failureMessage = message,
            preferredModeAfter = CapsulePlaybackMode.AUDIO,
            failurePhase = CapsuleVideoPhase.REQUEST_ERROR,
            invalidateFailedVideo = true,
        )
    }

    private fun restoreOriginalAudioItem(
        failureMessage: String?,
        preferredModeAfter: CapsulePlaybackMode,
        failurePhase: CapsuleVideoPhase = CapsuleVideoPhase.UNAVAILABLE,
        invalidateFailedVideo: Boolean = failureMessage != null,
    ) {
        videoResolveCoordinator.cancel()

        val currentItem = player.currentMediaItem ?: return
        val canonicalMediaId =
            videoOriginalMediaId
                ?.takeIf { it.isNotBlank() }
                ?: currentItem.mediaId
        val currentIndex = player.currentMediaItemIndex
        if (currentIndex < 0) return

        val position = player.currentPosition.coerceAtLeast(0L)
        val wasPlaying = player.playWhenReady
        val original =
            videoOriginalMediaItem
                ?.takeIf { it.mediaId == canonicalMediaId }
                ?: MediaItem.Builder()
                    .setMediaId(canonicalMediaId)
                    .setUri(canonicalMediaId)
                    .setCustomCacheKey(canonicalMediaId)
                    .setMediaMetadata(currentItem.mediaMetadata)
                    .apply {
                        currentItem.localConfiguration?.tag?.let(::setTag)
                    }
                    .build()

        val oldVideoState = videoPlaybackState.value
        val failedVideoId = oldVideoState.videoId
        if (invalidateFailedVideo && !failedVideoId.isNullOrBlank()) {
            YouTubeVideoResolver.invalidate(failedVideoId)
            scope.launch(Dispatchers.IO) {
                /*
                 * VIDEO bytes live in videoCache since the cache split, and the
                 * muxed key now carries an itag suffix, so this has to be a
                 * prefix scan over the right cache rather than one exact key.
                 */
                runCatching {
                    videoCache.keys
                        .filter { key ->
                            (
                                key.startsWith(CAPSULE_VIDEO_CACHE_PREFIX) &&
                                    key
                                        .removePrefix(CAPSULE_VIDEO_CACHE_PREFIX)
                                        .substringBefore(':') == failedVideoId
                            ) || (
                                key.startsWith(CAPSULE_VIDEO_STREAM_CACHE_PREFIX) &&
                                    key.contains(":$failedVideoId:")
                            )
                        }
                        .forEach(videoCache::removeResource)
                }
            }
        }

        videoOriginalMediaItem = null
        videoOriginalMediaId = null
        videoPlaybackState.value = oldVideoState.copy(
            preferredMode = preferredModeAfter,
            mode = CapsulePlaybackMode.AUDIO,
            phase = if (failureMessage == null) oldVideoState.phase else failurePhase,
            firstFrameReady = false,
            mediaId = canonicalMediaId,
            videoId = failedVideoId,
            message = failureMessage ?: oldVideoState.message,
        )

        player.replaceMediaItem(currentIndex, original)
        player.seekTo(currentIndex, position)
        player.prepare()
        player.playWhenReady = wasPlaying
    }

    private fun registerCapsuleScreenStateReceiver() {
        if (screenStateReceiverRegistered) return

        val filter =
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_USER_PRESENT)
            }

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(
                    screenStateReceiver,
                    filter,
                    Context.RECEIVER_NOT_EXPORTED,
                )
            } else {
                registerReceiver(
                    screenStateReceiver,
                    filter,
                )
            }
            screenStateReceiverRegistered = true
        }.onFailure {
            Timber.tag("CapsuleVideo").w(it, "Could not register screen-state receiver")
        }
    }

    private fun unregisterCapsuleScreenStateReceiver() {
        if (!screenStateReceiverRegistered) return

        runCatching {
            unregisterReceiver(screenStateReceiver)
        }
        screenStateReceiverRegistered = false
    }

    private fun canUseCapsuleVideoForScreen(): Boolean {
        if (!screenInteractive) return false

        val keyguardManager =
            getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager

        return keyguardManager?.isKeyguardLocked != true
    }

    private fun isDefiniteNoVideoMatch(throwable: Throwable): Boolean {
        val message =
            generateSequence(throwable) { it.cause }
                .mapNotNull { it?.message }
                .joinToString(" ")
                .lowercase()

        return message.contains(
            "official music video is unavailable for this song",
        ) ||
            message.contains(
                "youtube music did not find a trustworthy official clip",
            ) ||
            message.contains(
                "did not find a matching official video",
            )
    }

    private fun suspendCapsuleVideoForScreenOff() {
        // Unlike an ordinary surface detach, a REAL screen-off must park
        // VIDEO decoding and hand audio back to the canonical MUSIC stream.
        // Keep the selected VIDEO item for a fast seek-aligned resume.
        updateVideoScreenVisibility()
        videoCompanion?.parkForScreenOff()
    }

    private fun resumeCapsuleVideoAfterUnlockIfAllowed() {
        // Recompute from the last real Activity lifecycle signal. Unlocking
        // cannot make an Activity which is actually stopped visible.
        updateVideoScreenVisibility()
    }

    private fun isCurrentCapsuleVideoItem(): Boolean =
        player.currentMediaItem
            ?.localConfiguration
            ?.uri
            ?.scheme
            ?.equals(CAPSULE_VIDEO_SCHEME, ignoreCase = true) == true

    fun retryCurrentFromFreshStream() {
        val mediaId = player.currentMediaItem?.mediaId ?: return
        manuallyRetriedSelection = mediaId to player.currentMediaItemIndex
        streamRetryJob?.cancel()
        streamRetryJob = null
        playbackRecoveryCoordinator.resetRetry(mediaId)
        audioBufferStallRefreshes.remove(mediaId)
        playbackRecoveryCoordinator.cancelNetworkRecovery()
        val sourceId = activeAudioSourceId() ?: mediaId
        CapsuleAudioEngine.clearTrackClientFailures(sourceId)
        audioBufferStallRefreshes.remove(sourceId)

        audioResolveCoordinator.cancelMedia(sourceId) {
            playbackUrlCache.remove(sourceId)
        }
        player.prepare()
        player.playWhenReady = true
    }

    private fun reloadAudioResolveConfig(primaryProfileId: String) {
        streamRetryJob?.cancel()
        streamRetryJob = null
        playbackRecoveryCoordinator.cancelNetworkRecovery(clearWaiting = false)
        audioResolveCoordinator.invalidatePrefetches()
        audioResolveCoordinator.invalidatePolicy(
            invalidatePrefetch = false,
            onInvalidate = playbackUrlCache::clear,
        )
        playbackRecoveryCoordinator.clearRetryBudget()
        // Explicit client changes affect future resolves only. The current
        // already-open stream must keep feeding AudioTrack without a reprepare.
        CapsuleAudioEngine.clearStreamClientFailures()
        Timber.tag(CAPSULE_RESOLVE_TAG).i(
            "Audio client priority updated first=%s; future resolves updated, current playback preserved",
            primaryProfileId,
        )
        prefetchUpcomingAudio()
    }

    private fun recreateAudioSources(
        index: Int = player.currentMediaItemIndex,
        position: Long = player.currentPosition.coerceAtLeast(0L),
        playWhenReady: Boolean = player.playWhenReady,
    ) {
        val queue = (0 until player.mediaItemCount).map(player::getMediaItemAt)
        if (queue.isEmpty()) return
        val timeline = player.currentTimeline
        val shuffled = generateSequence(timeline.getFirstWindowIndex(true)) { window ->
            timeline.getNextWindowIndex(window, REPEAT_MODE_OFF, true)
        }.takeWhile { it != C.INDEX_UNSET }.take(queue.size).toList().toIntArray()
        player.setMediaItems(queue, index.coerceIn(queue.indices), position)
        if (shuffled.size == queue.size) {
            player.setShuffleOrder(DefaultShuffleOrder(shuffled, System.currentTimeMillis()))
        }
        player.prepare()
        player.playWhenReady = playWhenReady
    }

    private fun scheduleStreamRefreshRetry(
        mediaId: String,
        refreshCipherConfig: Boolean,
        retryReason: String,
        retryDelayMs: Long,
        forceRecreateSources: Boolean = false,
        idleResumeOnly: Boolean = false,
    ) {
        val retryPosition = player.currentPosition
        val retryIndex = player.currentMediaItemIndex
        val retryPlayWhenReady = player.playWhenReady
        val retryPositionGeneration = streamRetryIntentGeneration.snapshot()
        val originalError = player.playerError

        streamRetryJob?.cancel()
        streamRetryJob =
            scope.launch {
                if (refreshCipherConfig) {
                    val configChanged =
                        try {
                            withContext(Dispatchers.IO) {
                                CapsuleAudioEngine.refreshAfterStreamRejection()
                            }
                        } catch (cancelled: kotlinx.coroutines.CancellationException) {
                            throw cancelled
                        } catch (error: Exception) {
                            Timber.tag("MusicService").w(
                                error,
                                "Player config refresh failed after $retryReason",
                            )
                            false
                        }

                    if (configChanged) {
                        /*
                         * A changed config explains the rejections, so the clients blamed for them
                         * are given back.
                         *
                         * This used to keep the quarantine, reasoning that a just-rejected profile
                         * should not become eligible again straight away. A capture of ordinary
                         * listening says otherwise: over one minute the same song was refused
                         * through WEB_REMIX, then WEB_CREATOR, then visionOS, then TVHTML5_SIMPLY —
                         * every profile in the plan burned one after another. visionOS carries no
                         * proof-of-origin token at all, so whatever refused it was not about who
                         * was asking; and another song was refused and then played by the very same
                         * profile on the very same CDN host seven seconds later.
                         *
                         * Evidence against a client that a config refresh has just explained is not
                         * evidence at all. Keeping it meant every rejection permanently cost a
                         * profile, so a song that hit a bad minute came out of it on the weakest
                         * client it had, for the rest of playback.
                         */
                        CapsuleAudioEngine.clearTrackClientFailures(mediaId)
                        Timber.tag("MusicService").i(
                            "Player config changed after stream rejection; restoring rejected clients id=%s",
                            mediaId,
                        )
                    }
                }

                delay(retryDelayMs)
                if (
                    player.currentMediaItem?.mediaId != mediaId ||
                    player.currentMediaItemIndex != retryIndex ||
                    !streamRetryIntentGeneration.isCurrent(retryPositionGeneration) ||
                    player.playWhenReady != retryPlayWhenReady ||
                    CapsuleAudioEngine.playbackBlockedExceptionOrNull() != null
                ) {
                    Timber.tag("MusicService").i(
                        "Skipping stream retry id=%s reason=%s sameSelection=%s intentCurrent=%s play=%s state=%d",
                        mediaId, retryReason,
                        player.currentMediaItem?.mediaId == mediaId && player.currentMediaItemIndex == retryIndex,
                        streamRetryIntentGeneration.isCurrent(retryPositionGeneration),
                        player.playWhenReady, player.playbackState,
                    )
                    return@launch
                }

                // A challenge or rate limit may arrive from an in-flight request
                // while this retry is waiting. Recheck all access gates before prepare.
                if (com.nikhil.yt.playback.audio.AudioAccessGate.discipline.stopFor(activeAudioSourceId() ?: mediaId) != null) {
                    pausePlaybackFor("stream-retry-access-stop")
                    return@launch
                }
                if (idleResumeOnly) {
                    // Use the exact same prepare -> play order as the normal Play button.
                    // Never seek, replace the queue, or restart a player that already recovered.
                    if (player.playbackState != Player.STATE_IDLE ||
                        !retryPlayWhenReady || player.playerError == null ||
                        (originalError != null && player.playerError !== originalError)
                    ) {
                        Timber.tag("PlaybackRecovery").i("CDN idle resume no longer needed id=%s state=%d", mediaId, player.playbackState)
                        return@launch
                    }
                    com.nikhil.yt.extensions.prepareIdlePlayback(player, true)
                    Timber.tag("PlaybackRecovery").i("CDN idle resume invoked id=%s", mediaId)
                    return@launch
                }
                prepareAudioSourceRetry(
                    player, retryIndex, retryPosition, retryPlayWhenReady, forceRecreateSources,
                    recreate = { recreateAudioSources(retryIndex, retryPosition, retryPlayWhenReady) },
                )
                Timber.tag("MusicService").i(
                    "Retrying playback for $mediaId after $retryReason",
                )
            }
    }

    private fun PlaybackException.httpStatusCodeOrNull(): Int? =
        // Media3 and the extraction layer use different HTTP exception types.
        // Recognize nested Ktor 403/410 too, rather than treating those as generic failures.
        httpFailureStatus()

    // Use the same typed cause-chain classifier as PlaybackError. Explicit
    // HTTP refusals, certificate failures and arbitrary IO remain non-network.
    private fun PlaybackException.isTransientNetworkFailure(): Boolean =
        networkFailureKind() != null


    private fun createMediaSourceFactory(): MediaSource.Factory {
        // No cache or YouTube request interceptor on experimental third-party streams.
        // Avoids leaking external catalog IDs to our stable InnerTube/Audio CDN path.
        val defaultExternalProxySelector = java.net.ProxySelector.getDefault()
        // The Openverse Range probe and the real Media3 player MUST use the
        // same configured route. Previously the probe respected streamProxy
        // while the external OkHttp player ignored it, causing false positives
        // and region-specific 403/connection failures.
        val externalClient = OkHttpClient.Builder()
            .proxySelector(object : java.net.ProxySelector() {
                override fun select(uri: java.net.URI): List<java.net.Proxy> {
                    YouTube.streamProxy?.let { return listOf(it) }
                    return defaultExternalProxySelector?.select(uri)
                        ?.takeIf { it.isNotEmpty() }
                        ?: listOf(java.net.Proxy.NO_PROXY)
                }
                override fun connectFailed(
                    uri: java.net.URI,
                    sa: java.net.SocketAddress,
                    ioe: java.io.IOException,
                ) { defaultExternalProxySelector?.connectFailed(uri, sa, ioe) }
            })
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor { chain ->
                chain.proceed(chain.request().newBuilder()
                    .header("User-Agent", "CapsuleMusic/1.0")
                    .build())
            }
            .build()
        val externalStreamingSource = DefaultMediaSourceFactory(
            DefaultDataSource.Factory(this, OkHttpDataSource.Factory(externalClient)),
        )
        val dataSourceFactory = createDataSourceFactory()
        val extractorsFactory =
            ExtractorsFactory {
                arrayOf(
                    Mp4Extractor(),
                    FragmentedMp4Extractor(),
                    MatroskaExtractor(),
                    Mp3Extractor(),
                    FlacExtractor(),
                )
            }

        val delegate =
            DefaultMediaSourceFactory(
                dataSourceFactory,
                extractorsFactory,
            )
        val loadErrorHandlingPolicy = CapsuleLoadErrorHandlingPolicy()
        delegate.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)

        return object : MediaSource.Factory {
            override fun createMediaSource(mediaItem: MediaItem): MediaSource {
                if (mediaItem.mediaId.startsWith(EXPERIMENTAL_MEDIA_PREFIX)) {
                    val uri = mediaItem.localConfiguration?.uri
                    val localOffline = mediaItem.mediaId.startsWith("capsule-open:offline:")
                    require(
                        if (localOffline) uri?.scheme == "content" &&
                            uri.authority == "media" &&
                            uri.path?.contains("/downloads/") == true
                        else uri?.scheme == "https"
                    ) {
                        "External item must use HTTPS or a MediaStore Downloads content URL"
                    }
                    if (!localOffline) require(dataStore.get(ExperimentalSourcesEnabledKey, false)) {
                        "Experimental sources are disabled"
                    }
                    return externalStreamingSource.createMediaSource(mediaItem)
                }
                val legacyVideoItem = mediaItem.localConfiguration?.uri?.scheme == CAPSULE_VIDEO_SCHEME
                val musicItem = if (legacyVideoItem) mediaItem.buildUpon()
                    .setUri(mediaItem.mediaId).setCustomCacheKey(mediaItem.mediaId).build() else mediaItem
                val karaokeKey = karaokeRouter.keyFor(musicItem.mediaId)
                val routedItem = when {
                    karaokeKey != null -> musicItem.buildUpon().setCustomCacheKey(karaokeKey.toString()).build()
                    musicItem.localConfiguration?.customCacheKey?.startsWith(KARAOKE_SOURCE_PREFIX) == true ->
                        musicItem.buildUpon().setCustomCacheKey(musicItem.mediaId).build()
                    else -> musicItem
                }
                return delegate.createMediaSource(routedItem)
            }

            override fun getSupportedTypes(): IntArray =
                delegate.getSupportedTypes()

            override fun setDrmSessionManagerProvider(
                drmSessionManagerProvider: DrmSessionManagerProvider,
            ): MediaSource.Factory {
                delegate.setDrmSessionManagerProvider(drmSessionManagerProvider)
                externalStreamingSource.setDrmSessionManagerProvider(drmSessionManagerProvider)
                return this
            }

            override fun setLoadErrorHandlingPolicy(
                loadErrorHandlingPolicy: LoadErrorHandlingPolicy,
            ): MediaSource.Factory {
                delegate.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                externalStreamingSource.setLoadErrorHandlingPolicy(loadErrorHandlingPolicy)
                return this
            }
        }
    }

    private fun updateAudioOffload(enabled: Boolean) {
        player.setOffloadEnabled(
            shouldEnableAudioOffload(
                requested = enabled && !soundStudioNeedsPcm,
                crossfadeDurationMs = crossfadeDurationMs.value,
            ),
        )
    }

    private fun createRenderersFactory() = CapsuleAudioRenderersFactory(this, ::activeStudioSound,
        readStudioPlan = ::lookupStudioPlan, publishStudioPlan = ::rememberStudioPlan,
        readStudioInteractive = { studioInteractive })

    override fun onPlaybackStatsReady(
        eventTime: AnalyticsListener.EventTime,
        playbackStats: PlaybackStats,
    ) {
        val mediaItem = eventTime.timeline.getWindow(eventTime.windowIndex, Timeline.Window()).mediaItem
        // Karaoke playback is not an observation of the original recording.
        if (mediaItem.localConfiguration?.customCacheKey?.startsWith(KARAOKE_SOURCE_PREFIX) == true) return

        if (playbackStats.totalPlayTimeMs >= (
                dataStore[HistoryDuration]?.times(1000f)
                    ?: 30000f
            ) &&
            !dataStore.get(PauseListenHistoryKey, false)
        ) {
            // Analytics describes the item that finished, which can already be absent
            // from the current queue. Do not depend on its asynchronous metadata recovery.
            val historyMetadata = mediaItem.metadata
            val historyEvent = Event(
                songId = mediaItem.mediaId,
                timestamp = LocalDateTime.now(),
                playTime = playbackStats.totalPlayTimeMs,
            )
            database.query {
                try {
                    if (!recordPlayback(historyEvent, historyMetadata)) {
                        Timber.tag("MusicService").w(
                            "Playback history skipped: no metadata for finished item id=%s",
                            historyEvent.songId,
                        )
                    }
                } catch (error: SQLException) {
                    reportRecoverableException(
                        "MusicService", "insert playback-history event id=${historyEvent.songId}", error,
                    )
                }
            }

            scrobbleCoordinator.onPlaybackFinished(
                mediaId = mediaItem.mediaId,
                totalPlayTimeMs = playbackStats.totalPlayTimeMs,
            )

            ioScope.launch {
                try {
                    registerRemoteListeningHistory(mediaItem.mediaId)
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    Timber.tag("MusicService").v(error, "Remote listening-history sync failed")
                }
            }
        }
    }

    private suspend fun registerRemoteListeningHistory(mediaId: String) {
        if (!isRemoteHistorySyncAllowed()) return

        val attemptedUrls = LinkedHashSet<String>()

        suspend fun registerTrackingUrl(url: String): Boolean {
            attemptedUrls += url
            return YouTube.registerPlayback(playbackTracking = url)
                .onFailure {
                    reportException(it)
                }.isSuccess
        }

        val cachedPlaybackUrl = database.format(mediaId).first()?.playbackUrl
        val cachedSuccess = cachedPlaybackUrl?.let { registerTrackingUrl(it) } == true
        if (cachedSuccess) return

        val playbackTracking =
            CapsuleAudioEngine.playerResponseForMetadata(mediaId, null)
                .getOrNull()
                ?.playbackTracking
                ?: return

        for (
            trackingUrl in listOfNotNull(
                playbackTracking.videostatsPlaybackUrl?.baseUrl,
                playbackTracking.videostatsWatchtimeUrl?.baseUrl,
            )
        ) {
            if (trackingUrl.isBlank() || trackingUrl in attemptedUrls) continue
            registerTrackingUrl(trackingUrl)
        }
    }

    /**
     * Whether this resolve carried an account, for the capture rather than for any decision.
     *
     * A whole evening was spent asking whether signing in was what made playback stable, and the
     * captures could not answer it: nothing in them said which requests carried an account, so the
     * two runs had to be told apart by when they were taken. They turned out to be identical, but
     * that took a second experiment to establish rather than a glance at one log.
     *
     * Only the presence of the session cookie is reported. The cookie itself never is.
     */
    private fun isSignedIntoYouTube(): Boolean =
        runCatching { dataStore.get(InnerTubeCookieKey, "").contains("SAPISID") }.getOrDefault(false)

    private suspend fun isRemoteHistorySyncAllowed(): Boolean {
        if (!dataStore.getAsync(YtmSyncKey, true)) return false
        val cookie = dataStore.getAsync(InnerTubeCookieKey, "")
        return cookie.isNotBlank() && cookie.contains("SAPISID")
    }

    private fun createTransientSongFromMedia(media: com.nikhil.yt.models.MediaMetadata): Song {
        val songEntity = SongEntity(
            id = media.id,
            title = media.title,
            duration = media.duration,
            thumbnailUrl = media.thumbnailUrl,
            albumId = media.album?.id,
            albumName = media.album?.title,
            explicit = media.explicit,
        )

        val artists = media.artists.map { artist ->
            ArtistEntity(
                id = artist.id ?: "LA_unknown_${artist.name}",
                name = artist.name,
                thumbnailUrl = if (!artist.thumbnailUrl.isNullOrBlank()) artist.thumbnailUrl else media.thumbnailUrl,
            )
        }

        val album = media.album?.let { alb ->
            AlbumEntity(
                id = alb.id,
                playlistId = null,
                title = alb.title,
                year = null,
                thumbnailUrl = media.thumbnailUrl,
                themeColor = null,
                songCount = 1,
                duration = media.duration,
            )
        }

        return Song(
            song = songEntity,
            artists = artists,
            album = album,
            format = null,
        )
    }

    private fun capturePersistentPlaybackSnapshot(): PersistentPlaybackSnapshot? {
        if (currentQueue == EmptyQueue) return null

        val mediaItemsSnapshot = persistableList(offlinePlaybackQueue.savedItems().mapNotNull { it.metadata })
        if (mediaItemsSnapshot.isEmpty()) return null

        val currentMediaItemIndex = offlinePlaybackQueue.savedIndex()
        val currentPosition = player.currentPosition
        val automixSnapshot = persistableList(automixItems.value.mapNotNull { it.metadata })
        val automixAutoAddedSnapshot =
            synchronized(autoAddedMediaIds) { persistableList(autoAddedMediaIds) }
        val playerState = capturePersistentPlayerState() ?: return null

        return PersistentPlaybackSnapshot(
            queue =
                currentQueue.toPersistQueue(
                    title = queueTitle,
                    items = mediaItemsSnapshot,
                    mediaItemIndex = currentMediaItemIndex,
                    position = currentPosition,
                ),
            automix =
                PersistQueue(
                    title = "automix",
                    items = automixSnapshot,
                    mediaItemIndex = 0,
                    position = 0,
                    automixSeedMediaId =
                        automixRuntime.seedMediaId
                            ?.trim()
                            ?.takeIf { it.isNotBlank() },
                    automixAutoAddedMediaIds = automixAutoAddedSnapshot,
                ),
            playerState = playerState,
        )
    }

    private fun capturePersistentPlayerState(): PersistPlayerState? {
        if (offlinePlaybackQueue.savedItems().isEmpty()) return null
        return PersistPlayerState(
            playWhenReady = player.playWhenReady,
            repeatMode = player.repeatMode,
            shuffleModeEnabled = player.shuffleModeEnabled,
            volume = playerVolume.value,
            currentPosition = player.currentPosition,
            currentMediaItemIndex = offlinePlaybackQueue.savedIndex(),
            playbackState = player.playbackState,
        )
    }

    private fun finishTaskRemovedPlaybackShutdown() {
        runCatching { stopAndClearPlayback() }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                stopForeground(true)
            }
        }
        stopSelf()
    }


    private fun scheduleTogetherShutdown() {
        if (!togetherShutdownGate.tryBegin()) return

        try {
            App.instance.launchLifecycleCleanup {
                try {
                    stopTogetherInternal()
                } catch (cancelled: kotlinx.coroutines.CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    reportRecoverableException(
                        "MusicService",
                        "complete Together shutdown",
                        error,
                    )
                }
            }
        } catch (error: Exception) {
            reportRecoverableException("MusicService", "schedule Together shutdown", error)
        }
    }

    override fun onDestroy() {
        sponsorBlockPlaying.value = false
        sponsorBlock.close()
        sessionArtworkScope.cancel()
        nativeMediaCardCheckJob?.cancel()
        if (::mediaSession.isInitialized && nativeMediaCardFallback.rescueActive) {
            nativeMediaCardFallback.clear()
        }
        DownloadPlaybackCoexistence.priority.clear()
        videoPauseCollapseJob?.cancel()
        videoModeSwitchJob?.cancel()
        videoReturnGapJob?.cancel()
        videoReturnGapJob = null
        cancelVideoRecovery()
        com.nikhil.yt.playback.video.sabr.SabrVideoRegistry.clear()
        videoCompanion?.release()
        videoCompanion = null
        audioBufferStallWatchJob?.cancel()
        audioBufferStallWatchJob = null
        super.onDestroy()
        playbackPersistence.cancelPending()
        unregisterCapsuleScreenStateReceiver()
        unregisterBluetoothReceiver()
        scheduleTogetherShutdown()
        discordPresenceOwner.stop()
        scrobbleCoordinator.destroy()
        lyricsPreloadManager?.destroy()
        lyricsPreloadManager = null
        try {
            connectivityObserver.unregister()
        } catch (error: Exception) {
            reportRecoverableException("MusicService", "unregister connectivity observer", error)
        }
        playbackFocusController.abandonFocus()
        /*
         * onDestroy runs on the main thread. Never fsync the queue here.
         * Task-removal shutdown waits for its IO flush before stopSelf;
         * other destruction paths get a best-effort immutable snapshot.
         */
        try {
            if (dataStore.get(PersistentQueueKey, true)) {
                capturePersistentPlaybackSnapshot()?.let { snapshot ->
                    playbackPersistence.flush(snapshot)
                }
            }
        } catch (error: Exception) {
            reportRecoverableException("MusicService", "capture final playback snapshot", error)
        }
        try {
            mediaSession.release()
            if (::mediaNotificationProvider.isInitialized) mediaNotificationProvider.clear()
        } catch (error: Exception) {
            reportRecoverableException("MusicService", "release media session", error)
        }
        // The callback owns a separate Job, not scopeJob. Its external
        // controller browse/search requests must not outlive this service.
        if (::mediaLibrarySessionCallback.isInitialized) {
            mediaLibrarySessionCallback.dispose()
        }
        try {
            crossfadeAudio?.release()
            crossfadeAudio = null
        } catch (error: Exception) {
            reportRecoverableException("MusicService", "release crossfade audio", error)
        }
        try {
            player.removeListener(this)
            player.removeListener(sleepTimer)
            player.release()
        } catch (error: Exception) {
            reportRecoverableException("MusicService", "release player", error)
        }
        scopeJob.cancel()
    }

    override fun onBind(intent: Intent?): android.os.IBinder? {
        val result = super.onBind(intent) ?: binder
        if (player.mediaItemCount > 0 && player.currentMediaItem != null) {
            currentMediaMetadata.value = player.currentMetadata
            scope.launch {
                delay(50)
                updateNotification()
            }
        }
        return result
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        // Also cover task removal when the Activity's onStop did not run first.
        suspendCapsuleVideoForAppBackground()
        super.onTaskRemoved(rootIntent)
        discordPresenceOwner.stop()

        val stopMusicOnTaskClearEnabled = dataStore.get(StopMusicOnTaskClearKey, false)

        try {
            val state = togetherSessionState.value
            val isHostSessionActive =
                state is com.nikhil.yt.together.TogetherSessionState.Hosting ||
                    state is com.nikhil.yt.together.TogetherSessionState.HostingOnline ||
                    (state is com.nikhil.yt.together.TogetherSessionState.Joined &&
                        state.role is com.nikhil.yt.together.TogetherRole.Host)

            val isPlaybackInactive = player.playbackState == Player.STATE_IDLE || player.mediaItemCount == 0

            if (shouldStopServiceOnTaskRemoved(stopMusicOnTaskClearEnabled, isHostSessionActive, isPlaybackInactive)) {
                if (isHostSessionActive && isPlaybackInactive) {
                    scheduleTogetherShutdown()
                    runCatching { togetherSessionState.value = com.nikhil.yt.together.TogetherSessionState.Idle }
                    stopSelf()
                    return
                }

                if (stopMusicOnTaskClearEnabled) {
                    playbackPersistence.cancelPending()

                    val shutdownSnapshot =
                        if (dataStore.get(PersistentQueueKey, true)) {
                            capturePersistentPlaybackSnapshot()
                        } else {
                            null
                        }

                    if (shutdownSnapshot == null) {
                        finishTaskRemovedPlaybackShutdown()
                        return
                    }

                    /*
                     * Keep the service alive just long enough for the atomic
                     * fsync/rename sequence. Main stays free, while stopSelf
                     * is deferred until persistence has finished.
                     */
                    playbackPersistence.flush(shutdownSnapshot) {
                        withContext(Dispatchers.Main) {
                            finishTaskRemovedPlaybackShutdown()
                        }
                    }
                    return
                }
            }
        } catch (error: Exception) {
            reportRecoverableException("MusicService", "handle task-removal shutdown", error)
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        playbackServiceStartIssued = true
        when (intent?.action) {
            "com.nikhil.yt.ACTION_PREV" -> {
                if (player.hasPreviousMediaItem()) {
                    player.seekToPrevious()
                    player.prepare()
                    player.playWhenReady = true
                }
            }
            "com.nikhil.yt.ACTION_NEXT" -> {
                if (player.hasNextMediaItem()) {
                    player.seekToNext()
                    player.prepare()
                    player.playWhenReady = true
                }
            }
            "com.nikhil.yt.ACTION_PLAY_PAUSE" -> {
                if (player.isPlaying) {
                    player.pause()
                } else {
                    player.play()
                }
            }
            "com.nikhil.yt.ACTION_REWIND" -> {
                // Jumps back exactly 10,000 milliseconds (10 seconds)
                val newPos = (player.currentPosition - 10000).coerceAtLeast(0)
                player.seekTo(newPos)
            }
            "com.nikhil.yt.ACTION_FORWARD" -> {
                player.seekTo(
                    forwardSeekPositionMs(
                        currentPositionMs = player.currentPosition,
                        durationMs = player.duration,
                    ),
                )
            }
        }

        super.onStartCommand(intent, flags, startId)
        return START_NOT_STICKY
    }


    // Media3 handles normal notifications. If it cannot publish one for an
    // active player, check once and use the real platform MediaStyle fallback.
    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        super.onUpdateNotification(session, startInForegroundRequired)
        if (::player.isInitialized && player.isPlaying) scheduleNativeMediaCardCheck()
    }

    inner class MusicBinder : Binder() {
        val service: MusicService
            get() = this@MusicService
    }

    companion object {
        internal fun shouldStopServiceOnTaskRemoved(
            stopMusicOnTaskClearEnabled: Boolean,
            isHostSessionActive: Boolean,
            isPlaybackInactive: Boolean,
        ): Boolean = (isHostSessionActive && isPlaybackInactive) || stopMusicOnTaskClearEnabled

        const val ROOT = "root"
        const val SONG = "song"
        const val ARTIST = "artist"
        const val ALBUM = "album"
        const val PLAYLIST = "playlist"

        const val CHANNEL_ID = "music_channel_01"
        const val NOTIFICATION_ID = 888
        const val ERROR_CODE_NO_STREAM = 1000001

        /* Single tag so a field run can be filtered down to the resolve path. */
        private const val CAPSULE_RESOLVE_TAG = "CapsuleResolve"

        private const val HEALTHY_PLAYBACK_RESET_MS = 5_000L

        /* Do not re-resolve a URL that still has this much life left. */
        private const val PREFETCH_FRESHNESS_MS = 60_000L

        /*
         * Floors for the two blocking resolves in the ResolvingDataSource.
         * They exist so a stalled network cannot pin the loader thread; with
         * prefetch in place they should almost never be reached.
         */
        private const val AUDIO_RESOLVE_TIMEOUT_MS = 20_000L
        const val MAX_CONSECUTIVE_TRACK_FAILURES = 3
    }
}
