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
 * Six distinct, stationary bloom origins. Their elliptical influence is
 * compact and feathered, rather than a single moving mask or global fade.
 * Mirrored pairs eliminate horizontal drift but each height has its own
 * origin, width, and start time.
 */
internal data class LyricsDensityOrigin(
    val x: Float, val y: Float,
    val radiusX: Float, val radiusY: Float,
    val strength: Float,
)

internal val LyricsDensityOrigins = listOf(
    LyricsDensityOrigin(0.19f, 0.16f, 0.29f, 0.23f, 1f),
    LyricsDensityOrigin(0.81f, 0.16f, 0.29f, 0.23f, 1f),
    LyricsDensityOrigin(0.34f, 0.48f, 0.24f, 0.22f, 0.84f),
    LyricsDensityOrigin(0.66f, 0.48f, 0.24f, 0.22f, 0.84f),
    LyricsDensityOrigin(0.15f, 0.85f, 0.29f, 0.23f, 0.94f),
    LyricsDensityOrigin(0.85f, 0.85f, 0.29f, 0.23f, 0.94f),
)

internal const val LyricsDensityStagger = 0.32f
internal const val LyricsDensityMatteEnd = 0.48f
internal const val LyricsDensityInkStart = 0.52f
internal const val LyricsDensityRamp = 0.22f
internal const val LyricsDensityTextureWidth = 144
internal const val LyricsDensityTextureHeight = 216

internal fun lyricsDensityPhase(x: Float, y: Float): Float {
    var remaining = 1f
    for (origin in LyricsDensityOrigins) {
        val dx = (x.coerceIn(0f, 1f) - origin.x) / origin.radiusX
        val dy = (y.coerceIn(0f, 1f) - origin.y) / origin.radiusY
        val q = (1f - dx * dx - dy * dy).coerceIn(0f, 1f)
        remaining *= 1f - origin.strength * q * q * (3f - 2f * q)
    }
    return (1f - 2f * remaining).coerceIn(-1f, 1f)
}

/** The first origins react immediately; their surrounding gradients and
 * the spaces between them have genuinely staggered local clocks. */
internal fun lyricsDensityLocalTime(open: Float, phase: Float): Float {
    val delay = LyricsDensityStagger * (1f - phase.coerceIn(-1f, 1f)) * 0.5f
    if (open <= delay) return 0f
    if (open >= 1f || open >= delay + (1f - LyricsDensityStagger)) return 1f
    return ((open - delay) / (1f - LyricsDensityStagger)).coerceIn(0f, 1f)
}

/** Rounded linear ramp: continuous slope with no sharp middle acceleration. */
internal fun lyricsDensityRamp(value: Float): Float {
    val t = value.coerceIn(0f, 1f)
    val r = LyricsDensityRamp
    val span = 1f - r
    return when {
        t < r -> t * t / (2f * r * span)
        t > 1f - r -> {
            val remaining = 1f - t
            1f - remaining * remaining / (2f * r * span)
        }
        else -> (t - r * 0.5f) / span
    }
}

internal fun lyricsDensityCoverage(open: Float, phase: Float, ink: Boolean): Float {
    val local = lyricsDensityLocalTime(open, phase)
    val t = if (ink) (local - LyricsDensityInkStart) / (1f - LyricsDensityInkStart)
    else local / LyricsDensityMatteEnd
    return lyricsDensityRamp(t)
}

internal enum class LyricsDensityLayerState { HIDDEN, PARTIAL, OPAQUE }

/** Conservative bounds shared by drawing and compositing; no full-screen
 * intermediate target or invisible UI draw when the region is uniform. */
internal fun lyricsDensityLayerState(open: Float, ink: Boolean): LyricsDensityLayerState {
    val t = open.coerceIn(0f, 1f)
    val earliest = lyricsDensityLocalTime(t, 1f)
    val latest = lyricsDensityLocalTime(t, -1f)
    return when {
        earliest <= (if (ink) LyricsDensityInkStart else 0f) ->
            LyricsDensityLayerState.HIDDEN
        latest >= (if (ink) 1f else LyricsDensityMatteEnd) ->
            LyricsDensityLayerState.OPAQUE
        else -> LyricsDensityLayerState.PARTIAL
    }
}
