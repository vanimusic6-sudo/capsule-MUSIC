package com.nikhil.yt.playback

import com.metrolist.innertubex.extraction.StreamResolveException
import com.nikhil.yt.innertube.YouTubeFailureClassifier
import com.nikhil.yt.innertube.YouTubeFailureKind
import com.nikhil.yt.utils.failureChain
import com.nikhil.yt.playback.audio.audioWireEntitlementOrNull
import com.nikhil.yt.playback.audio.wireAudioEntitlement
import com.nikhil.yt.playback.audio.AudioAccessStopReason
import com.nikhil.yt.playback.audio.AudioCooldownOrigin
import com.nikhil.yt.playback.audio.audioAccessStopOrNull
import com.nikhil.yt.utils.httpFailureStatus
import com.nikhil.yt.utils.networkFailureKind

internal enum class PlaybackFailureKind {
    AUTH_REQUIRED, AGE_RESTRICTED, ACCESS_RESTRICTED, NETWORK, BOT_CHECK, UNAVAILABLE, GENERIC,
}

/** Classify the original extraction/transport causes even inside Media3's generic 2000. */
internal object PlaybackFailureClassifier {
    fun classify(error: Throwable, authenticated: Boolean): PlaybackFailureKind {
        val causes = error.failureChain()
        causes.filterIsInstance<com.nikhil.yt.playback.audio.AudioEntitlementException>()
            .firstOrNull()?.let { return it.kind }
        error.audioWireEntitlementOrNull()?.let { verdict ->
            wireAudioEntitlement(verdict.kind, authenticated)?.let { return it }
        }
        val text = causes.mapNotNull { it.message }.joinToString(" ")
        val textKind = YouTubeFailureClassifier.classify(text = text)
        if (textKind == YouTubeFailureKind.BOT_CHECK) return PlaybackFailureKind.BOT_CHECK

        // In particular, a CDN 403/410 is not evidence of an age or login restriction.
        if (error.httpFailureStatus() != null) return PlaybackFailureKind.GENERIC
        if (error.networkFailureKind() != null) return PlaybackFailureKind.NETWORK

        val extractionFailures = causes.filterIsInstance<StreamResolveException>()
        val playabilityKinds = extractionFailures.flatMap { failure ->
            failure.diagnostics?.attempts.orEmpty().mapNotNull { attempt ->
                // Only actual /player outcomes count, never profile selection or token failures.
                attempt.outcome.takeIf { it.startsWith("playability:") }?.let { outcome ->
                    val status = outcome.removePrefix("playability:")
                    if (status == "AGE_CHECK_REQUIRED") YouTubeFailureKind.AGE_RESTRICTED
                    else YouTubeFailureClassifier.classify(playabilityStatus = status)
                }
            }
        }
        val ageRestricted = extractionFailures.any {
            it.reason == StreamResolveException.Reason.AGE_RESTRICTED
        } || YouTubeFailureKind.AGE_RESTRICTED in playabilityKinds ||
            textKind == YouTubeFailureKind.AGE_RESTRICTED
        val loginRequired = YouTubeFailureKind.LOGIN_REQUIRED in playabilityKinds ||
            textKind == YouTubeFailureKind.LOGIN_REQUIRED

        return when {
            (ageRestricted || loginRequired) && !authenticated -> PlaybackFailureKind.AUTH_REQUIRED
            ageRestricted -> PlaybackFailureKind.AGE_RESTRICTED
            loginRequired -> PlaybackFailureKind.ACCESS_RESTRICTED
            extractionFailures.any { it.reason == StreamResolveException.Reason.UNAVAILABLE } -> PlaybackFailureKind.UNAVAILABLE
            else -> PlaybackFailureKind.GENERIC
        }
    }
}


/** Bounded, shareable diagnostics: never inspect exception messages or URI data. */
internal fun playbackFailureFingerprint(error: Throwable): String =
    error.failureChain().take(12).joinToString(" <- ") { cause ->
        val frame = cause.stackTrace.firstOrNull {
            it.className.startsWith("com.nikhil.yt.playback.") ||
                it.className.startsWith("com.metrolist.innertubex.")
        }
        val name = cause.javaClass.name
        if (frame == null) name else "$name@${frame.className}.${frame.methodName}:${frame.lineNumber}"
    }


internal enum class AudioFailureStage { PREPARATION, UNAVAILABLE, TRANSFER_OR_OTHER }

/** A stage label is not an access verdict or a retry permission. */
internal fun audioFailureStage(error: Throwable, kind: PlaybackFailureKind): AudioFailureStage = when {
    kind == PlaybackFailureKind.UNAVAILABLE -> AudioFailureStage.UNAVAILABLE
    error.failureChain().any { it is com.nikhil.yt.playback.audio.AudioResolveLoadException } ->
        AudioFailureStage.PREPARATION
    else -> AudioFailureStage.TRANSFER_OR_OTHER
}

/** Only a typed temporary transport failure during resolve earns one new attempt.
 * A successful player response with no usable formats is not evidence of a temporary error. */
internal fun mayRetryAudioPreparation(error: Throwable, kind: PlaybackFailureKind): Boolean =
    audioFailureStage(error, kind) == AudioFailureStage.PREPARATION &&
        kind == PlaybackFailureKind.NETWORK && error.httpFailureStatus() == null


/** Presentation only: never grants retry permission or changes access gates. */
internal enum class PlaybackAccessNotice {
    ROUTE_COOLDOWN, SERVER_CHALLENGE, RATE_LIMIT, ACCESS_PAUSED, HTTP_REFUSED,
}

internal fun playbackAccessNotice(error: Throwable, kind: PlaybackFailureKind): PlaybackAccessNotice? {
    val stop = error.audioAccessStopOrNull()
    if (stop?.reason == AudioAccessStopReason.SERVER_COOLDOWN) {
        return when (stop.cooldownOrigin) {
            AudioCooldownOrigin.ROUTE_REFUSALS -> PlaybackAccessNotice.ROUTE_COOLDOWN
            AudioCooldownOrigin.SERVER_CHALLENGE -> PlaybackAccessNotice.SERVER_CHALLENGE
            AudioCooldownOrigin.SERVER_RATE_LIMIT -> PlaybackAccessNotice.RATE_LIMIT
            null -> PlaybackAccessNotice.ACCESS_PAUSED
        }
    }
    // Preserve confirmed entitlement and availability messages.
    if (kind != PlaybackFailureKind.GENERIC) return null
    if (stop != null) return PlaybackAccessNotice.ACCESS_PAUSED
    return when (error.httpFailureStatus()) {
        429 -> PlaybackAccessNotice.RATE_LIMIT
        401, 403 -> PlaybackAccessNotice.HTTP_REFUSED
        else -> null
    }
}

/** Copyable diagnostic with no exception messages, headers, response bodies or URIs. */
internal fun playbackErrorDetails(
    error: Throwable,
    code: Int,
    kind: PlaybackFailureKind,
): String = buildString {
    appendLine("Code: $code")
    appendLine("Kind: ${kind.name}")
    error.httpFailureStatus()?.let { appendLine("HTTP: $it") }
    error.audioAccessStopOrNull()?.let { stop ->
        appendLine("Access: ${stop.reason.name}")
        stop.cooldownOrigin?.let { appendLine("Origin: ${it.name}") }
        appendLine("Remaining at failure (ms): ${stop.remainingMs.coerceAtLeast(0L)}")
    }
    append("Causes: ${playbackFailureFingerprint(error)}")
}
