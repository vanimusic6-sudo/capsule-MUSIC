/* Capsule MUSIC — original stereo PCM vocal reduction. GPL-3.0. */
package com.nikhil.yt.playback

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt
import kotlin.math.tan

/** Full center subtraction above a second-order bass-preserving crossover.
 * This is not stem separation: stereo vocals and central instruments remain a limitation.
 */
internal class CapsuleKaraokeStage(sampleRate: Int, private val channels: Int) {
    private val k = tan(PI * minOf(125.0, sampleRate * 0.2) / sampleRate)
    private val norm = 1.0 / (1.0 + sqrt(2.0) * k + k * k)
    private val b0 = k * k * norm
    private val b1 = 2.0 * b0
    private val a1 = 2.0 * (k * k - 1.0) * norm
    private val a2 = (1.0 - sqrt(2.0) * k + k * k) * norm
    private val rampStep = 1.0 / (sampleRate * 0.065).coerceAtLeast(1.0)
    private var z1 = 0.0
    private var z2 = 0.0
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
        val bass = b0 * mid + z1
        z1 = b1 * mid - a1 * bass + z2
        z2 = b0 * mid - a2 * bass
        strength = if (requested) minOf(1.0, strength + rampStep) else maxOf(0.0, strength - rampStep)
        val reduction = strength * (mid - bass)
        frame[0] = left - reduction
        frame[1] = right - reduction
        if (!requested && strength == 0.0) {
            z1 = 0.0
            z2 = 0.0
        }
    }

    fun protect(frame: DoubleArray) {
        val peak = max(abs(frame[0]), abs(frame[1]))
        if (peak > 0.999) {
            val gain = 0.999 / peak
            frame[0] *= gain
            frame[1] *= gain
        }
    }
}
