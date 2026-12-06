/* Capsule MUSIC — bounded VIDEO transport recovery. GPL-3.0. */
package com.nikhil.yt.playback.video

import com.nikhil.yt.constants.CapsuleVideoQuality

internal const val VIDEO_RECOVERY_MAX_ATTEMPTS = 3
internal const val VIDEO_RECOVERY_OFFLINE_WAIT_MS = 45_000L

/** The ceiling is per recovery episode, not a change to the user's preference.
 * Never request a higher representation than the failed stream or selected cap. */
internal fun capsuleVideoRecoveryQuality(
    requested: CapsuleVideoQuality, previousHeight: Int, attempt: Int,
): CapsuleVideoQuality {
    val cap = minOf(requested.maxHeight ?: 720, previousHeight.takeIf { it > 0 } ?: 720)
    return when {
        cap <= 360 || attempt >= 3 -> CapsuleVideoQuality.P360
        cap <= 480 -> CapsuleVideoQuality.P360
        else -> CapsuleVideoQuality.P480
    }
}


/** Only an explicitly classified network failure earns a second startup attempt.
 * Never retry denied access, bot checks, rate limits, TLS or unknown backend errors. */
internal fun canRetryInitialVideoResolve(failure: Throwable): Boolean {
    if (isVideoAccessStop(failure)) return false
    val chain = generateSequence(failure) { it.cause }.take(12).toList()
    if (chain.any { it is javax.net.ssl.SSLException || it is java.net.ProtocolException }) return false
    return chain.any {
        (it is YouTubeVideoResolver.VideoBackendException && it.failure == CapsuleVideoFailure.NETWORK) ||
            it is java.net.SocketTimeoutException || it is java.net.UnknownHostException ||
            it is java.net.ConnectException
    }
}
