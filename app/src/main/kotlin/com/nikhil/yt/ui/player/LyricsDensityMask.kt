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
internal class LyricsDensityMask(
    private val ink: Boolean,
    private val variantProvider: () -> LyricsDensityVariant = { LyricsDensityVariant.BROKEN_LIGHT },
) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
    }
    private val destination = RectF()
    private val gpu = if (Build.VERSION.SDK_INT >= 33) createGpu(ink) else null
    private val fallback by lazy(LazyThreadSafetyMode.NONE) { DensityTexture(ink) }

    fun coverageState(open: Float): LyricsDensityLayerState =
        lyricsDensityLayerState(open, ink)

    fun draw(canvas: Canvas, width: Float, height: Float, open: Float, variant: LyricsDensityVariant = variantProvider()) {
        if (Build.VERSION.SDK_INT >= 33 && gpu != null && canvas.isHardwareAccelerated) {
            gpu.draw(canvas, paint, width, height, open, variant)
        } else {
            paint.shader = null
            destination.set(0f, 0f, width, height)
            canvas.drawBitmap(fallback.update(open, variant), null, destination, paint)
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

        fun draw(canvas: Canvas, paint: Paint, width: Float, height: Float, open: Float, variant: LyricsDensityVariant) {
            shader.setFloatUniform("viewport", width, height)
            shader.setFloatUniform("opened", open)
            shader.setFloatUniform("variant", variant.ordinal.toFloat())
            paint.shader = shader
            canvas.drawRect(0f, 0f, width, height, paint)
        }
    }

    private class DensityTexture(private val ink: Boolean) {
        // Adjacent samples are deliberately closer than the local matte/ink
        // gap, even near the steepest part of the phase field.
        private val width = LyricsDensityTextureWidth
        private val height = LyricsDensityTextureHeight
        private val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        private val pixels = IntArray(width * height)
        // Cache each field once on the fallback path; no per-frame geometry
        // calculations or additional bitmap allocations.
        private val phases = arrayOfNulls<FloatArray>(LyricsDensityVariant.entries.size)

        fun update(open: Float, variant: LyricsDensityVariant): Bitmap {
            val phase = phases[variant.ordinal] ?: FloatArray(pixels.size) { i ->
                lyricsDensityPhase(
                    (i % width + 0.5f) / width,
                    (i / width + 0.5f) / height,
                    variant,
                )
            }.also { phases[variant.ordinal] = it }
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
    appendLine("uniform float variant;")
    appendLine("float densityRamp(float value) {")
    appendLine("  float t = clamp(value, 0.0, 1.0);")
    appendLine("  float r = ${LyricsDensityRamp}; float span = 1.0 - r;")
    appendLine("  if (t < r) return t * t / (2.0 * r * span);")
    appendLine("  if (t > 1.0 - r) { float z = 1.0 - t; return 1.0 - z * z / (2.0 * r * span); }")
    appendLine("  return (t - r * 0.5) / span;")
    appendLine("}")
    appendLine("float bloom(float2 delta, float strength) {")
    appendLine("  float q = clamp(1.0 - dot(delta, delta), 0.0, 1.0);")
    appendLine("  return strength * q * q * (3.0 - 2.0 * q);")
    appendLine("}")
    appendLine("half4 main(float2 pixel) {")
    appendLine("  float2 uv = clamp(pixel / viewport, 0.0, 1.0);")
    appendLine("  float remaining = 1.0;")
    // One compiled shader, uniform branch shared by every pixel. No shader
    // compilation or extra rendering passes when the optical field changes.
    LyricsDensityVariant.entries.forEachIndexed { index, variant ->
        val branch = if (index == 0) "if (variant < 0.5)" else if (index == 1) "else if (variant < 1.5)" else "else"
        appendLine("  $branch {")
        variant.origins.forEach { origin ->
            appendLine("    remaining *= 1.0 - bloom((uv - float2(${origin.x}, ${origin.y})) * float2(${1f / origin.radiusX}, ${1f / origin.radiusY}), ${origin.strength});")
        }
        appendLine("  }")
    }
    appendLine("  float phase = clamp(1.0 - 2.0 * remaining, -1.0, 1.0);")
    appendLine("  float delay = ${LyricsDensityStagger} * (1.0 - phase) * 0.5;")
    appendLine("  float shifted = clamp((opened - delay) / (1.0 - ${LyricsDensityStagger}), 0.0, 1.0);")
    appendLine("  float local = clamp(${LyricsDensitySharedOnset} * opened + (1.0 - ${LyricsDensitySharedOnset}) * shifted, 0.0, 1.0);")
    appendLine("  float covered = densityRamp(ink > 0.5 ? (local - ${LyricsDensityInkStart}) / (1.0 - ${LyricsDensityInkStart}) : local / ${LyricsDensityMatteEnd});")
    appendLine("  return half4(0.0, 0.0, 0.0, 1.0 - covered);")
    appendLine("}")
}
