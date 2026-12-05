/*
 * Capsule MUSIC — player / Lyrics physical page transform.
 * GPL-3.0
 */
package com.nikhil.yt.ui.player

import androidx.compose.ui.geometry.Rect
import androidx.compose.animation.core.CubicBezierEasing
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
 * A composition-aligned density field: the title/header and transport
 * deck are broad horizontal origins, while the lyrics body is approached
 * by two gentle lateral gradients. Coordinates are viewport proportions,
 * not measured control bounds. No arbitrary interior spots or diagonal
 * sweep; keep the established timing and shared onset unchanged.
 */
internal data class LyricsDensityOrigin(
    val x: Float, val y: Float,
    val radiusX: Float, val radiusY: Float,
    val strength: Float,
)

internal val LyricsDensityOrigins = listOf(
    // A full-width header, rather than two disconnected corner spots.
    LyricsDensityOrigin(0.50f, 0.085f, 1.10f, 0.24f, 1f),
    // The timeline/volume/transport area reads as one optical group.
    LyricsDensityOrigin(0.50f, 0.88f, 1.10f, 0.28f, 0.98f),
    // The broad, mutually overlapping side gradients fill the text body.
    LyricsDensityOrigin(0.08f, 0.40f, 0.68f, 0.34f, 0.78f),
    LyricsDensityOrigin(0.92f, 0.40f, 0.68f, 0.34f, 0.78f),
)

/** Three stationary optical fields, with a common clock and no moving UI geometry. */
internal enum class LyricsDensityVariant {
    BROKEN_LIGHT, SIDE_BLOOM, CENTER_BLOOM;

    val origins: List<LyricsDensityOrigin>
        get() = when (this) {
            BROKEN_LIGHT -> LyricsDensityOrigins
            SIDE_BLOOM -> LyricsSideBloomOrigins
            CENTER_BLOOM -> LyricsCenterBloomOrigins
        }
}

private val LyricsSideBloomOrigins = listOf(
    LyricsDensityOrigin(0.02f, 0.47f, 0.70f, 0.68f, 0.96f),
    LyricsDensityOrigin(0.98f, 0.47f, 0.70f, 0.68f, 0.96f),
    LyricsDensityOrigin(0.50f, 0.10f, 1.10f, 0.28f, 0.60f),
    LyricsDensityOrigin(0.50f, 0.89f, 1.10f, 0.32f, 0.73f),
)

private val LyricsCenterBloomOrigins = listOf(
    LyricsDensityOrigin(0.50f, 0.46f, 0.85f, 0.42f, 0.98f),
    LyricsDensityOrigin(0.50f, 0.70f, 0.76f, 0.34f, 0.76f),
    LyricsDensityOrigin(0.50f, 0.08f, 1.10f, 0.28f, 0.62f),
    LyricsDensityOrigin(0.50f, 0.92f, 1.10f, 0.24f, 0.68f),
)

/** Select one of the two other fields; never repeat the immediately previous one. */
internal fun nextLyricsDensityVariant(previous: LyricsDensityVariant, alternative: Int): LyricsDensityVariant =
    LyricsDensityVariant.entries[(previous.ordinal + 1 + alternative.coerceIn(0, 1)) %
        LyricsDensityVariant.entries.size]

/**
 * Keep most of the 540 ms opening available to the actual optical handoff.
 * Regional density already smooths its endpoints; a second strongly eased
 * clock concentrates their entire reveal around the midpoint.
 */
internal val LyricsPanelOpticalOpenEasing = CubicBezierEasing(0.25f, 0.12f, 0.75f, 0.88f)

/** A shallow reversible ink gain, with visibility owned by the density mask. */
internal fun lyricsOpticalInkGain(open: Float): Float {
    val t = open.coerceIn(0f, 1f)
    return 0.72f + 0.28f * t * t * (3f - 2f * t)
}

internal const val LyricsDensityStagger = 0.26f
internal const val LyricsDensitySharedOnset = 0.12f
internal const val LyricsDensityMatteEnd = 0.48f
internal const val LyricsDensityInkStart = 0.52f
internal const val LyricsDensityRamp = 0.22f
internal const val LyricsDensityTextureWidth = 144
internal const val LyricsDensityTextureHeight = 216

internal fun lyricsDensityPhase(x: Float, y: Float, variant: LyricsDensityVariant = LyricsDensityVariant.BROKEN_LIGHT): Float {
    var remaining = 1f
    for (origin in variant.origins) {
        val dx = (x.coerceIn(0f, 1f) - origin.x) / origin.radiusX
        val dy = (y.coerceIn(0f, 1f) - origin.y) / origin.radiusY
        val q = (1f - dx * dx - dy * dy).coerceIn(0f, 1f)
        remaining *= 1f - origin.strength * q * q * (3f - 2f * q)
    }
    return (1f - 2f * remaining).coerceIn(-1f, 1f)
}

/** The shared onset links the gradients without removing local timing.
 * All regions move immediately, and early regions still lead the field. */
internal fun lyricsDensityLocalTime(open: Float, phase: Float): Float {
    val t = open.coerceIn(0f, 1f)
    if (t == 0f || t == 1f) return t
    val delay = LyricsDensityStagger * (1f - phase.coerceIn(-1f, 1f)) * 0.5f
    val shifted = ((t - delay) / (1f - LyricsDensityStagger)).coerceIn(0f, 1f)
    return (LyricsDensitySharedOnset * t + (1f - LyricsDensitySharedOnset) * shifted)
        .coerceIn(0f, 1f)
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

/** True optical defocus during the handoff; exact zero at both rest states.
 * Outgoing content loses detail early. Incoming content resolves continuously.
 * The density field still prevents the two sets of readable controls overlapping. */
internal fun lyricsOpticalBlurDp(open: Float, incoming: Boolean): Float {
    val t = open.coerceIn(0f, 1f)
    if (t == 0f || t == 1f) return 0f
    val radius = if (incoming) {
        val rise = lyricsDensityRamp(t / 0.30f)
        val fall = lyricsDensityRamp((1f - t) / 0.65f)
        7.5f * rise * fall
    } else {
        val rise = lyricsDensityRamp(t / 0.32f)
        val fall = lyricsDensityRamp((0.74f - t) / 0.26f)
        12f * rise * fall
    }
    return radius
}
