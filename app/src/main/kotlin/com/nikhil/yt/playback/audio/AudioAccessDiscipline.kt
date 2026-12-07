/* Capsule MUSIC — a single monotonic access-stop policy for AUDIO. GPL-3.0. */
package com.nikhil.yt.playback.audio

import java.io.IOException

internal enum class AudioAccessStopReason { TRACK_REFUSED, SERVER_COOLDOWN, ACCESS_DENIED }

internal enum class AudioCooldownOrigin { ROUTE_REFUSALS, SERVER_CHALLENGE, SERVER_RATE_LIMIT }

internal class AudioAccessStopException(
    val reason: AudioAccessStopReason,
    val remainingMs: Long = 0L,
    val cooldownOrigin: AudioCooldownOrigin? = null,
) : IOException("AUDIO access stopped (${cooldownOrigin ?: reason}, ${remainingMs / 1000L}s)")

internal fun Throwable.audioAccessStopOrNull(): AudioAccessStopException? =
    generateSequence(this as Throwable?) { it.cause }.take(12)
        .filterIsInstance<AudioAccessStopException>().firstOrNull()

/**
 * Raw HTTP refusals are not item verdicts: an intermediary or a geographic
 * restriction can produce the same code. Only confirmed content-specific
 * verdicts may use recordTrack. Repeated wire refusals still pause NEW online
 * work. A challenge stops the current attempt; the app's advisory quiet window
 * belongs to the observed route. Server Retry-After and rate-limit windows
 * cannot be erased by a retry or a network change.
 * No probes, identity changes, URL mutation or request-sending timers.
 */
internal class AudioAccessDiscipline(
    private val nowMs: () -> Long = { System.nanoTime() / 1_000_000L },
    private val trackQuietMs: Long = 300_000L,
    private val burstWindowMs: Long = 60_000L,
    private val globalQuietMs: Long = 120_000L,
    private val burstLimit: Int = 3,
    private val routeQuietMs: Long = 15_000L,
    private val sharedRateLimitRemainingMs: () -> Long = { 0L },
) {
    init { require(trackQuietMs > 0 && burstWindowMs > 0 && globalQuietMs > 0 && burstLimit > 0 && routeQuietMs > 0) }
    private val tracks = LinkedHashMap<String, Long>(16, .75f, true)
    private val refusals = ArrayDeque<Long>()
    // Heuristic route health is distinct from explicit server access limits.
    private var routeQuietUntil = 0L
    private var challengeUntil = 0L
    private var challengeRetryAfterUntil = 0L
    private var rateLimitUntil = 0L
    private var routeGeneration = 0L

    @Synchronized fun routeSnapshot(): Long = routeGeneration

    @Synchronized fun onNetworkChanged() {
        routeGeneration++
        routeQuietUntil = 0L
        challengeUntil = 0L
        refusals.clear()
        // Server-prescribed waiting periods and content verdicts survive handoff.
        // This is not an authorization to resume or change the user's identity.
    }

    @Synchronized fun recordTrack(id: String) {
        val now = nowMs()
        if ((tracks[id] ?: Long.MIN_VALUE) > now) return
        tracks[id] = now + trackQuietMs
        while (tracks.size > 256) tracks.remove(tracks.keys.first())
    }

    /** Exactly once per actual HTTP response, never per Media3 callback. */
    @Synchronized fun recordWireRefusal(requestGeneration: Long = routeGeneration) {
        if (requestGeneration != routeGeneration) return
        val now = nowMs()
        while (refusals.isNotEmpty() && now - refusals.first() >= burstWindowMs) refusals.removeFirst()
        if (now < maxOf(challengeUntil, challengeRetryAfterUntil, rateLimitUntil, routeQuietUntil)) return
        refusals.addLast(now)
        if (refusals.size >= burstLimit) {
            routeQuietUntil = now + routeQuietMs
            refusals.clear()
        }
    }

    @Synchronized fun recordChallenge(
        requestGeneration: Long = routeGeneration,
        retryAfter: String? = null,
        wallMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val now = nowMs()
        // A server-provided wait is independent of the local route estimate.
        val serverDelay = retryAfterMs(retryAfter, wallMs)
        if (serverDelay > 0L) {
            challengeRetryAfterUntil = maxOf(challengeRetryAfterUntil, deadline(now, serverDelay))
        }
        if (requestGeneration != routeGeneration) return false
        challengeUntil = maxOf(challengeUntil, deadline(now, globalQuietMs))
        refusals.clear()
        return true
    }

    private fun retryAfterMs(retryAfter: String?, wallMs: Long): Long =
        retryAfter?.trim()?.let { header ->
            header.toLongOrNull()?.coerceIn(0L, Long.MAX_VALUE / 1000L)?.times(1000L)
                ?: runCatching {
                    java.time.ZonedDateTime.parse(header, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME)
                        .toInstant().toEpochMilli().let { (it - wallMs).coerceAtLeast(0L) }
                }.getOrNull()
        } ?: 0L

    private fun deadline(now: Long, duration: Long): Long =
        if (now > Long.MAX_VALUE - duration) Long.MAX_VALUE else now + duration

    /** RFC Retry-After supports delta seconds and HTTP dates; never shorten it. */
    @Synchronized fun recordRateLimit(retryAfter: String?, wallMs: Long = System.currentTimeMillis()) {
        val duration = maxOf(600_000L, retryAfterMs(retryAfter, wallMs))
        rateLimitUntil = maxOf(rateLimitUntil, deadline(nowMs(), duration))
        refusals.clear()
    }

    @Synchronized fun globalRemainingMs(): Long =
        maxOf(
            (maxOf(challengeUntil, challengeRetryAfterUntil, rateLimitUntil, routeQuietUntil) - nowMs()).coerceAtLeast(0L),
            sharedRateLimitRemainingMs(),
        )

    @Synchronized fun stopFor(id: String? = null): AudioAccessStopException? {
        val now = nowMs()
        val until = maxOf(challengeUntil, challengeRetryAfterUntil, rateLimitUntil, routeQuietUntil)
        val sharedRemaining = sharedRateLimitRemainingMs()
        if (sharedRemaining > 0L && sharedRemaining >= (until - now).coerceAtLeast(0L)) {
            return AudioAccessStopException(AudioAccessStopReason.SERVER_COOLDOWN, sharedRemaining,
                AudioCooldownOrigin.SERVER_RATE_LIMIT)
        }
        if (until > now) {
            val origin = when (until) {
                rateLimitUntil -> AudioCooldownOrigin.SERVER_RATE_LIMIT
                challengeUntil, challengeRetryAfterUntil -> AudioCooldownOrigin.SERVER_CHALLENGE
                else -> AudioCooldownOrigin.ROUTE_REFUSALS
            }
            return AudioAccessStopException(AudioAccessStopReason.SERVER_COOLDOWN, until - now, origin)
        }
        if (id == null) return null
        val trackUntil = tracks[id] ?: return null
        if (trackUntil <= now) { tracks.remove(id); return null }
        return AudioAccessStopException(AudioAccessStopReason.TRACK_REFUSED, trackUntil - now)
    }
}

internal object AudioAccessGate {
    val discipline = AudioAccessDiscipline(
        sharedRateLimitRemainingMs = com.nikhil.yt.innertube.CapsuleVideoRequestGuard::serverRateLimitRemainingMs,
    )
    fun check(id: String? = null) { discipline.stopFor(id)?.let { throw it } }
}

internal fun audioAccessStopFrom(error: Throwable): AudioAccessStopException? = error.audioAccessStopOrNull()
