/*
 * Capsule MUSIC — stationary multi-point optical density.
 * GPL-3.0
 */
package com.nikhil.yt.ui.player

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import kotlin.math.roundToInt

/**
 * Modern Android draws the density analytically in one shader pass per layer.
 * Older Android uses a tiny, reusable bilinearly filtered alpha texture with
 * the same field. No screenshots, full-resolution bitmaps or blur per frame.
 */
internal class LyricsDensityMask(private val ink: Boolean) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }
    private val destination = RectF()
    private val gpu = if (Build.VERSION.SDK_INT >= 33) createGpu(ink) else null
    private val fallback by lazy(LazyThreadSafetyMode.NONE) { DensityTexture(ink) }

    fun draw(canvas: Canvas, width: Float, height: Float, open: Float) {
        if (Build.VERSION.SDK_INT >= 33 && gpu != null && canvas.isHardwareAccelerated) {
            gpu.draw(canvas, paint, width, height, open)
        } else {
            paint.shader = null
            destination.set(0f, 0f, width, height)
            canvas.drawBitmap(fallback.update(open), null, destination, paint)
        }
    }

    @RequiresApi(33)
    private fun createGpu(ink: Boolean): GpuDensity? =
        try {
            GpuDensity(ink)
        } catch (_: RuntimeException) {
            // OEM shader compiler failures must never prevent opening Lyrics.
            null
        }

    @RequiresApi(33)
    private class GpuDensity(ink: Boolean) {
        private val shader = RuntimeShader(buildDensityShader())

        init {
            shader.setFloatUniform("ink", if (ink) 1f else 0f)
        }

        fun draw(canvas: Canvas, paint: Paint, width: Float, height: Float, open: Float) {
            shader.setFloatUniform("viewport", width, height)
            shader.setFloatUniform("opened", open)
            paint.shader = shader
            canvas.drawRect(0f, 0f, width, height, paint)
        }
    }

    private class DensityTexture(private val ink: Boolean) {
        // Adjacent samples are deliberately closer than the local matte/ink
        // gap, even near the steepest part of the phase field.
        private val width = 48
        private val height = 72
        private val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        private val pixels = IntArray(width * height)
        private val phase = FloatArray(pixels.size) { i ->
            lyricsDensityPhase(
                (i % width + 0.5f) / width,
                (i / width + 0.5f) / height,
            )
        }

        fun update(open: Float): Bitmap {
            for (i in pixels.indices) {
                val hidden = 1f - lyricsDensityCoverage(open, phase[i], ink)
                pixels[i] = (hidden * 255f).roundToInt().coerceIn(0, 255) shl 24
            }
            bitmap.setPixels(pixels, 0, width, 0, 0, width, height)
            return bitmap
        }
    }
}

/** Constants are shared with the JVM reference so the two paths agree. */
private fun buildDensityShader(): String = buildString {
    appendLine("uniform float2 viewport;")
    appendLine("uniform float opened;")
    appendLine("uniform float ink;")
    appendLine("half4 main(float2 pixel) {")
    appendLine("  float2 uv = pixel / viewport;")
    // Smooth mirror coordinate, identical to the JVM/texture path.
    appendLine("  float horizontal = 2.0 * uv.x - 1.0;")
    appendLine("  uv.x = horizontal * horizontal;")
    appendLine("  float total = 0.0; float weighted = 0.0;")
    LyricsDensityCenters.forEachIndexed { i, point ->
        appendLine("  float2 d$i = uv - float2(${point.x}, ${point.y});")
        appendLine("  float w$i = exp(-${LyricsDensitySpread} * dot(d$i, d$i));")
        appendLine("  total += w$i; weighted += w$i * ${point.phase};")
    }
    appendLine("  float phase = clamp(weighted / total, -1.0, 1.0);")
    appendLine("  float t = clamp(opened, 0.0, 1.0);")
    appendLine("  float local = clamp(t + 4.0 * ${LyricsDensityPhaseAmount} * phase * t * (1.0 - t), 0.0, 1.0);")
    appendLine("  float covered = ink > 0.5 ? smoothstep(${LyricsDensityInkStart}, 1.0, local) : smoothstep(0.0, ${LyricsDensityMatteEnd}, local);")
    appendLine("  return half4(0.0, 0.0, 0.0, 1.0 - covered);")
    appendLine("}")
}
