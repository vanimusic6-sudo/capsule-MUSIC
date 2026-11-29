/* Capsule MUSIC — continuous compact palette motion. GPL-3.0. */
package com.nikhil.yt.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.exp

// Two cascaded first-order stages are a critically damped low-pass filter.
// Exact integration makes it independent of the display refresh rate.
// The visible derivative depends on the two states, never the new target:
// changing a sampled color cannot restart or abruptly stop the motion.
internal class MiniPaletteFlow(initial: List<Color>) {
    private val lead = channels(initial)
    private val output = lead.copyOf()
    private var target = lead.copyOf()
    var lastFrameNanos: Long? = null

    fun retarget(colors: List<Color>) { target = channels(colors) }
    // STOP/START is not a new palette. Keep both filter stages and discard only elapsed wall time.
    fun suspendClock() { lastFrameNanos = null }
    fun snap(colors: List<Color>) {
        retarget(colors)
        target.copyInto(lead)
        target.copyInto(output)
        lastFrameNanos = null
    }
    fun step(seconds: Double) {
        if (!seconds.isFinite() || seconds <= 0.0) return
        val t = seconds.coerceAtMost(0.10) * 7.0
        val decay = exp(-t)
        for (i in output.indices) {
            val a = lead[i] - target[i]
            val b = output[i] - target[i]
            output[i] = (target[i] + (b + a * t) * decay).coerceIn(0.0, 1.0)
            lead[i] = (target[i] + a * decay).coerceIn(0.0, 1.0)
        }
    }
    fun settled(): Boolean = output.indices.all {
        abs(output[it] - target[it]) < 0.001 && abs(lead[it] - target[it]) < 0.001
    }
    fun velocity(channel: Int): Double = 7.0 * (lead[channel] - output[channel])
    fun palette(): List<Color> = List(3) { i ->
        Color(output[i * 3].toFloat(), output[i * 3 + 1].toFloat(), output[i * 3 + 2].toFloat())
    }
    private fun channels(colors: List<Color>): DoubleArray = DoubleArray(9) { i ->
        val c = colors.getOrElse(i / 3) { Color.Black }
        (when (i % 3) { 0 -> c.red; 1 -> c.green; else -> c.blue }).toDouble()
    }
}

@Composable
internal fun rememberMiniPaletteFlow(target: List<Color>, visible: Boolean): List<Color> {
    val flow = remember { MiniPaletteFlow(target) }
    var displayed by remember { mutableStateOf(target) }
    LaunchedEffect(target, visible) {
        if (!visible) {
            flow.suspendClock()
            return@LaunchedEffect
        }
        flow.retarget(target)
        while (!flow.settled()) {
            withFrameNanos { now ->
                val previous = flow.lastFrameNanos
                flow.lastFrameNanos = now
                if (previous != null) flow.step((now - previous) / 1_000_000_000.0)
                displayed = flow.palette()
            }
        }
        flow.snap(target)
        displayed = target
    }
    return displayed
}
