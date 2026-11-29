/*
 * Capsule MUSIC — opt-in live video ambient colours.
 * The existing decoder signals new frames. One tiny reused readback buffer
 * supplies spatial colour motion only while the full player is visible.
 */
package com.nikhil.yt.ui.player

import android.graphics.Bitmap
import com.nikhil.yt.playback.video.CapsulePlaybackMode
import com.nikhil.yt.playback.video.CapsuleVideoPlaybackState
import com.nikhil.yt.playback.video.CapsuleVideoPhase
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import kotlin.math.abs

// Frame-driven sampling, never a separate wallpaper timer. The old 220ms
// TextureView readbacks could heat the GPU even during ordinary playback.
// A 340ms active cadence and longer idle backoff feed the SAME smooth shader;
// they do not cap or slow the actual Media3 video decoder.
internal const val VIDEO_AMBIENT_CAPTURE_INTERVAL_MS = 340L
// Overlap successive frame samples without changing native material effects.
internal const val MINI_VIDEO_PALETTE_BLEND_MS = 620
internal fun capsuleVideoAmbientCaptureIntervalMs(unchangedSamples: Int): Long = when {
    unchangedSamples < 3 -> VIDEO_AMBIENT_CAPTURE_INTERVAL_MS
    unchangedSamples < 8 -> 640L
    // Identical frames need fewer TextureView GPU readbacks. Motion
    // retains the original 340ms cadence; actual decoder FPS is untouched.
    else -> 1_200L
}

/** Preserve the last VIDEO palette during buffer/surface interruptions. */
internal fun capsuleVideoAmbientShouldStayVisible(
    state: CapsuleVideoPlaybackState, mediaId: String?, enabled: Boolean,
    everPresentedFrame: Boolean = false,
): Boolean = enabled && mediaId != null && state.mediaId == mediaId &&
    // A restored/retained palette is NOT a reason to turn the page into VIDEO
    // before the first real frame is on screen. Once it appeared, keep its
    // light across transient rebuffer and decoder surface interruptions.
    (state.firstFrameReady || everPresentedFrame) &&
    state.preferredMode == CapsulePlaybackMode.VIDEO &&
    state.mode == CapsulePlaybackMode.VIDEO &&
    state.phase in setOf(
        CapsuleVideoPhase.PREPARING, CapsuleVideoPhase.PLAYING,
        CapsuleVideoPhase.BUFFERING, CapsuleVideoPhase.RECOVERING,
    )
internal const val VIDEO_AMBIENT_SAMPLE_WIDTH = 48
internal const val VIDEO_AMBIENT_SAMPLE_HEIGHT = 28

/**
 * Keep the last video colour field across transient decoder events.
 * The previous 0.018 noise gate suppressed gradual colour shifts even when
 * frames were available. Restore the original spatial renderer's finer gate;
 * static frames still use an adaptive lower sampling frequency.
 */
internal class CapsuleVideoAmbientCaptureMemory {
    var previous: CapsuleColorField? = null
    private var previousCompact: List<Color>? = null

    fun shouldPublish(frame: CapsuleVideoAmbientFrame, compact: Boolean = false): Boolean {
        val pigments = frame.compactBands
        val changed = if (compact && pigments != null) {
            capsuleVideoAmbientChanged(previousCompact, pigments)
        } else capsuleFieldChanged(previous, frame.field, threshold = 0.0045f)
        if (!changed) return false
        previous = frame.field
        previousCompact = pigments
        return true
    }
}

internal data class CapsuleVideoAmbientFrame(
    // Original audio track ID (not a possibly different chosen official clip ID).
    val mediaId: String,
    val bands: List<Color>,
    val field: CapsuleColorField,
    // Unshadowed video pigments for the mini material, whose renderer already shades them.
    val compactBands: List<Color>? = null,
)

/** A full-player sample is a warm fallback when the compact output reattaches. */
internal val LocalMiniVideoPalette = staticCompositionLocalOf<CapsuleVideoAmbientFrame?> { null }

/** Three regional pigments feed the existing material palette, never its geometry. */
internal fun capsuleMiniVideoPalette(fallback: List<Color>, bands: List<Color>?): List<Color> {
    if (bands.isNullOrEmpty()) return fallback
    return List(3) { index ->
        val first = index * bands.size / 3
        val end = ((index + 1) * bands.size / 3).coerceAtLeast(first + 1).coerceAtMost(bands.size)
        val region = bands.subList(first.coerceAtMost(bands.lastIndex), end)
        Color(region.map { it.red }.average().toFloat(),
            region.map { it.green }.average().toFloat(),
            region.map { it.blue }.average().toFloat())
    }
}

/** Only the active video output provides a sink; other surfaces are inert. */
internal val LocalCapsuleVideoAmbientEnabled = staticCompositionLocalOf { false }
internal val LocalCapsuleVideoAmbientSink =
    staticCompositionLocalOf<((CapsuleVideoAmbientFrame) -> Unit)?> { null }

/**
 * Pull colours out of an already rendered, 48×28 frame. Ignore wide letterbox
 * bars and fully black padding, without running Palette/ML, allocating another
 * decoder, or reading the original video file.
 */
internal fun capsuleVideoAmbientFrameFromBitmap(bitmap: Bitmap, mediaId: String): CapsuleVideoAmbientFrame? {
    if (bitmap.width < 7 || bitmap.height < 5 || mediaId.isBlank()) return null
    val width = bitmap.width
    val height = bitmap.height
    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
    val bandCount = 7
    var nonBlack = 0
    val rawBands = List(bandCount) { band ->
        val xStart = band * width / bandCount
        val xEnd = ((band + 1) * width / bandCount).coerceAtMost(width)
        var r = 0
        var g = 0
        var b = 0
        var n = 0
        // Sample the visible heart of the frame, not codec black bars.
        for (y in height / 6 until height * 5 / 6 step 2) {
            for (x in xStart until xEnd) {
                val argb = pixels[y * width + x]
                val rr = argb ushr 16 and 255
                val gg = argb ushr 8 and 255
                val bb = argb and 255
                if (rr + gg + bb < 31) continue
                r += rr
                g += gg
                b += bb
                n++
            }
        }
        nonBlack += n
        if (n == 0) Color(0xFF101014)
        else {
            Color(r.toFloat() / n / 255f, g.toFloat() / n / 255f, b.toFloat() / n / 255f)
        }
    }
    // Keep the last valid colours during black cuts / unstable first frames.
    if (nonBlack < 4) return null
    // The image's Y structure matters just as much as left/right colours.
    // This small 12x10 grid is our REAL input, not seven painted stripes.
    val field = bitmap.capsuleColorField(width.toFloat() / height, video = true, pixelBuffer = pixels)
    val bands = rawBands.map { lerp(it, Color(0xFF101014), 0.50f) }
    return CapsuleVideoAmbientFrame(mediaId, bands, field, compactBands = rawBands.map(::capsuleCompactVideoPigment))
}

/** Smooth the captured video field like Scene Light's cover-derived field.
 * Execute on the capture worker; only immutable results reach Compose. */
internal fun capsuleSceneLightVideoFrame(
    frame: CapsuleVideoAmbientFrame,
    filter: CapsuleVideoLightFilter,
    nowNs: Long,
): CapsuleVideoAmbientFrame {
    val diffuse = filter.apply(frame.field, nowNs)
    return frame.copy(field = diffuse, bands = capsuleBandsFromField(diffuse))
}

/** Preserve hue, increase chroma modestly and lift dim colored scenes.
 * Neutral pixels remain neutral; the material renderer still owns its shading.
 * Soft maximum prevents a white frame from flooding the compact controls. */
internal fun capsuleCompactVideoPigment(color: Color): Color {
    val peak = maxOf(color.red, color.green, color.blue)
    val low = minOf(color.red, color.green, color.blue)
    val chroma = peak - low
    val gray = (color.red + color.green + color.blue) / 3f
    val gain = if (chroma > 0.035f && peak > 0.10f)
        (0.72f / peak).coerceIn(1f, 1.65f) else 1f
    val saturation = 1f + 0.28f * (chroma / 0.12f).coerceIn(0f, 1f)
    fun channel(value: Float): Float = ((gray + (value - gray) * saturation) * gain).coerceIn(0f, 1f)
    val r = channel(color.red)
    val g = channel(color.green)
    val b = channel(color.blue)
    val limit = maxOf(r, g, b)
    val shoulder = if (limit > 0.88f) 0.88f / limit else 1f
    return Color(r * shoulder, g * shoulder, b * shoulder)
}

/** Ignore tiny colour noise: refreshing the wallpaper costs more than it adds. */
internal fun capsuleVideoAmbientChanged(previous: List<Color>?, next: List<Color>): Boolean {
    if (previous == null || previous.size != next.size) return true
    val average = previous.indices.sumOf { index ->
        val a = previous[index]
        val b = next[index]
        (abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue)).toDouble()
    } / (next.size * 3)
    return average > 0.018
}
