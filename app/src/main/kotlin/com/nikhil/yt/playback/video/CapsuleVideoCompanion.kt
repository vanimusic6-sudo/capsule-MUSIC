/* Capsule MUSIC — isolated VIDEO session and sound ownership. GPL-3.0. */
@file:Suppress("UnsafeOptInUsageError")
package com.nikhil.yt.playback.video

import android.content.Context
import android.os.SystemClock
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import com.nikhil.yt.innertube.video.CapsuleVideoDelivery
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.exoplayer.DefaultLoadControl
import com.nikhil.yt.playback.CapsuleAudioRenderersFactory
import com.nikhil.yt.playback.CapsuleStudioSound
import com.nikhil.yt.playback.CapsuleTrackSound
import com.nikhil.yt.playback.CapsuleOpusCodecSelector
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import timber.log.Timber
import kotlin.math.abs

internal fun canSwitchToVideoSound(
    firstFrameRendered: Boolean, ready: Boolean, originalAudioSelected: Boolean,
    musicIsPlaying: Boolean, clipIsPlaying: Boolean,
): Boolean = firstFrameRendered && ready && originalAudioSelected && musicIsPlaying && clipIsPlaying

/**
 * Lead only a COLD, unbuffered startup seek. On progressive streams Media3
 * must first discover the timeline, then seek to the advancing MUSIC clock.
 * A seek often takes about as long as initial READY; targeting today's MUSIC
 * position alone makes it arrive late and triggers a second CDN seek.
 *
 * A buffered seek is cheap and must NOT be predicted forward. The existing
 * post-seek frame/READY/alignment guard still corrects any bad estimate.
 */
internal fun predictedVideoSeekLeadMs(
    musicPlaying: Boolean,
    targetMs: Long,
    bufferedUntilMs: Long,
    previousSeekMs: Long,
    initialReadyMs: Long,
): Long {
    if (!musicPlaying || targetMs <= 0L) return 0L
    if (bufferedUntilMs >= targetMs && bufferedUntilMs - targetMs >= 1_500L) return 0L
    return when {
        previousSeekMs in 150L..3_000L -> previousSeekMs.coerceAtMost(2_000L)
        initialReadyMs in 500L..5_000L -> initialReadyMs.coerceIn(500L, 1_900L)
        else -> 0L
    }
}

internal const val CAPSULE_VIDEO_SOUND_GAP_MS = 180L
internal const val CAPSULE_SOUND_RAMP_STEP_MS = 16L
internal const val CAPSULE_SOUND_RAMP_STEPS = 5

/**
 * The VIDEO player has its own independent network/CDN and must hold enough
 * ahead to survive a brief VPN hand-off without repeatedly starving its
 * soundtrack. The old 6–20s window and 3s rebuffer target were tuned for
 * ideal networks; keep first-frame startup at 1.8s while banking up to 90s
 * within the bounded byte target. Equal low/high time targets keep loading
 * whenever the buffer falls below target. A modest initial runway avoids rapid first-second
 * underruns during CDN window handover. This does not affect AUDIO's buffer.
 */
internal const val CAPSULE_VIDEO_MIN_BUFFER_MS = 90_000
internal const val CAPSULE_VIDEO_MAX_BUFFER_MS = 90_000
internal const val CAPSULE_VIDEO_START_BUFFER_MS = 1_800
// Must allow a full 12s HTTP read timeout before the watchdog retires startup.
internal const val CAPSULE_VIDEO_STARTUP_IDLE_MS = 25_000L
internal const val CAPSULE_VIDEO_STARTUP_HARD_MS = 60_000L
// Do not require another eight seconds of media before recovering on a weak link.
internal const val CAPSULE_VIDEO_REBUFFER_MS = 5_000
// Allow the 12s transport read deadline and one loader reconnect to complete.
internal const val CAPSULE_VIDEO_REBUFFER_IDLE_MS = 20_000L
internal const val CAPSULE_VIDEO_REBUFFER_HARD_MS = 30_000L
internal const val CAPSULE_VIDEO_TARGET_BUFFER_BYTES = 48 * 1024 * 1024

/**
 * Learn only the measured READY latency of successfully prepared VIDEO.
 * A fixed prediction can seek a healthy DASH/SABR player forward and then
 * immediately SEEK it backwards, forcing a second cold CDN range.
 *
 * No background probes, no persisted account or media metadata, and no
 * predictor update on cached-decoder reuse. Outliers do not poison the next
 * song. Two successful samples are needed before replacing the old defaults.
 */
internal class CapsuleVideoReadinessEstimator {
    private data class Reading(var averageMs: Long, var count: Int)
    private val readings = mutableMapOf<CapsuleVideoDelivery, Reading>()

    fun observe(delivery: CapsuleVideoDelivery, readyElapsedMs: Long) {
        if (delivery !in setOf(CapsuleVideoDelivery.DASH, CapsuleVideoDelivery.SABR, CapsuleVideoDelivery.PROGRESSIVE) ||
            readyElapsedMs !in 700L..8_000L) return
        val current = readings[delivery]
        if (current == null) readings[delivery] = Reading(readyElapsedMs, 1)
        else {
            // Smooth large network swings; bound the forward seek to a safe
            // range even when a recent CDN session required a long prepare.
            current.averageMs = ((current.averageMs * 3 + readyElapsedMs) / 4)
                .coerceIn(700L, 6_000L)
            current.count = (current.count + 1).coerceAtMost(10)
        }
    }

    fun prediction(delivery: CapsuleVideoDelivery): Long? =
        readings[delivery]?.takeIf { it.count >= 2 }?.averageMs
}

/**
 * DASH indexes may encode duration as PT241.5S, PT4M1.5S or PT1H3M.
 * A seconds-only parser silently disabled start-near-MUSIC for long clips,
 * forcing a cold decode at zero followed by another network seek.
 * This is metadata only: never parse unbounded manifests or trust a duration
 * outside the player's supported window.
 */
internal fun capsuleIndexedDashDurationMs(manifest: String): Long? {
    if (manifest.length !in 1..64 * 1024) return null
    val duration = Regex("""mediaPresentationDuration\s*=\s*["'](PT[^"']{1,38})["']""")
        .find(manifest)?.groupValues?.get(1) ?: return null
    return runCatching { java.time.Duration.parse(duration).toMillis() }
        .getOrNull()?.takeIf { it in 10_000L..43_200_000L }
}

/**
 * Only an indexed DASH clip carries a reliable duration before Media3 prepare.
 * Start decoding around the advancing MUSIC clock instead of decoding at 0,
 * discarding that frame and performing two network seeks. Unknown lengths,
 * tiny clips and near-EOF switches retain the original safe start-at-zero path.
 */
internal fun capsuleVideoInitialPosition(
    item: MediaItem, audioPositionMs: Long, audioPlaying: Boolean,
    measuredReadyMs: Long? = null,
    canonicalDurationMs: Long? = null,
    likelyCachedWindow: Boolean = false,
): Long? {
    val resolved = item.localConfiguration?.tag as? YouTubeVideoResolver.ResolvedVideo ?: return null
    val duration = when (resolved.delivery) {
        CapsuleVideoDelivery.DASH -> {
            val manifest = resolved.dashManifest ?: return null
            capsuleIndexedDashDurationMs(manifest) ?: return null
        }
        // SABR's signed /player response provides the clip duration before
        // the independent progressive Media3 periods become seekable. Use
        // this to avoid decoding the first 0s frame and then chasing MUSIC
        // forward by 17s (observed on device at 16:09:57).
        CapsuleVideoDelivery.SABR -> resolved.sabrSpec?.durationMs ?: return null
        // Only the very same clip may inherit MUSIC's known duration.
        // Different official video matches can have intros/outros and a different EOF.
        CapsuleVideoDelivery.PROGRESSIVE -> resolved.durationMs ?: canonicalDurationMs
            ?.takeIf { resolved.sourceMediaId == resolved.videoId } ?: return null
        else -> return null
    }
    if (duration !in 10_000L..43_200_000L) return null
    val position = audioPositionMs.coerceAtLeast(0L)
    // The clip may be shorter than MUSIC; do not accidentally start beyond EOF.
    if (position >= duration - 3_000L) return null
    // Latest cold CDN index opens take 2.7–3.4s. Predict READY rather
    // than frame-zero decode, but prefer measured delivery-specific history.
    // Pause, unknown duration and near-EOF paths remain unchanged.
    val prediction = if (!audioPlaying) 0L else if (likelyCachedWindow) 350L else (
        measuredReadyMs?.takeIf { it in 700L..6_000L } ?: when (resolved.delivery) {
            CapsuleVideoDelivery.SABR -> 4_500L
            CapsuleVideoDelivery.DASH -> 3_200L
            else -> 3_500L
        }
    )
    return (position + prediction).coerceAtMost(duration - 3_000L)
}

/** Indexed DASH exposes a ladder of independent signed files rather than
 * a single segment timeline. A fixed supported representation prevents
 * startup bitrate changes from opening a third initialization range.
 * HLS keeps its adaptive selector. Never change selection in response to a refusal. */
internal fun videoTrackSelectionParameters(
    current: androidx.media3.common.TrackSelectionParameters,
    delivery: CapsuleVideoDelivery?,
): androidx.media3.common.TrackSelectionParameters = current.buildUpon()
    .setForceHighestSupportedBitrate(delivery == CapsuleVideoDelivery.DASH)
    .build()

internal class CapsuleVideoCompanion(
    context: Context, factory: MediaSource.Factory, audio: ExoPlayer,
    readStudioSound: () -> CapsuleStudioSound,
    private val scope: CoroutineScope, onSoundOwned: (Boolean) -> Unit,
    onReady: (String) -> Unit, onFailure: (String, Throwable) -> Unit,
    onEnded: (String) -> Unit, onFrameUnavailable: (String) -> Unit,
    onBufferingChanged: (String, Boolean) -> Unit,
    readStudioPlan: (String) -> CapsuleTrackSound? = { null },
    publishStudioPlan: (String, CapsuleTrackSound) -> Unit = { _, _ -> },
    readStudioInteractive: () -> Boolean = { false },
    onSustainedPlayback: (String) -> Unit = {},
    onSurfaceRecovery: ((String) -> Unit)? = null,
) {
    private var idleExpiry: Job? = null
    private val renderers = CapsuleAudioRenderersFactory(context, readStudioSound, useMusicBuffer = false,
        readStudioPlan = readStudioPlan, publishStudioPlan = publishStudioPlan,
        readStudioInteractive = readStudioInteractive)
    val player: ExoPlayer = ExoPlayer.Builder(context)
        // The video soundtrack can create a SECOND Opus decoder while MUSIC is
        // still audible. Use the same Android 17 native in-process preference
        // to reduce media codec IPC on supported devices, without touching
        // the default VP9/AV1/H.264 video decoder ordering.
        .setRenderersFactory(renderers.setMediaCodecSelector(CapsuleOpusCodecSelector)
            .setEnableDecoderFallback(true))
        // AUDIO downloads must not make HLS assume the VIDEO host is fast.
        .setBandwidthMeter(DefaultBandwidthMeter.Builder(context).build())
        .setMediaSourceFactory(factory)
        // HLS stays adaptive; indexed DASH is configured per session below.
        .setTrackSelector(DefaultTrackSelector(context))
        .setLoadControl(DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                CAPSULE_VIDEO_MIN_BUFFER_MS,
                CAPSULE_VIDEO_MAX_BUFFER_MS,
                CAPSULE_VIDEO_START_BUFFER_MS,
                CAPSULE_VIDEO_REBUFFER_MS,
            )
            .setTargetBufferBytes(CAPSULE_VIDEO_TARGET_BUFFER_BYTES)
            .setPrioritizeTimeOverSizeThresholds(false).build())
        .setWakeMode(C.WAKE_MODE_LOCAL)
        .build().apply { addListener(renderers) }
    internal val frameRetention = CapsuleVideoFrameRetention(player, scope)
    private val session = CapsuleVideoSession(
        audio, player, scope, onSoundOwned, onReady, onFailure, onEnded, onFrameUnavailable, onBufferingChanged,
        onSustainedPlayback = onSustainedPlayback,
        onSurfaceRecovery = onSurfaceRecovery,
    )
    init {
        player.addAnalyticsListener(object : AnalyticsListener {
            override fun onLoadCompleted(eventTime: AnalyticsListener.EventTime, info: LoadEventInfo, data: MediaLoadData) {
                if (session.awaitingPresentation) {
                    session.noteStartupLoadCompleted(info.bytesLoaded, info.elapsedRealtimeMs - info.loadDurationMs)
                    Timber.tag("CapsuleVideo").i(
                        "VIDEO startup load type=%s host=%s bytes=%s ms=%s", data.dataType, info.uri.host, info.bytesLoaded, info.loadDurationMs)
                }
            }
            override fun onLoadError(eventTime: AnalyticsListener.EventTime, info: LoadEventInfo, data: MediaLoadData,
                error: java.io.IOException, wasCanceled: Boolean) {
                if (session.awaitingPresentation && !wasCanceled) Timber.tag("CapsuleVideo").w(
                    "VIDEO startup load error type=%s bytes=%s ms=%s failure=%s cause=%s", data.dataType,
                    info.bytesLoaded, info.loadDurationMs, error.javaClass.simpleName,
                    generateSequence(error as Throwable?) { it.cause }.take(12).lastOrNull()?.javaClass?.simpleName ?: "none")
            }
            override fun onVideoDecoderInitialized(eventTime: AnalyticsListener.EventTime, decoderName: String,
                initializedTimestampMs: Long, initializationDurationMs: Long) {
                if (session.awaitingPresentation) Timber.tag("CapsuleVideo").i(
                    "VIDEO startup decoder=%s ms=%s", decoderName, initializationDurationMs)
            }
            override fun onAudioDecoderInitialized(eventTime: AnalyticsListener.EventTime, decoderName: String,
                initializedTimestampMs: Long, initializationDurationMs: Long) {
                if (session.awaitingPresentation) Timber.tag("CapsuleCodec").i(
                    "video-audio-decoder=%s initMs=%s", decoderName, initializationDurationMs)
            }
            override fun onDownstreamFormatChanged(eventTime: AnalyticsListener.EventTime, mediaLoadData: MediaLoadData) {
                if (mediaLoadData.trackType == C.TRACK_TYPE_VIDEO) mediaLoadData.trackFormat?.let {
                    Timber.tag("CapsuleVideo").i("VIDEO format width=%s height=%s fps=%s bitrate=%s", it.width, it.height, it.frameRate, it.bitrate)
                }
                if (mediaLoadData.trackType == C.TRACK_TYPE_AUDIO) mediaLoadData.trackFormat?.let {
                    Timber.tag("CapsuleCodec").i(
                        "video-audio-format id=%s mime=%s bitrate=%s rate=%s",
                        it.id ?: "unknown", it.sampleMimeType ?: "unknown", it.bitrate, it.sampleRate)
                }
            }
            override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
                if (droppedFrames > 5) Timber.tag("CapsuleVideo").i("VIDEO dropped frames=%s intervalMs=%s", droppedFrames, elapsedMs)
            }
        })
    }
    fun start(id: String, item: MediaItem, volume: Float) {
        idleExpiry?.cancel(); idleExpiry = null
        frameRetention.clear()
        val delivery = (item.localConfiguration?.tag as? YouTubeVideoResolver.ResolvedVideo)?.delivery
        player.trackSelectionParameters = videoTrackSelectionParameters(player.trackSelectionParameters, delivery)
        session.start(id, item, volume, startupBudgetMs = CAPSULE_VIDEO_STARTUP_IDLE_MS)
    }
    fun setForeground(value: Boolean) = session.setForeground(value)
    /** Actual screen-off only: stop hidden VIDEO decoding, keep its prepared stream. */
    fun parkForScreenOff() = session.parkForScreenOff()
    // Read-only status for the toggle indicator; does not alter session playback.
    fun hasPreparedClip(mediaId: String): Boolean = session.hasPreparedClip(mediaId)
    fun canResume(item: MediaItem): Boolean = session.canResume(item)
    fun setSurfaceAttached(value: Boolean) = session.setSurfaceAttached(value)
    fun setVolume(value: Float) = session.setVolume(value)
    fun seekTo(positionMs: Long) = session.seekTo(positionMs)
    /** Natural VIDEO completion must never sync/rewind the canonical AUDIO clock. */
    fun stopForCompletedClip() {
        idleExpiry?.cancel(); idleExpiry = null
        frameRetention.retainExitFrame()
        session.stop(synchronizeMusic = false)
    }
    fun stop() {
        frameRetention.retainExitFrame()
        val keep = player.playbackState == Player.STATE_READY && player.duration > 0L
        session.stop(keepPrepared = keep)
        idleExpiry?.cancel()
        idleExpiry = if (keep) scope.launch {
            // One paused decoder, only for quick mode toggles. Standard Media3
            // decoder retention remains bounded to 20 seconds; no re-extraction
            // or second decoder for repeated explicit AUDIO/VIDEO toggles.
            delay(20_000L)
            session.stop()
            idleExpiry = null
        } else null
    }
    fun release() {
        idleExpiry?.cancel(); idleExpiry = null
        frameRetention.release(); session.release(); player.release()
    }
}

/**
 * One owner for decoder readiness, surface lifetime, timeline alignment and
 * sound. Callbacks do not depend on Media3's READY/tracks/frame event order.
 * Every asynchronous completion is leased to a session generation.
 */
internal class CapsuleVideoSession(
    private val audio: Player,
    private val video: Player,
    private val scope: CoroutineScope,
    private val onSoundOwned: (Boolean) -> Unit,
    private val onReady: (String) -> Unit,
    private val onFailure: (String, Throwable) -> Unit,
    private val onEnded: (String) -> Unit,
    private val onFrameUnavailable: (String) -> Unit,
    private val onBufferingChanged: (String, Boolean) -> Unit = { _, _ -> },
    private val clockMs: () -> Long = SystemClock::elapsedRealtime,
    private val onSustainedPlayback: (String) -> Unit = {},
    private val onSurfaceRecovery: ((String) -> Unit)? = null,
) {
    private var id: String? = null
    private var generation = 0L
    private var foreground = true
    private var surfaceAttached = false
    // A temporarily hidden/removed surface after a successful attachment is
    // normal (mini-player, navigation, rotation). Only a COLD session that
    // never received any output surface is eligible for the 8s UI timeout.
    private var surfaceEverAttachedForSession = false
    // Physical frame lifetime differs from a session's presentation lifetime.
    // Media3 does not emit another first-frame event for a retained surface.
    private var preparedFrameAvailable = false
    private var firstFrame = false
    private var renderedFrameRevision = 0L
    private var startupLoadRevision = 0L
    // DASH's aggregate bufferedPosition is the minimum of both tracks. A
    // completed index or segment on either track is genuine startup progress.
    // Ignore a late completion from an earlier preparation of this player.
    fun noteStartupLoadCompleted(bytes: Long, loadStartedAtMs: Long) {
        if (id != null && !committed && bytes > 0L && loadStartedAtMs >= startedAtMs) startupLoadRevision++
    }
    private var surfaceRecoveryRequested = false
    private var frameReported = false
    private var ownsSound = false
    private var audible = false
    private var soundGain = 0f
    private var aligned = false
    private var catchupPending = false
    private var seekStartedAtMs: Long? = null
    private var seekLatencyMs = 0L
    private var startupReadyMs = 0L
    private var startupBudgetMs = CAPSULE_VIDEO_STARTUP_IDLE_MS
    private var committed = false
    private var reportedBuffering = false
    private var volume = 1f
    private var seamJob: Job? = null
    private var watchdog: Job? = null
    private var starting = false
    private var synchronizingSeek = false
    private var previousPauseAtEnd: Boolean? = null
    private var shadowBoundarySeek: Long? = null
    private var deferredVideoSeekMs: Long? = null
    private var startedAtMs = 0L
    private var readyReported = false
    private var reusedThisSession = false
    private var likelyCachedStartup = false
    // A hint, not a cache hit guarantee: the cache can evict bytes at any
    // time. Keep only the most recently proven DASH window, not signed URLs.
    private data class BufferedDashWindow(
        val clipId: String, val videoItag: Int, val audioItag: Int?,
        val fromMs: Long, val untilMs: Long, val observedAtMs: Long,
    ) {
        fun covers(stream: YouTubeVideoResolver.ResolvedVideo, positionMs: Long, nowMs: Long): Boolean =
            stream.delivery == CapsuleVideoDelivery.DASH && clipId == stream.videoId &&
                videoItag == stream.videoFormat.itag && audioItag == stream.audioFormat?.itag &&
                nowMs - observedAtMs in 0L..2_700_000L && positionMs >= fromMs &&
                positionMs <= untilMs - 2_000L
    }
    private var lastBufferedDashWindow: BufferedDashWindow? = null
    private val readinessEstimator = CapsuleVideoReadinessEstimator()
    // The source factory replaces the synthetic URI with the CDN URI in the
    // published timeline. Compare original requests, not the rewritten item.
    private var preparedItem: MediaItem? = null
    fun hasPreparedClip(mediaId: String): Boolean =
        preparedItem?.mediaId == mediaId && video.playbackState == Player.STATE_READY
    fun canResume(item: MediaItem): Boolean =
        canReusePreparedVideo(preparedItem, item, video.playbackState)
    private val rendering get() = foreground && surfaceAttached
    private val hasAudio get() = video.currentTracks.groups.any {
        it.type == C.TRACK_TYPE_AUDIO && it.isSelected
    }
    private val ready get() = video.playbackState == Player.STATE_READY && hasAudio
    val awaitingPresentation get() = id != null && !committed

    private val audioListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM &&
                ownsSound && audio.currentMediaItem?.mediaId == id && id != null) {
                rewindSilentAudioBoundary()
            }
        }
        override fun onEvents(player: Player, events: Player.Events) {
            if (id == null) return
            if (audio.currentMediaItem?.mediaId != id) { stop(); return }
            if (ownsSound && audio.playWhenReady && audio.playbackState == Player.STATE_ENDED && !synchronizingSeek) {
                rewindSilentAudioBoundary()
                return
            }
            video.playWhenReady = audio.playWhenReady && (rendering || committed)
            video.playbackParameters = audio.playbackParameters
            evaluate()
        }
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo, newPosition: Player.PositionInfo, reason: Int,
        ) {
            if (id == null || audio.currentMediaItem?.mediaId != id) return
            if (reason == Player.DISCONTINUITY_REASON_SEEK || reason == Player.DISCONTINUITY_REASON_SEEK_ADJUSTMENT) {
                val internalBoundary = shadowBoundarySeek
                shadowBoundarySeek = null
                if (synchronizingSeek || (internalBoundary != null && newPosition.positionMs == internalBoundary)) return
                if (capsuleVideoSeekCompletes(audio.currentPosition, video.duration)) {
                    finishClip()
                    return
                }
                firstFrame = false
                preparedFrameAvailable = false
                if (!committed) {
                    seekStartedAtMs = null
                    catchupPending = false
                    frameReported = false
                    onFrameUnavailable(id!!)
                    if (seamJob?.isActive == true) returnSound()
                }
                aligned = true
                video.seekTo(targetPosition())
            }
        }
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (id != null && mediaItem?.mediaId != id) stop()
        }
    }
    private val videoListener = object : Player.Listener {
        override fun onRenderedFirstFrame() {
            renderedFrameRevision++
            if (id == null) return
            if (!rendering) {
                Timber.tag("CapsuleVideo").d("VIDEO frame before presentation foreground=%s attached=%s", foreground, surfaceAttached)
                return
            }
            seekStartedAtMs?.let {
                // Learn observed seek cost without letting an anomalous stall
                // bias later video starts indefinitely.
                seekLatencyMs = (clockMs() - it).coerceIn(0L, 2_500L)
                seekStartedAtMs = null
            }
            firstFrame = true
            preparedFrameAvailable = true
            Timber.tag("CapsuleVideo").i("first-frame session=%s generation=%s prepareMs=%s", id, generation,
                (clockMs() - startedAtMs).coerceAtLeast(0L))
            evaluate()
        }
        override fun onEvents(player: Player, events: Player.Events) = evaluate()
        override fun onPlayerError(error: PlaybackException) = fail(error)
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY && id != null && !readyReported) {
                readyReported = true
                val preparedMs = (clockMs() - startedAtMs).coerceAtLeast(0L)
                startupReadyMs = if (reusedThisSession) 0L else preparedMs
                if (!reusedThisSession && !likelyCachedStartup) {
                    val delivery = (preparedItem?.localConfiguration?.tag as?
                        YouTubeVideoResolver.ResolvedVideo)?.delivery
                    delivery?.let { readinessEstimator.observe(it, preparedMs) }
                }
                Timber.tag("CapsuleVideo").i("VIDEO timing ready session=%s prepareMs=%s", id,
                    preparedMs)
            }
            if (playbackState == Player.STATE_ENDED && id != null) {
                // VIDEO end is a real track completion, never a recoverable network error.
                finishClip()
                return
            }
            evaluate()
        }
    }
    init { video.volume = 0f; video.addListener(videoListener) }

    private fun targetPosition(): Long =
        capsuleVideoStartupSeek(audio.currentPosition, video.duration)

    private fun startupSeekTarget(predictSeekLatency: Boolean = true): Long {
        // A shorter clip requested while AUDIO is already past EOF starts at 0.
        // Prediction must not offset that explicit reset or a paused seek.
        val duration = capsuleKnownDuration(video.duration)
        val pastEnd = duration != null && audio.currentPosition >= duration
        val target = targetPosition()
        val prediction = if (predictSeekLatency && !pastEnd) {
            predictedVideoSeekLeadMs(
                musicPlaying = audio.isPlaying,
                targetMs = target,
                bufferedUntilMs = video.bufferedPosition,
                previousSeekMs = seekLatencyMs,
                initialReadyMs = startupReadyMs,
            )
        } else 0L
        // Unknown-duration timelines may have unbounded positions. Never overflow.
        val predictedTarget = if (target > Long.MAX_VALUE - prediction) Long.MAX_VALUE else target + prediction
        return capsuleClampDecoderSeek(predictedTarget, video.duration)
    }

    /**
     * MUSIC stays the canonical queue owner. If we entered a shorter VIDEO
     * from a MUSIC position already beyond VIDEO EOF, rewind ONLY the silent
     * shadow clock after acquiring VIDEO sound. Otherwise MUSIC would advance
     * the queue early while the newly restarted VIDEO is still playing.
     */
    // Media3's per-item end barrier preserves the canonical queue and user
    // repeat/shuffle. It is leased only while VIDEO owns sound.
    private fun acquireShadowEndGuard() {
        val exo = audio as? ExoPlayer ?: return
        if (previousPauseAtEnd == null) {
            previousPauseAtEnd = exo.getPauseAtEndOfMediaItems()
            exo.setPauseAtEndOfMediaItems(true)
        }
    }

    private fun releaseShadowEndGuard() {
        val previous = previousPauseAtEnd
        previousPauseAtEnd = null
        shadowBoundarySeek = null
        if (previous != null) (audio as? ExoPlayer)?.setPauseAtEndOfMediaItems(previous)
    }

    private fun rewindSilentAudioBoundary() {
        if (!ownsSound || synchronizingSeek || id == null || audio.currentMediaItem?.mediaId != id) return
        // The audio clock is silent. Keep it inside its cached tail, not at EOF,
        // and never send this internal seek back to the visible clip.
        val target = ((capsuleKnownDuration(audio.duration) ?: audio.currentPosition) - 10_000L).coerceAtLeast(0L)
        shadowBoundarySeek = target
        synchronizingSeek = true
        try {
            audio.seekTo(target)
            audio.playWhenReady = true
        } finally {
            synchronizingSeek = false
        }
    }

    private fun alignSilentAudioAfterClipRestart() {
        val clipDuration = capsuleKnownDuration(video.duration) ?: return
        if (audio.currentPosition < clipDuration) return
        val safeShadowPosition = capsuleClampDecoderSeek(video.currentPosition, audio.duration)
        synchronizingSeek = true
        try {
            audio.seekTo(safeShadowPosition)
        } finally {
            synchronizingSeek = false
        }
    }

    private fun finishClip() {
        val finishedId = id ?: return
        // Clear the lease before the callback can advance MUSIC's queue. This
        // makes ENDED, EOF seek and a concurrent next-track event idempotent.
        stop(synchronizeMusic = false)
        onEnded(finishedId)
    }

    /**
     * Service-owned VIDEO seek: update the canonical silent clock without
     * re-entering the audio discontinuity listener and overwriting the clip seek.
     */
    fun seekTo(positionMs: Long) {
        val currentId = id ?: return
        if (audio.currentMediaItem?.mediaId != currentId) { stop(synchronizeMusic = false); return }
        // Before the manifest/timeline establishes a real duration, an
        // arbitrary far seek can push some extractors past their last segment.
        // Store only the intent and clamp/apply once the duration is known.
        if (capsuleKnownDuration(video.duration) == null) {
            deferredVideoSeekMs = positionMs.coerceAtLeast(0L)
            return
        }
        if (capsuleVideoSeekCompletes(positionMs, video.duration)) { finishClip(); return }
        val target = capsuleClampDecoderSeek(positionMs, video.duration)
        if (!committed) {
            firstFrame = false
            preparedFrameAvailable = false
            frameReported = false
            seekStartedAtMs = null
            catchupPending = false
            onFrameUnavailable(currentId)
        }
        aligned = true
        video.seekTo(target)
        synchronizingSeek = true
        try {
            val shadowTarget = if (capsuleVideoSeekCompletes(target, audio.duration))
                ((capsuleKnownDuration(audio.duration) ?: target) - 10_000L).coerceAtLeast(0L)
                else capsuleClampDecoderSeek(target, audio.duration)
            audio.seekTo(shadowTarget)
        } finally {
            synchronizingSeek = false
        }
    }

    private fun seekForStartup(target: Long) {
        preparedFrameAvailable = false
        firstFrame = false
        frameReported = false
        seekStartedAtMs = clockMs()
        id?.let(onFrameUnavailable)
        video.seekTo(capsuleClampDecoderSeek(target, video.duration))
    }

    private fun evaluate() {
        val current = id ?: return
        if (starting) return
        if (audio.currentMediaItem?.mediaId != current) { stop(); return }
        val deferredSeek = deferredVideoSeekMs
        if (deferredSeek != null && capsuleKnownDuration(video.duration) != null) {
            deferredVideoSeekMs = null
            seekTo(deferredSeek)
            return
        }
        // VIDEO has an independent loader and soundtrack. Audio READY alone
        // must not release downloads while VIDEO is preparing/rebuffering.
        com.nikhil.yt.playback.audio.DownloadPlaybackCoexistence.priority.observe(
            mediaId = current,
            playWhenReady = audio.playWhenReady && (rendering || committed),
            buffering = !committed || video.playbackState == Player.STATE_BUFFERING,
            ready = committed && ready,
            owner = "video",
            bufferedAheadMs = (video.bufferedPosition - video.currentPosition).coerceAtLeast(0L),
        )
        // After the first presentation, VIDEO owns the session through seeks,
        // buffering, pauses and detached surfaces. Silence while loading is
        // part of VIDEO; playing MUSIC underneath it would change the mode.
        if (committed) {
            val buffering = video.playbackState == Player.STATE_BUFFERING
            if (reportedBuffering != buffering) {
                reportedBuffering = buffering
                onBufferingChanged(current, buffering)
                Timber.tag("CapsuleVideo").i("buffering=%s session=%s; VIDEO retained", buffering, current)
            }
            ensureWatchdog()
            return
        }
        if (!ownsSound && !audio.playWhenReady && rendering && ready && firstFrame &&
            abs(video.currentPosition - targetPosition()) > 50L) {
            aligned = true
            catchupPending = false
            seekForStartup(targetPosition())
            return
        }
        // Music has advanced during extraction/buffering. Align at readiness,
        // before silencing MUSIC, then wait for the post-seek decoded frame.
        if (!ownsSound && !aligned && rendering && ready) {
            val target = targetPosition()
            val delivery = (preparedItem?.localConfiguration?.tag as?
                YouTubeVideoResolver.ResolvedVideo)?.delivery
            // A forward correction on an indexed clip can discard the only
            // decoded frames immediately after READY. Wait for its runway
            // instead of forcing a second network load while MUSIC plays.
            if (delivery == CapsuleVideoDelivery.DASH && audio.isPlaying &&
                target - video.currentPosition > 400L &&
                video.bufferedPosition < capsuleClampDecoderSeek(target + 2_000L, video.duration)) {
                ensureWatchdog()
                return
            }
            aligned = true
            if (abs(video.currentPosition - target) > 400L) {
                val predictedTarget = startupSeekTarget()
                Timber.tag("CapsuleVideo").i(
                    "VIDEO timing align session=%s deltaMs=%s leadMs=%s",
                    current, target - video.currentPosition, predictedTarget - target,
                )
                catchupPending = true
                seekForStartup(predictedTarget)
                ensureWatchdog()
                return
            }
        }
        // A slow first seek can finish behind MUSIC. Correct it once, only
        // inside the available buffer. Never chase MUSIC with a seek loop.
        if (!ownsSound && catchupPending && rendering && ready && firstFrame) {
            // A second seek is permitted only inside an already-buffered
            // window. A bounded 400ms lead compensates the moving music clock
            // while the post-seek frame is decoded. NEVER reuse the larger
            // cold-network prediction here or a repeated CDN seek can starve.
            val bufferedLeadMs = if (audio.isPlaying) seekLatencyMs.coerceIn(0L, 400L) else 0L
            val position = targetPosition()
            val predicted = if (position > Long.MAX_VALUE - bufferedLeadMs) Long.MAX_VALUE
                else position + bufferedLeadMs
            val target = capsuleClampDecoderSeek(predicted, video.duration)
            if (abs(video.currentPosition - targetPosition()) > 400L) {
                // After a slow CDN startup another seek with only 350ms
                // banked ahead consumed the last decoded frames and left the
                // player BUFFERING until its watchdog fired (16:15:55 log).
                // Require a modest 2s runway before a SECOND corrective
                // seek. MUSIC stays audible until VIDEO is stable.
                val bufferedTarget = capsuleClampDecoderSeek(target + 2_000L, video.duration)
                if (video.bufferedPosition < bufferedTarget) {
                    ensureWatchdog()
                    return
                }
                catchupPending = false
                Timber.tag("CapsuleVideo").i("VIDEO startup buffered correction session=%s deltaMs=%s", current, target - video.currentPosition)
                seekForStartup(target)
                ensureWatchdog()
                return
            }
            catchupPending = false
        }
        if (!audio.playWhenReady && rendering && firstFrame && ready && aligned) {
            // A fully prepared paused clip is already in VIDEO. It must resume
            // with its own soundtrack rather than replay the MUSIC handoff.
            seamJob?.cancel(); seamJob = null
            committed = true
            audible = true
            soundGain = 1f
            if (!ownsSound) {
                ownsSound = true
                acquireShadowEndGuard()
                onSoundOwned(true)
                alignSilentAudioAfterClipRestart()
            }
            video.volume = volume
            reportPresentation(current)
            ensureWatchdog()
            return
        }
        val canOwn = ready && video.isPlaying && audio.playWhenReady &&
            rendering && firstFrame && aligned
        if (canOwn && !ownsSound) {
            if (frameReported) {
                frameReported = false
                onFrameUnavailable(current)
            }
            ownsSound = true
            acquireShadowEndGuard()
            audible = false
            video.volume = 0f
            onSoundOwned(true)
            alignSilentAudioAfterClipRestart()
            val lease = generation
            seamJob?.cancel()
            seamJob = scope.launch {
                // Keep the decoder hidden while both outputs are quiet. A
                // decoded frame alone must never reveal VIDEO over MUSIC.
                delay(CAPSULE_VIDEO_SOUND_GAP_MS)
                if (id == current && generation == lease && ownsSound && ready && video.isPlaying && audio.playWhenReady) {
                    audible = true
                    for (step in 1..CAPSULE_SOUND_RAMP_STEPS) {
                        if (id != current || generation != lease || !ownsSound || !ready ||
                            !video.isPlaying || !audio.playWhenReady) return@launch
                        soundGain = step.toFloat() / CAPSULE_SOUND_RAMP_STEPS
                        video.volume = volume * soundGain
                        delay(CAPSULE_SOUND_RAMP_STEP_MS)
                    }
                    committed = true
                    reportPresentation(current)
                    evaluate()
                    Timber.tag("CapsuleVideo").i("sound-owner VIDEO session=%s", current)
                } else {
                    returnSound()
                }
            }
        } else if (!canOwn && ownsSound) {
            returnSound()
        }
        ensureWatchdog()
    }

    private fun reportPresentation(current: String) {
        if (rendering && firstFrame && ready && !frameReported) {
            frameReported = true
            Timber.tag("CapsuleVideo").i("VIDEO startup handoff session=%s musicMs=%s videoMs=%s", current, audio.currentPosition, video.currentPosition)
            onReady(current)
        }
    }

    private fun returnSound() {
        seamJob?.cancel(); seamJob = null
        video.volume = 0f
        audible = false
        soundGain = 0f
        if (ownsSound) {
            if (!committed && audio.playWhenReady && frameReported) {
                frameReported = false
                id?.let(onFrameUnavailable)
            }
            ownsSound = false
            releaseShadowEndGuard()
            onSoundOwned(false)
        }
    }

    fun start(mediaId: String, item: MediaItem, outputVolume: Float, startupBudgetMs: Long = CAPSULE_VIDEO_STARTUP_IDLE_MS) {
        val reuse = video.currentMediaItem?.mediaId == mediaId &&
            canReusePreparedVideo(preparedItem, item, video.playbackState)
        stop(keepPrepared = reuse)
        reusedThisSession = reuse
        val requestedStream = item.localConfiguration?.tag as? YouTubeVideoResolver.ResolvedVideo
        likelyCachedStartup = !reuse && requestedStream != null &&
            lastBufferedDashWindow?.covers(requestedStream, audio.currentPosition, clockMs()) == true
        firstFrame = reuse && rendering && preparedFrameAvailable
        this.startupBudgetMs = startupBudgetMs
        id = mediaId
        surfaceEverAttachedForSession = surfaceAttached
        surfaceRecoveryRequested = false
        startedAtMs = clockMs()
        startupReadyMs = 0L
        readyReported = false
        val lease = generation
        volume = outputVolume.coerceIn(0f, 1f)
        audio.addListener(audioListener)
        starting = true
        try {
            video.volume = 0f
            if (reuse) {
                if (abs(video.currentPosition - targetPosition()) > 400L) {
                    // This seek already aligns the reopened clip. READY must
                    // not schedule the same alignment a second time.
                    aligned = true
                    catchupPending = true
                    seekForStartup(startupSeekTarget())
                }
            } else {
                preparedItem = item
                // Indexed DASH and native SABR carry duration already: begin near the
                // advancing MUSIC clock, not at byte/frame zero. Media3 gets the
                // initial position before prepare, skipping a redundant network seek.
                // Unindexed/short/near-EOF clips keep the proven old path.
                val learnedLatency = (item.localConfiguration?.tag as?
                    YouTubeVideoResolver.ResolvedVideo)?.delivery?.let(readinessEstimator::prediction)
                val initialPosition = capsuleVideoInitialPosition(
                    item, audio.currentPosition, audio.isPlaying, learnedLatency,
                    canonicalDurationMs = capsuleKnownDuration(audio.duration),
                    likelyCachedWindow = likelyCachedStartup,
                )
                if (initialPosition != null) {
                    video.setMediaItem(item, initialPosition)
                    Timber.tag("CapsuleVideo").i(
                        "VIDEO start-near-audio session=%s positionMs=%s musicMs=%s cachedHint=%s",
                        mediaId, initialPosition, audio.currentPosition, likelyCachedStartup,
                    )
                } else {
                    video.setMediaItem(item)
                }
            }
            video.playbackParameters = audio.playbackParameters
            updateRendering()
            if (!reuse) video.prepare()
        } catch (failure: Exception) {
            starting = false
            fail(failure)
            return
        }
        starting = false
        Timber.tag("CapsuleVideo").i("prepare session=%s generation=%s reuse=%s; MUSIC audible", mediaId, lease, reuse)
        ensureWatchdog()
        evaluate()
    }

    private fun needsWatchdog(): Boolean = id != null &&
        ((audio.playWhenReady &&
            ((foreground && !surfaceAttached && !surfaceEverAttachedForSession && !committed) ||
                (rendering && !frameReported) ||
                ((rendering || committed) && video.playbackState == Player.STATE_BUFFERING) ||
                (committed && video.playbackState == Player.STATE_READY && video.isPlaying))) ||
            (onSurfaceRecovery != null && !committed && foreground &&
                ((rendering && ready && !firstFrame) || (surfaceRecoveryRequested && !surfaceAttached))))

    private fun ensureWatchdog() {
        if (!needsWatchdog()) {
            watchdog?.cancel(); watchdog = null
            return
        }
        if (watchdog?.isActive == true) return
        val currentId = id ?: return
        val lease = generation
        val launched = scope.launch(start = CoroutineStart.LAZY) {
            var startupMs = 0L
            var startupIdleMs = 0L
            var readyWithoutFrameMs = 0L
            var stallMs = 0L
            var rebufferMs = 0L
            var frozenClockMs = 0L
            var healthyClockMs = 0L
            var reportedHealthy = false
            var previousBufferedMs = video.bufferedPosition
            var previousPositionMs = video.currentPosition
            var previousFrameRevision = renderedFrameRevision
            var previousStartupLoadRevision = startupLoadRevision
            while (id == currentId && generation == lease) {
                val healthySample = committed && video.playbackState == Player.STATE_READY && video.isPlaying
                val tickMs = if (healthySample) 2_000L else 500L
                delay(tickMs)
                if (id != currentId || generation != lease || !needsWatchdog()) break
                val clockActive = committed && video.playbackState == Player.STATE_READY && video.isPlaying
                // Healthy playback needs only a cheap clock sample, not a repeated UI/priority update.
                if (!clockActive) evaluate()
                if (id != currentId || generation != lease) break
                val position = video.currentPosition
                val positionDelta = position - previousPositionMs
                val buffered = video.bufferedPosition
                val progressed = buffered > previousBufferedMs ||
                    position != previousPositionMs || renderedFrameRevision != previousFrameRevision ||
                    (!committed && startupLoadRevision != previousStartupLoadRevision)
                if (healthySample && clockActive) {
                    frozenClockMs = if (positionDelta == 0L) frozenClockMs + tickMs else 0L
                    healthyClockMs = if (positionDelta in 1L..(tickMs * 4L)) healthyClockMs + tickMs else 0L
                    if (!reportedHealthy && healthyClockMs >= 30_000L) {
                        reportedHealthy = true
                        onSustainedPlayback(currentId)
                    }
                } else {
                    frozenClockMs = 0L
                    healthyClockMs = 0L
                }
                previousBufferedMs = buffered
                previousPositionMs = position
                previousFrameRevision = renderedFrameRevision
                previousStartupLoadRevision = startupLoadRevision
                // No first-frame timeout with a detached/minimized player.
                // On the first cold launch the TextureView may never attach.
                // Do not interpret an absent local Surface as a slow YouTube
                // server, and never leave the toggle spinning indefinitely.
                if ((rendering || (foreground && !surfaceEverAttachedForSession)) &&
                    audio.playWhenReady && !frameReported
                ) {
                    startupMs += 500L
                    startupIdleMs = if (progressed) 0L else startupIdleMs + 500L
                }
                if (ready && frameReported) { startupMs = 0L; startupIdleMs = 0L }
                // Network bytes and READY do not prove a frame has reached the
                // current TextureView. Recreate that local output ONCE, without
                // restarting extraction, replacing the item or silencing MUSIC.
                val outputStalled = !committed && foreground && onSurfaceRecovery != null &&
                    ((rendering && ready && !firstFrame) || (surfaceRecoveryRequested && !surfaceAttached))
                readyWithoutFrameMs = if (outputStalled) readyWithoutFrameMs + tickMs else 0L
                if (outputStalled && readyWithoutFrameMs >= 2_000L && !surfaceRecoveryRequested) {
                    surfaceRecoveryRequested = true
                    readyWithoutFrameMs = 0L
                    Timber.tag("CapsuleVideo").w("VIDEO READY without rendered frame; rebind output id=%s", currentId)
                    onSurfaceRecovery?.invoke(currentId)
                } else if (outputStalled && readyWithoutFrameMs >= 6_000L) {
                    // This is a local presentation failure, not a CDN refusal.
                    // Do not start two pointless extraction/recovery cycles.
                    fail(IllegalStateException("VIDEO output produced no frame after rebind"))
                    break
                }
                val buffering = (rendering || committed) && audio.playWhenReady &&
                    video.playbackState == Player.STATE_BUFFERING
                // Startup already has its own delivery-specific idle budget.
                // The old 12s rebuffer timer also fired during preparation,
                // before a slow HTTP open could return and Media3 retry it.
                stallMs = if (committed && buffering && !progressed) stallMs + 500L else 0L
                // Tiny increments of buffered position can keep the idle timer
                // alive forever without ever reaching READY. Bound the whole
                // continuous rebuffer episode separately from the idle timer.
                rebufferMs = if (committed && buffering) rebufferMs + 500L else 0L
                if (foreground && !surfaceAttached && !surfaceEverAttachedForSession &&
                    startupMs >= 8_000L
                ) {
                    fail(IllegalStateException("VIDEO output surface unavailable on first opening"))
                    break
                }
                // A first frame/alignment seek is real progress. Do not throw away a
                // healthy long clip at eight seconds while it is still synchronizing.
                // Keep both the no-progress deadline and a hard overall startup bound.
                if (startupIdleMs >= startupBudgetMs || startupMs >= CAPSULE_VIDEO_STARTUP_HARD_MS ||
                    stallMs >= CAPSULE_VIDEO_REBUFFER_IDLE_MS || rebufferMs >= CAPSULE_VIDEO_REBUFFER_HARD_MS || frozenClockMs >= 12_000L
                ) {
                    Timber.tag("CapsuleVideo").w(
                        "VIDEO readiness timeout surface=%s frame=%s selectedAudio=%s videoState=%s playing=%s musicMs=%s videoMs=%s rebufferMs=%s frozenClockMs=%s",
                        surfaceAttached, firstFrame, hasAudio, video.playbackState,
                        video.isPlaying, audio.currentPosition, video.currentPosition, rebufferMs, frozenClockMs,
                    )
                    fail(java.net.SocketTimeoutException("VIDEO readiness/stall timeout (surface=$surfaceAttached frame=$firstFrame audio=$hasAudio)"))
                    break
                }
            }
            if (generation == lease) watchdog = null
        }
        watchdog = launched
        launched.start()
    }

    private fun updateRendering() {
        // A surface transition is not a track transition. Disabling/re-enabling
        // VIDEO here reselected the muxed/HLS period and flushed its soundtrack.
        // Media3 handles absent output with its codec placeholder surface.
        // Keep the selected stream, timeline and sound owner unchanged.
        video.playWhenReady = audio.playWhenReady && (rendering || committed)
    }
    private fun changeRendering(change: () -> Unit) {
        val wasRendering = rendering
        change()
        if (wasRendering != rendering) {
            preparedFrameAvailable = false
            firstFrame = false
            if (!committed) {
                frameReported = false
                if (ownsSound) returnSound()
                id?.let(onFrameUnavailable)
            }
            if (rendering && !committed) {
                aligned = false
                if (id != null && video.playbackState == Player.STATE_READY && abs(video.currentPosition - targetPosition()) > 400L) {
                    aligned = true
                    catchupPending = true
                    seekForStartup(startupSeekTarget())
                }
            }
        }
        updateRendering()
        evaluate()
    }
    fun setForeground(value: Boolean) { if (foreground != value) changeRendering { foreground = value } }

    /**
     * Screen-off is not a VIDEO mode switch: retain the prepared item/decoder
     * but stop decoding and the separate VIDEO soundtrack while it is invisible.
     * The canonical MUSIC player has kept its clock and cached stream running
     * all along. On the next real surface attachment changeRendering() aligns
     * this same prepared VIDEO to that clock before restoring VIDEO sound.
     *
     * Do NOT call this on ordinary mini/full-player surface detaches; those
     * keep VIDEO sound ownership and must remain seamless.
     */
    fun parkForScreenOff() {
        val current = id ?: return
        if (foreground || !committed || audio.currentMediaItem?.mediaId != current) return
        // Beyond MUSIC EOF there is no corresponding audio to hand back to.
        if (capsuleVideoSeekCompletes(video.currentPosition, audio.duration)) return
        video.playWhenReady = false
        returnSound()
        committed = false
        aligned = false
        catchupPending = false
        firstFrame = false
        frameReported = false
        preparedFrameAvailable = false
        seekStartedAtMs = null
        onFrameUnavailable(current)
        ensureWatchdog()
    }

    fun setSurfaceAttached(value: Boolean) {
        if (value && id != null) surfaceEverAttachedForSession = true
        if (surfaceAttached != value) changeRendering { surfaceAttached = value }
    }
    fun setVolume(value: Float) { volume = value.coerceIn(0f, 1f); video.volume = if (ownsSound && audible) volume * soundGain else 0f }

    private fun fail(cause: Throwable) {
        val failed = id ?: return
        Timber.tag("CapsuleVideo").w("session-failure id=%s type=%s; MUSIC restored", failed, cause.javaClass.simpleName)
        stop(synchronizeMusic = false)
        onFailure(failed, cause)
    }
    fun stop(keepPrepared: Boolean = false, synchronizeMusic: Boolean = true) {
        com.nikhil.yt.playback.audio.DownloadPlaybackCoexistence.priority.clear("video")
        generation++
        watchdog?.cancel(); watchdog = null
        val wasActive = id != null
        val returnPosition = video.currentPosition
        val stream = preparedItem?.localConfiguration?.tag as? YouTubeVideoResolver.ResolvedVideo
        if (wasActive && committed && video.playbackState == Player.STATE_READY &&
            stream?.delivery == CapsuleVideoDelivery.DASH &&
            returnPosition >= 0L && video.bufferedPosition - returnPosition >= 2_000L) {
            lastBufferedDashWindow = BufferedDashWindow(
                stream.videoId, stream.videoFormat.itag, stream.audioFormat?.itag,
                returnPosition, video.bufferedPosition, clockMs(),
            )
        }
        // A failed/stalled clip has no authority to rewind healthy MUSIC.
        val syncMusic = synchronizeMusic && committed && ownsSound && audio.currentMediaItem?.mediaId == id
        id = null
        deferredVideoSeekMs = null
        if (wasActive) audio.removeListener(audioListener)
        if (syncMusic) {
            val safePosition = capsuleClampDecoderSeek(returnPosition, audio.duration)
            if (abs(audio.currentPosition - safePosition) > 100L) audio.seekTo(safePosition)
        }
        returnSound()
        firstFrame = false; frameReported = false; aligned = false; catchupPending = false; seekStartedAtMs = null; committed = false; reportedBuffering = false
        surfaceRecoveryRequested = false
        video.playWhenReady = false
        if (!keepPrepared) {
            preparedFrameAvailable = false
            preparedItem = null
            video.stop()
            video.clearMediaItems()
        }
    }
    fun release() { stop(); video.removeListener(videoListener) }
}

internal fun canReusePreparedVideo(current: MediaItem?, requested: MediaItem, playbackState: Int): Boolean =
    current != null && current.mediaId == requested.mediaId &&
        current.localConfiguration == requested.localConfiguration && playbackState == Player.STATE_READY
