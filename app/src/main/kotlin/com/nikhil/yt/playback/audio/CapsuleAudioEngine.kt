/*
 * Capsule MUSIC
 *
 * Stable AUDIO boundary. Playback extraction is isolated from Capsule's
 * browse/search InnerTube implementation and uses the maintained InnerTubeX
 * stack for modern player/cipher/client handling.
 *
 * GPL-3.0
 */
package com.nikhil.yt.playback.audio

import android.net.ConnectivityManager
import androidx.media3.common.PlaybackException
import com.metrolist.innertubex.sabr.SabrBootstrap
import com.nikhil.yt.constants.AudioQuality
import com.nikhil.yt.constants.AudioStreamPolicy
import com.nikhil.yt.innertube.CapsuleAnonymousSession
import com.nikhil.yt.innertube.models.YouTubeClient
import com.nikhil.yt.innertube.models.response.PlayerResponse
import java.util.Collections

object CapsuleAudioEngine {
    // Client hints live no longer than the bounded URL cache they describe.
    private val lastResolvedClientByVideoId = Collections.synchronizedMap(
        object : LinkedHashMap<String, String>(16, .75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean = size > 128
        },
    )

    data class PlaybackData(
        val audioConfig: PlayerResponse.PlayerConfig.AudioConfig?,
        val videoDetails: PlayerResponse.VideoDetails?,
        val playbackTracking: PlayerResponse.PlaybackTracking?,
        val format: PlayerResponse.StreamingData.Format,
        val streamUrl: String,
        val streamExpiresInSeconds: Int,
        /** Actual extraction client/profile family used for this song. */
        val streamClient: String? = null,
        /** Required GVS request headers returned by InnerTubeX. */
        val streamHeaders: Map<String, String> = emptyMap(),
        /** Monotonic creation time used only for first-open settling/diagnostics. */
        val resolvedAtElapsedMs: Long = 0L,
        /** Slice size InnerTubeX sizes for this client; 0 when it named none. */
        val rangeChunkSizeBytes: Long = 0L,
        /** Offline downloads stay on direct streams until SABR renewal is validated. */
        val sabrBootstrap: SabrBootstrap? = null,
    ) {
        override fun toString() = "PlaybackData(itag=${format.itag})"
    }

    fun prioritizePlayback(mediaId: String) = CapsuleInnerTubeXPlayer.prioritizePlayback(mediaId)

    fun effectiveResolvePriority(mediaId: String, fallback: AudioResolvePriority): AudioResolvePriority =
        CapsuleInnerTubeXPlayer.effectiveResolvePriority(mediaId, fallback)

    suspend fun prewarm() = CapsuleInnerTubeXPlayer.prewarm()

    /** Independent startup warming: also runs when playback uses VISIONOS. */
    suspend fun prewarmWebRemixForStartup(): Boolean =
        CapsuleInnerTubeXPlayer.prewarmWebRemixForStartup()

    fun isStartupWebReady(): Boolean = CapsuleInnerTubeXPlayer.isStartupWebReady()

    fun cancelStartupWarmup() = CapsuleInnerTubeXPlayer.cancelStartupWarmup()

    fun playbackBlockedExceptionOrNull(): PlaybackException? = CapsulePlaybackSafety.blockedExceptionOrNull()

    fun markRateLimitedFailure() = CapsulePlaybackSafety.markHttpStatusFailure(429)

    fun isRateLimitedException(error: Throwable): Boolean = CapsulePlaybackSafety.isRateLimitedException(error)

    suspend fun refreshAfterStreamRejection(): Boolean =
        CapsuleInnerTubeXPlayer.refreshAfterStreamRejection()

    /** Dedicated download policy/extractor; authenticated tracks use the user's own login session. */
    suspend fun resolveDownload(
        videoId: String,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
    ): Result<PlaybackData> = resolveStream(
        videoId = videoId, audioQuality = audioQuality, connectivityManager = connectivityManager,
        priority = AudioResolvePriority.DOWNLOAD,
    )

    fun downloadCooldownRemainingMs(): Long = CapsuleInnerTubeXPlayer.downloadCooldownRemainingMs()

    fun clearDownloadClientFailures(videoId: String) = CapsuleInnerTubeXPlayer.clearDownloadClientFailures(videoId)

    fun markDownloadStreamClientFailed(videoId: String, clientKey: String?, httpStatusCode: Int?) {
        CapsulePlaybackSafety.markHttpStatusFailure(httpStatusCode)
        if (httpStatusCode in setOf(401, 403, 410, 429)) return
        CapsuleInnerTubeXPlayer.markStreamClientFailed(videoId, clientKey, download = true)
    }

    /**
     * Resolve normal AUDIO through the single maintained InnerTubeX extraction stack.
     *
     * This is the canonical playback API. Only inputs that still affect modern
     * extraction are accepted here. Playback and downloads use separate client
     * plans while sharing the same maintained extraction boundary.
     */
    suspend fun resolvePlayback(
        videoId: String,
        playlistId: String? = null,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
        streamPolicy: AudioStreamPolicy = AudioStreamPolicy.VISIONOS,
        clientOrder: List<String> = emptyList(),
        priority: AudioResolvePriority = AudioResolvePriority.PLAYBACK,
        forceSabr: Boolean = false,
    ): Result<PlaybackData> = resolveStream(
        videoId, playlistId, audioQuality, connectivityManager, streamPolicy, clientOrder, priority,
        forceSabr,
    )

    private suspend fun resolveStream(
        videoId: String,
        playlistId: String? = null,
        audioQuality: AudioQuality,
        connectivityManager: ConnectivityManager,
        streamPolicy: AudioStreamPolicy = AudioStreamPolicy.VISIONOS,
        clientOrder: List<String> = emptyList(),
        priority: AudioResolvePriority = AudioResolvePriority.PLAYBACK,
        forceSabr: Boolean = false,
    ): Result<PlaybackData> {
        CapsulePlaybackSafety.blockedExceptionOrNull()?.let { return Result.failure(it) }
        AudioAccessGate.discipline.stopFor(videoId)?.let { return Result.failure(it) }

        return CapsuleInnerTubeXPlayer
            .resolveStream(
                videoId = videoId,
                playlistId = playlistId,
                audioQuality = audioQuality,
                connectivityManager = connectivityManager,
                streamPolicy = streamPolicy.normalizedForPlayback(),
                clientOrder = clientOrder,
                priority = priority,
                forceSabr = forceSabr && priority != AudioResolvePriority.DOWNLOAD,
            )
            .map { resolved ->
                resolved.streamClient.takeIf { priority != AudioResolvePriority.DOWNLOAD && it.isNotBlank() }
                    ?.let { client -> lastResolvedClientByVideoId.put(videoId, client.substringBefore('@').trim()) }

                PlaybackData(
                    audioConfig = resolved.audioConfig,
                    videoDetails = resolved.videoDetails,
                    playbackTracking = resolved.playbackTracking,
                    format = resolved.format,
                    streamUrl = resolved.streamUrl,
                    streamExpiresInSeconds = resolved.streamExpiresInSeconds,
                    streamClient = resolved.streamClient,
                    streamHeaders = resolved.streamHeaders,
                    resolvedAtElapsedMs = android.os.SystemClock.elapsedRealtime(),
                    rangeChunkSizeBytes = resolved.rangeChunkSizeBytes,
                    sabrBootstrap = resolved.sabrBootstrap,
                )
            }
            .onFailure(CapsulePlaybackSafety::observeFailure)
    }

    /** Metadata-only compatibility request. This never resolves a stream URL. */
    suspend fun playerResponseForMetadata(
        videoId: String,
        playlistId: String? = null,
    ): Result<PlayerResponse> {
        CapsulePlaybackSafety.blockedExceptionOrNull()?.let { return Result.failure(it) }
        AudioAccessGate.discipline.stopFor(videoId)?.let { return Result.failure(it) }
        return CapsuleAnonymousSession.player(
            videoId = videoId,
            client = YouTubeClient.VISIONOS,
            signatureTimestamp = null,
        ).onFailure(CapsulePlaybackSafety::observeFailure)
    }

    fun clearTrackClientFailures(videoId: String) {
        lastResolvedClientByVideoId.remove(videoId)
        CapsuleInnerTubeXPlayer.clearTrackClientFailures(videoId)
    }

    fun clearStreamClientFailures() {
        lastResolvedClientByVideoId.clear()
        CapsuleInnerTubeXPlayer.clearStreamClientFailures()
    }

    fun clearPlaybackSafetyState() {
        lastResolvedClientByVideoId.clear()
        CapsuleInnerTubeXPlayer.clearPlaybackState()
        CapsulePlaybackSafety.clear()
    }

    fun onNetworkChanged() {
        AudioAccessGate.discipline.onNetworkChanged()
        lastResolvedClientByVideoId.clear()
        CapsuleInnerTubeXPlayer.onNetworkChanged()
        // Network changes invalidate signed URLs, not the server's explicit rate-limit.
    }

    /**
     * A stream/source rejection is local to one song + extraction client.
     * HTTP 429 additionally opens the global cooldown instead of rotating more
     * identities. If Media3 cannot recover a client from the signed URL, use
     * the exact client remembered from the successful InnerTubeX extraction.
     */
    fun markStreamClientFailed(
        videoId: String,
        clientKey: String?,
        httpStatusCode: Int?,
    ) {
        CapsulePlaybackSafety.markHttpStatusFailure(httpStatusCode)
        if (httpStatusCode in setOf(401, 403, 410, 429)) return
        val resolvedClient =
            clientKey
                ?.substringBefore('@')
                ?.trim()
                ?.takeIf { it.isNotBlank() }
                ?: lastResolvedClientByVideoId.get(videoId)

        CapsuleInnerTubeXPlayer.markStreamClientFailed(
            videoId = videoId,
            clientName = resolvedClient,
        )
        lastResolvedClientByVideoId.remove(videoId)
    }

    fun markBotDetectionFailure(reason: String? = null) {
        CapsulePlaybackSafety.markBotDetectionFailure(reason)
    }

    fun isBotDetectionException(error: PlaybackException): Boolean =
        CapsulePlaybackSafety.isBotDetectionException(error)
}
