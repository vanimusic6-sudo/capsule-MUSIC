// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.ui.player

import android.annotation.TargetApi
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Matrix
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.nativeCanvas
import kotlin.math.ceil

// Same quintic opacity envelope as immersivePhotoFeatherAlpha, evaluated at
// screen pixel resolution. Fixed noise, not an animated texture or blur.
internal const val IMMERSIVE_PHOTO_MASK_AGSL = """
uniform float height;
uniform float2 edges;
half4 main(float2 p) {
    float y = p.y / height;
    if (y <= edges.x) return half4(1.0);
    if (y >= edges.y) return half4(0.0);
    float t = clamp((y - edges.x) / (edges.y - edges.x), 0.0, 1.0);
    float opacity = 1.0 - t*t*t*(t*(6.0*t - 15.0) + 10.0);
    float n = fract(52.9829189 * fract(dot(floor(p), float2(0.06711056, 0.00583715))));
    float a = clamp(opacity + (n - 0.5) / 255.0, 0.0, 1.0);
    return half4(half(a));
}
"""

@TargetApi(33)
private fun agslMask(height: Float): ShaderBrush =
    ShaderBrush(RuntimeShader(IMMERSIVE_PHOTO_MASK_AGSL).apply {
        setFloatUniform("height", height)
        setFloatUniform("edges", IMMERSIVE_PHOTO_MASK_START, IMMERSIVE_PHOTO_MASK_END)
    })

// Older Android and software-canvas captures use the identical envelope.
// Four physical-pixel columns, repeated horizontally. Only 4*height pixels
// are allocated on a cache miss, never a screen-sized texture or per frame.
private fun cachedMask(height: Float): ShaderBrush {
    val rows = ceil(height).toInt().coerceIn(1, 4096)
    val pixels = IntArray(4 * rows) { index ->
        val alpha = immersiveDitherByte(
            immersivePhotoFeatherAlpha((index / 4 + 0.5f) / rows), index % 4, index / 4,
        )
        (alpha shl 24) or 0x00FFFFFF
    }
    val bitmap = Bitmap.createBitmap(pixels, 4, rows, Bitmap.Config.ARGB_8888)
    val shader = BitmapShader(bitmap, Shader.TileMode.REPEAT, Shader.TileMode.CLAMP)
    shader.setLocalMatrix(Matrix().apply { setScale(1f, height / rows) })
    return ShaderBrush(shader)
}

/** Replace the existing DstIn mask only. The caller already owns the layer. */
internal fun Modifier.capsuleDitheredPhotoMask(): Modifier = drawWithCache {
    val height = size.height.coerceAtLeast(1f)
    val gpu = if (Build.VERSION.SDK_INT >= 33) {
        try { agslMask(height) } catch (_: IllegalArgumentException) { null }
    } else null
    val fallback by lazy(LazyThreadSafetyMode.NONE) { cachedMask(height) }
    onDrawWithContent {
        drawContent()
        val mask = if (gpu != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated) gpu else fallback
        drawRect(brush = mask, blendMode = BlendMode.DstIn)
    }
}
