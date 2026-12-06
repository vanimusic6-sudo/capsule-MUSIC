// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.playback

import com.nikhil.yt.constants.AudioQuality
import com.nikhil.yt.constants.CapsuleVideoQuality

/** Short-lived advisory health. A bad route is not a bad song or account.
 * Apply only on a NEW resolve, never to an open stream or downloaded bytes.
 */
internal class WeakRoutePlaybackPolicy(
    private val nowMs: () -> Long,
    private val holdMs: Long = 120_000L,
) {
    init { require(holdMs in 1..600_000) }
    private var route: Long? = null
    private var degradedUntil = 0L

    @Synchronized fun onTransportFailure(networkId: Long?) {
        if (networkId == null) return
        route = networkId
        degradedUntil = nowMs() + holdMs
    }

    @Synchronized fun clear() {
        route = null
        degradedUntil = 0L
    }

    @Synchronized private fun degraded(networkId: Long?): Boolean =
        networkId != null && route == networkId && nowMs() < degradedUntil

    fun audioQuality(networkId: Long?, requested: AudioQuality): AudioQuality =
        if (degraded(networkId) && requested in setOf(AudioQuality.HIGHEST, AudioQuality.HIGH, AudioQuality.AUTO))
            AudioQuality.LOW else requested

    fun videoQuality(networkId: Long?, requested: CapsuleVideoQuality): CapsuleVideoQuality =
        if (degraded(networkId)) CapsuleVideoQuality.P360 else requested

    companion object {
        fun videoRetryDelayMs(attempt: Int): Long = when {
            attempt <= 1 -> 0L
            attempt == 2 -> 750L
            else -> 2_000L
        }
        fun downloadRetryDelayMs(attempt: Int): Long = when {
            attempt <= 1 -> 1_000L
            attempt == 2 -> 2_000L
            else -> 4_000L
        }
    }
}
