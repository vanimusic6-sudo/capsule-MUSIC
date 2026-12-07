/* Capsule MUSIC — original stereo PCM vocal reduction. GPL-3.0. */
package com.nikhil.yt.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max

/**
 * Frequency-shaped mid/side subtraction, not stem separation.
 * Center bass remains substantially intact, stereo side signal is unchanged.
 * No FFT, model, lookahead, allocations per frame, or added clock delay.
 */
internal class CapsuleKaraokeStage(sampleRate: Int, private val channels: Int) {
    private val bassStep = 1.0 - exp(-2.0 * PI * 120.0 / sampleRate)
    private val airStep = 1.0 - exp(-2.0 * PI * minOf(6500.0, sampleRate * 0.35) / sampleRate)
    private val rampStep = 1.0 / (sampleRate * 0.065).coerceAtLeast(1.0)
    private var bass = 0.0
    private var airLow = 0.0
    private var strength = 0.0
    private var requested = false

    val active: Boolean get() = channels == 2 && (requested || strength > 0.0)

    fun setEnabled(enabled: Boolean) {
        requested = enabled && channels == 2
    }

    fun apply(frame: DoubleArray) {
        if (!active) return
        val left = frame[0]
        val right = frame[1]
        val mid = (left + right) * 0.5
        bass += (mid - bass) * bassStep
        airLow += (mid - airLow) * airStep
        strength = if (requested) minOf(1.0, strength + rampStep) else maxOf(0.0, strength - rampStep)
        // Suppress correlated voice-band energy, retain low bass and a little
        // high-end center information. Never amplify side information.
        val reduction = strength * 0.94 * (mid - bass * 0.92 - (mid - airLow) * 0.18)
        frame[0] = left - reduction
        frame[1] = right - reduction
        if (!requested && strength == 0.0) {
            bass = 0.0
            airLow = 0.0
        }
    }

    /** Linked sample-peak safety for the karaoke-only fast path. */
    fun protect(frame: DoubleArray) {
        val peak = max(abs(frame[0]), abs(frame[1]))
        if (peak > 0.999) {
            val gain = 0.999 / peak
            frame[0] *= gain
            frame[1] *= gain
        }
    }
}
