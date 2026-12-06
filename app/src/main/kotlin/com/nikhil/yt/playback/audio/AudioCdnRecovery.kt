@file:Suppress("UnsafeOptInUsageError")

package com.nikhil.yt.playback.audio

import androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException
import java.io.EOFException
import java.io.IOException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

internal enum class AudioCdnRefreshReason {
    HOST_COOLDOWN,
    OPEN_FAILURE,
    READ_FAILURE,
}

/** A local recovery decision, not a fabricated HTTP response or a rejected extraction client. */
internal class AudioCdnRefreshRequiredException(
    val mediaId: String,
    val refreshReason: AudioCdnRefreshReason,
    cause: IOException? = null,
    val openElapsedMs: Long = 0L,
) : IOException("Audio CDN requires a fresh URL ($refreshReason)", cause)

/**
 * Preserve the host of the *actual failed redirect hop*. The issuing CDN group
 * may have returned HTTP 302 successfully; a timeout on its target must not
 * falsely mark the issuing group as unreachable.
 */
internal class AudioCdnFailedHopException(
    val failedHost: String,
    cause: IOException,
) : IOException("Audio CDN redirected hop failed", cause)

internal fun Throwable.failedCdnHopHostOrNull(): String? =
    generateSequence(this as Throwable?) { it.cause }
        .take(12)
        .filterIsInstance<AudioCdnFailedHopException>()
        .firstOrNull()
        ?.failedHost

internal fun Throwable.audioCdnRefreshRequiredOrNull(): AudioCdnRefreshRequiredException? =
    generateSequence(this as Throwable?) { it.cause }
        .take(12)
        .filterIsInstance<AudioCdnRefreshRequiredException>()
        .firstOrNull()

internal fun Throwable.requiresFreshAudioUrlFor(mediaId: String?): Boolean =
    mediaId != null && audioCdnRefreshRequiredOrNull()?.mediaId == mediaId

/**
 * A timed-out CDN open yielded no HTTP response or audio bytes. Reopening the
 * identical signed URL immediately can repeat a full TLS/read timeout on the
 * same route; for this narrow case, prefer the next configured playback client.
 *
 * Do not apply this to a slow mid-stream read, a transient peer closure, a
 * cancellation, an ordinary refused URL, or an unrelated track.
 */
internal fun Throwable.isUnresponsiveCdnOpenFor(mediaId: String?): Boolean {
    if (mediaId == null) return false
    val refresh = audioCdnRefreshRequiredOrNull() ?: return false
    if (refresh.mediaId != mediaId || refresh.refreshReason != AudioCdnRefreshReason.OPEN_FAILURE) {
        return false
    }
    return refresh.openElapsedMs >= CDN_HOST_LONG_OPEN_MS ||
        generateSequence(refresh.cause as Throwable?) { it.cause }
            .take(12)
            .any { it is SocketTimeoutException }
}

/**
 * A peer can reset a long-lived HTTP/1.1 socket at a chunk boundary.
 * That is not an HTTP refusal and does not prove this CDN group is blocked.
 * Preserve the current signed URL and let the existing Media3/OkHttp bounded
 * transport retry reopen a socket before asking YouTube for another /player URL.
 *
 * Match only actual reset signatures; timeouts, DNS, TLS verification and
 * HTTP 403/410/429 retain their existing recovery paths.
 */
internal fun Throwable.isTransientAudioCdnSocketReset(): Boolean =
    generateSequence(this as Throwable?) { it.cause }
        .take(12)
        .any { cause ->
            (cause is SocketException &&
                (cause.message?.contains("connection reset", ignoreCase = true) == true ||
                    cause.message?.contains("ECONNRESET", ignoreCase = true) == true)) ||
                (cause is IOException && cause.javaClass.simpleName == "ConnectionResetException")
        }

/** Keep HTTP refusal retries in the chunk layer; never turn cancellation into a fresh resolve. */
internal fun IOException.isAudioCdnTransportFailure(): Boolean {
    if (isExpectedAudioCdnInterruption()) return false
    val causes = generateSequence(this as Throwable?) { it.cause }.take(12).toList()
    if (causes.any { it is InvalidResponseCodeException }) return false
    return isTransientAudioCdnSocketReset() || causes.any {
        it is SocketTimeoutException || it is SocketException ||
            it is UnknownHostException || it is EOFException
    }
}


/** Renew only an already-issued direct audio URL for this exact selection.
 * Never interpret an extraction refusal, challenge, or Retry-After as stale media.
 */
internal fun Throwable.isRecoverableSignedAudio403(mediaId: String): Boolean {
    val causes = generateSequence(this as Throwable?) { it.cause }.take(12).toList()
    if (causes.any { it is AudioAccessStopException || it is AudioEntitlementException ||
            it is AudioWireEntitlementException }) return false
    val response = causes.filterIsInstance<InvalidResponseCodeException>().firstOrNull() ?: return false
    if (response.responseCode != 403 || response.headerFields.keys.any { it.equals("Retry-After", ignoreCase = true) }) return false
    val spec = response.dataSpec
    val host = spec.uri.host?.lowercase(java.util.Locale.ROOT) ?: return false
    if (spec.uri.scheme != "https" || (host != "googlevideo.com" && !host.endsWith(".googlevideo.com"))) return false
    if (spec.key?.startsWith("capsule:audio:$mediaId:") != true) return false
    val body = response.responseBody
    // Do not retry a challenge or explicit content/access verdict in an error body.
    // Large/unexpected error bodies are not safe to classify as stale URLs.
    if (body.size > 64 * 1024) return false
    val kind = com.nikhil.yt.innertube.YouTubeFailureClassifier.classify(text = body.toString(Charsets.UTF_8))
    return kind in setOf(
        com.nikhil.yt.innertube.YouTubeFailureKind.NONE,
        com.nikhil.yt.innertube.YouTubeFailureKind.FORBIDDEN,
    )
}
