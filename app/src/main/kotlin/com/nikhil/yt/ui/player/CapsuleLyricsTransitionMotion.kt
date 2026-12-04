/*
 * Capsule MUSIC — player / Lyrics physical page transform.
 * GPL-3.0
 */
package com.nikhil.yt.ui.player

import androidx.compose.ui.geometry.Rect
import kotlin.math.PI
import kotlin.math.sin

/**
 * Sample the entire Lyrics transition from just two *spring positions*,
 * independent of display refresh rate. Avoid time-based foreground delays,
 * multiple page masks and animator updates in the Compose composition phase.
 */
internal fun capsuleLyricsEdgeRecoil(body: Float, lead: Float): Float {
    val progress = body.coerceIn(0f, 1f)
    val envelope = sin((PI * progress).toFloat()).coerceAtLeast(0f)
    return ((lead - body) * envelope).coerceIn(-0.18f, 0.18f)
}

/**
 * The aperture top edge may overrun the screen by at most 0.4% of its height
 * (approximately 3px for a 60Hz phone), then settle softly. Both foreground
 * and backdrop cancel this exact travel, so NO text or gradient travels.
 */
internal fun capsuleLyricsLandingTravel(body: Float): Float =
    body.coerceIn(-0.004f, 1f)

/**
 * No solid-colour page should flash before the lyric document has settled.
 * The fullscreen backdrop is introduced by the SAME spring as its vertical
 * travel; the current player remains visible during the earliest frames.
 */
internal fun capsuleLyricsSheetBackdropOpacity(body: Float): Float {
    val p = ((0.98f - body.coerceIn(0f, 1f)) / 0.55f).coerceIn(0f, 1f)
    return p * p * (3f - 2f * p)
}

/** Sheet opening and page ink are one motion; reversible on every single frame. */
internal fun capsuleLyricsForegroundOpacity(body: Float): Float {
    val progress = body.coerceIn(0f, 1f)
    // The painterly scene (gradient) appears with the mask; text becomes
    // opaque WHILE the aperture is still moving, rather than popping in
    // after it reaches the top. The smoothstep has zero endpoint slope at
    // both the reveal and retract boundaries and is fully reversible.
    val reveal = ((0.92f - progress) / 0.42f).coerceIn(0f, 1f)
    return reveal * reveal * (3f - 2f * reveal)
}

/** Match layer travel and the inverse counter-travel exactly. */
internal fun capsuleLyricsTranslation(
    body: Float,
    recoil: Float,
    heightPx: Float,
    recoilBudgetPx: Float,
): Float = capsuleLyricsLandingTravel(body) * heightPx + recoil * recoilBudgetPx

/**
 * One low-cost optical "ink" handoff, with a natural small waterfall:
 * transport (first visible near the bottom), timeline, live lyric lines,
 * and the top bar (last visible once the aperture reaches the top).
 * Unlike four independent Animatables, the whole choreography samples
 * only the existing spring's position and can reverse in ONE frame.
 */
internal enum class LyricsInkZone { HEADER, LINES, TIMELINE, CONTROLS }

internal fun capsuleLyricsZoneOpacity(
    sheetPosition: Float,
    zone: LyricsInkZone,
): Float {
    val (start, finish) = when (zone) {
        LyricsInkZone.CONTROLS -> 0.90f to 0.47f
        LyricsInkZone.TIMELINE -> 0.78f to 0.38f
        LyricsInkZone.LINES -> 0.74f to 0.21f
        LyricsInkZone.HEADER -> 0.35f to 0.025f
    }
    val t = ((start - sheetPosition.coerceIn(0f, 1f)) / (start - finish))
        .coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Local 6dp float-in; never rescales glyphs or moves their layout bounds. */
internal fun capsuleLyricsZoneFloatDp(
    sheetPosition: Float,
    zone: LyricsInkZone,
): Float {
    val a = capsuleLyricsZoneOpacity(sheetPosition, zone)
    return 6f * (1f - a) * (1f - a)
}

/** Physically expand the measured compact card into the same fullscreen layer. */
internal fun capsuleInlineLyricsMorphBounds(
    start: Rect, widthPx: Float, heightPx: Float, progress: Float,
): Rect {
    val t = progress.coerceIn(0f, 1f)
    val rest = 1f - t
    return Rect(
        left = start.left * rest,
        top = start.top * rest,
        right = start.right * rest + widthPx * t,
        bottom = start.bottom * rest + heightPx * t,
    )
}

/** Hide the source text seamlessly as its own gradient starts to expand. */
internal fun capsuleInlineMorphSurfaceOpacity(progress: Float): Float {
    val t = (progress / 0.15f).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/** Reveal full-sized text with the same spring, after its canvas has grown. */
internal fun capsuleInlineMorphContentOpacity(progress: Float): Float {
    val t = ((progress - 0.25f) / 0.55f).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

/**
 * Single coverage handoff. For every frame, the destination ink is either
 * hidden or painted over a fully opaque matte. The source remains unchanged.
 * Both directions use the same piecewise curve, and never expose two UIs.
 */
private const val LyricsMatteCoveredAt = 0.50f

private fun lyricsPanelSmooth(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun lyricsPanelInkProgress(closed: Float): Float =
    (closed / LyricsMatteCoveredAt).coerceIn(0f, 1f)

internal fun lyricsPanelScale(closed: Float): Float =
    1f - 0.01f * lyricsPanelSmooth(lyricsPanelInkProgress(closed))

internal fun lyricsPanelTravelDp(closed: Float): Float =
    12f * lyricsPanelSmooth(lyricsPanelInkProgress(closed))

internal fun lyricsPanelBackdropAlpha(closed: Float): Float =
    lyricsPanelSmooth((1f - closed) / (1f - LyricsMatteCoveredAt))

// Actual uncovered fraction, not another compositing layer.
internal fun lyricsPanelSourceAlpha(closed: Float): Float =
    1f - lyricsPanelBackdropAlpha(closed)

internal fun lyricsPanelForegroundAlpha(closed: Float): Float =
    1f - lyricsPanelSmooth(lyricsPanelInkProgress(closed))

/** Normalized feathered wave; 0.83 covers every corner of the offset ellipse. */
internal data class LyricsSpatialWave(
    val outerRadius: Float,
    val innerStop: Float,
    val centerAlpha: Float,
)

internal fun lyricsSpatialWave(progress: Float): LyricsSpatialWave {
    val p = progress.coerceIn(0f, 1f)
    val feather = 0.20f
    val outer = (p * (0.83f + feather * 2f)).coerceAtLeast(0.0001f)
    val inner = (outer - feather * 2f).coerceAtLeast(0f)
    return LyricsSpatialWave(
        outerRadius = outer,
        innerStop = (inner / outer).coerceIn(0f, 1f),
        centerAlpha = (p * (0.83f + feather * 2f) / (feather * 2f)).coerceIn(0f, 1f),
    )
}
