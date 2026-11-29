/*
 * Capsule MUSIC
 * Calm procedural backgrounds shared by the player, mini-player and dock.
 * GPL-3.0
 */

package com.nikhil.yt.ui.player

import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.delay
import androidx.compose.ui.MotionDurationScale
import kotlinx.coroutines.flow.collectLatest
import kotlin.coroutines.coroutineContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.colorControls
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.nikhil.yt.ui.component.LocalCapsuleBackgroundMotionEnabled
import kotlinx.coroutines.isActive
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

internal enum class CapsuleBackgroundEffect {
    MATTE_GRADIENT,
    TONAL_WASH,
    AMBIENT_GLOW,
    COLOR_FLOW,
    CAPSULE_STAR,
    NEBULA,
    CAPSULE_GLOW,
}

internal fun capsuleBackgroundNeedsClock(effect: CapsuleBackgroundEffect): Boolean =
    when (effect) {
        CapsuleBackgroundEffect.COLOR_FLOW,
        CapsuleBackgroundEffect.CAPSULE_STAR,
        CapsuleBackgroundEffect.NEBULA,
        -> true

        CapsuleBackgroundEffect.MATTE_GRADIENT,
        CapsuleBackgroundEffect.TONAL_WASH,
        CapsuleBackgroundEffect.AMBIENT_GLOW,
        CapsuleBackgroundEffect.CAPSULE_GLOW,
        -> false
    }

internal const val STATIC_BACKGROUND_TIME_MS = 6_480L

/**
 * Only long-period wallpaper drift is rate-limited. Gesture springs, video,
 * lyrics and player/comet animations remain at the native display refresh rate.
 * Mini-player artwork barely moves in a 70dp slot and can be throttled.
 * Decorative wallpaper changes by less than one pixel between 33ms frames.
 * A 30Hz clock is therefore enough for the drifting lights and stars, even on
 * 120Hz panels. User gestures, lyrics, progress, video and orbit animations
 * keep their own native display-frame clocks; they are NOT throttled.
 */
internal const val FULL_AMBIENT_FRAME_DELAY_MS = 32L
internal const val COMPACT_AMBIENT_FRAME_DELAY_MS = 48L
internal fun capsuleAmbientFrameDelayMs(compact: Boolean) =
    if (compact) COMPACT_AMBIENT_FRAME_DELAY_MS else FULL_AMBIENT_FRAME_DELAY_MS

/** One display-synchronized timeline. Only visible, requested motion owns a clock;
 * state is read in drawing so frames do not recompose or remeasure the player. */
@Composable
internal fun rememberCapsuleAnimationTime(
    compact: Boolean,
    running: Boolean = true,
    retainedTime: androidx.compose.runtime.MutableLongState? = null,
): State<Long> {
    /*
     * This is an animation timeline, not wall-clock time.
     *
     * Using SystemClock.elapsedRealtime() directly makes paused backgrounds jump to a different
     * phase when animated=false and jump again on resume. Accumulate only the time spent running
     * instead, so pause means a real freeze of the current frame.
     */
    val time = retainedTime ?: remember { mutableLongStateOf(STATIC_BACKGROUND_TIME_MS) }
    val isVisible = appIsOnScreen()
    val motionEnabled = LocalCapsuleBackgroundMotionEnabled.current
    LaunchedEffect(compact, isVisible, running, motionEnabled, time) {
        if (!isVisible || !running || !motionEnabled) return@LaunchedEffect
        val durationScale = coroutineContext[MotionDurationScale]
        snapshotFlow { durationScale?.scaleFactor ?: 1f }.collectLatest { scale ->
            // Accessibility is a user/system choice, not an energy heuristic.
            if (scale <= 0f) return@collectLatest
            var previousTick: Long? = null
            var remainderNanos = 0L
            while (isActive) {
                withInfiniteAnimationFrameNanos { now ->
                    val delta = ((now - (previousTick ?: now)).coerceAtLeast(0L) / scale).toLong()
                    val elapsed = remainderNanos + delta
                    val wholeMs = elapsed / 1_000_000L
                    if (wholeMs > 0L) time.longValue += wholeMs
                    remainderNanos = elapsed % 1_000_000L
                    previousTick = now
                }
                // This clock belongs only to decorative wallpaper. Sleeping
                // between subpixel changes avoids waking GPU on every vsync
                // throughout a full song. Cancellation on pause/background
                // remains immediate, while other animations stay full-rate.
                delay(capsuleAmbientFrameDelayMs(compact))
            }
        }
    }

    return time
}

@Composable
internal fun CapsuleProceduralBackground(
    effect: CapsuleBackgroundEffect,
    modifier: Modifier = Modifier,
    colors: List<Color> = emptyList(),
    compact: Boolean = false,
    animated: Boolean = true,
    sharedAnimationTime: State<Long>? = null,
    liveVideoPalette: Boolean = false,
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val tertiary = MaterialTheme.colorScheme.tertiary
    // Do not tint near-black covers navy. A real black sleeve deserves a
    // near-black sky and a few distinctly brighter, softly twinkling stars.
    val blackArtwork = !liveVideoPalette && effect == CapsuleBackgroundEffect.CAPSULE_STAR &&
        colors.firstOrNull()?.let { c ->
            // The dominant/background colour decides whether this is a black
            // sleeve. Small bright artwork accents must not brighten the sky.
            c.red * 0.2126f + c.green * 0.7152f + c.blue * 0.0722f < 0.13f
        } == true
    val palette =
        remember(effect, colors, primary, secondary, tertiary, blackArtwork) {
            val artwork = listOf(
                colors.getOrElse(0) { primary },
                colors.getOrElse(1) { secondary },
                colors.getOrElse(2) { tertiary },
            )
            when (effect) {
                CapsuleBackgroundEffect.CAPSULE_STAR ->
                    if (blackArtwork) listOf(
                        Color(0xFF010101), Color(0xFF030303), Color(0xFF050505),
                    ) else artwork
                // The scene palette already represents actual cover pixels.
                // Further desaturation and mixing with artificial grey makes
                // red/green/white sleeves indistinguishable on the wallpaper.
                else -> artwork
            }
        }
    val motionEnabled = LocalCapsuleBackgroundMotionEnabled.current
    val needsClock = capsuleBackgroundNeedsClock(effect)
    val time =
        if (needsClock) {
            sharedAnimationTime
                ?: rememberCapsuleAnimationTime(
                    compact = compact,
                    running = animated && motionEnabled,
                )
        } else {
            null
        }

    val starFields = if (effect == CapsuleBackgroundEffect.CAPSULE_STAR) {
        remember(compact) { CapsuleStarFields(if (compact) 22 else 64) }
    } else null
    Box(modifier = modifier.drawWithCache {
        val staticBackground = if (!needsClock) CapsuleStaticBackground(effect, palette, size, compact) else null
        // These shaders depend on palette/geometry, never on animation time. Reuse them across
        // drift frames instead of allocating identical brushes and shaders at every clock tick.
        val baseBrush = when (effect) {
            CapsuleBackgroundEffect.COLOR_FLOW -> Brush.linearGradient(
                0f to deepColor(palette[0], 0.68f),
                0.52f to deepColor(palette[0], 0.80f),
                1f to deepColor(palette[0], 0.93f),
                start = Offset.Zero, end = Offset(size.width, size.height),
            )
            CapsuleBackgroundEffect.CAPSULE_STAR ->
                if (blackArtwork) Brush.verticalGradient(
                    0f to Color.Black,
                    0.5f to Color(0xFF010103),
                    1f to Color(0xFF020205),
                ) else Brush.verticalGradient(
                    0f to deepColor(lerp(palette[0], palette[1], 0.18f), 0.79f),
                    0.54f to deepColor(lerp(palette[0], palette[2], 0.45f), 0.87f),
                    1f to deepColor(lerp(palette[1], palette[2], 0.58f), 0.94f),
                )
            else -> null
        }
        val extent = max(size.width, size.height)
        val movingLights = when (effect) {
            CapsuleBackgroundEffect.COLOR_FLOW -> listOf(
                palette[1], palette[2], palette[0],
            ).mapIndexed { index, color ->
                CachedSoftLight(color, extent * (0.76f - index * 0.08f),
                    if (index == 0) 0.59f else 0.29f, if (compact) 0.34f else 1.1f)
            }
            CapsuleBackgroundEffect.NEBULA -> listOf(palette[1], palette[2], palette[0]).mapIndexed { index, color ->
                CachedSoftLight(color, extent * (0.74f + index * 0.07f),
                    if (compact) 0.30f else 0.45f, if (compact) 0.36f else 0.82f)
            }
            else -> emptyList()
        }
        val starInk = if (effect == CapsuleBackgroundEffect.CAPSULE_STAR) {
            if (blackArtwork) listOf(Color.White, Color(0xFFEBEBEB), Color(0xFFF5F5F5))
            else palette.map { lerp(Color.White, it, 0.15f) }
        } else emptyList()
        val nebulaSparks = if (effect == CapsuleBackgroundEffect.NEBULA) {
            List(if (compact) 5 else 12) { i ->
                NebulaSpark(
                    Offset(
                        deterministicFraction(i * 23 + 5) * size.width,
                        deterministicFraction(i * 41 + 7) * size.height,
                    ),
                    lerp(palette[i % palette.size], Color.White, 0.10f),
                    0.38f + i % 4 * 0.14f,
                )
            }
        } else emptyList()
        val nebulaBase = deepColor(lerp(palette[0], palette[1], 0.28f), 0.88f)
        val starBloom = if (effect == CapsuleBackgroundEffect.CAPSULE_STAR) {
            Brush.radialGradient(colors = listOf(
                palette[0].copy(alpha = if (compact) 0.09f else 0.13f),
                palette[1].copy(alpha = if (compact) 0.03f else 0.05f), Color.Transparent),
                center = Offset.Zero, radius = extent * if (compact) 1.14f else 0.7f)
        } else null
        val starSweep = if (effect == CapsuleBackgroundEffect.CAPSULE_STAR) {
            Brush.linearGradient(
                colors = listOf(Color.Transparent,
                    palette[2].copy(alpha = if (compact) 0.07f else 0.1f), Color.Transparent),
                start = Offset(-size.width * 0.12f, size.height * 0.92f),
                end = Offset(size.width * 1.12f, size.height * 0.08f),
            )
        } else null
        val vignette = if (needsClock) {
            val alpha = when (effect) {
                CapsuleBackgroundEffect.COLOR_FLOW -> if (compact) 0.14f else 0.26f
                CapsuleBackgroundEffect.CAPSULE_STAR -> if (compact) 0.16f else 0.28f
                else -> if (compact) 0.18f else 0.3f
            }
            Brush.radialGradient(
                colors = listOf(Color.Transparent, Color.Transparent, Color.Black.copy(alpha = alpha)),
                center = Offset(size.width * 0.5f, size.height * 0.46f),
                radius = max(size.width, size.height) * 0.72f,
            )
        } else null
        onDrawBehind {
            // Read the clock only in drawing; its ticks never invalidate the shader cache.
            val elapsedMs = time?.value ?: STATIC_BACKGROUND_TIME_MS
            when (effect) {
                CapsuleBackgroundEffect.MATTE_GRADIENT,
                CapsuleBackgroundEffect.TONAL_WASH,
                CapsuleBackgroundEffect.AMBIENT_GLOW,
                CapsuleBackgroundEffect.CAPSULE_GLOW -> requireNotNull(staticBackground).draw(this)
                CapsuleBackgroundEffect.COLOR_FLOW -> drawSoftColorFlow(
                    elapsedMs, movingLights, requireNotNull(baseBrush), requireNotNull(vignette),
                )
                CapsuleBackgroundEffect.CAPSULE_STAR -> drawCapsuleStarField(
                    palette, starInk, elapsedMs, compact, blackArtwork,
                    requireNotNull(starFields), requireNotNull(baseBrush),
                    requireNotNull(starSweep), requireNotNull(starBloom), requireNotNull(vignette),
                )
                CapsuleBackgroundEffect.NEBULA -> drawArtworkNebula(
                    elapsedMs, movingLights, requireNotNull(vignette), nebulaBase, nebulaSparks,
                )
            }
        }
    })
}

/** Dedicated neutral liquid-glass option. Every other compact style stays opaque. */
@Composable
internal fun CapsuleGlassSurface(
    colors: List<Color>,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    shape: Shape = RoundedCornerShape(24.dp),
    liveVideoPalette: Boolean = false,
) {
    // Audio glass remains neutral. Live VIDEO pigments only tint the original glass material.
    val videoTint = if (liveVideoPalette) colors.getOrElse(0) { Color.Transparent } else Color.Transparent

    /*
     * The liquid read comes from real backdrop refraction, not painted shine lines:
     * - less blur keeps the source legible enough to bend instead of turning into frosted glass;
     * - a narrow edge lens gives the material depth without folding recognisable artwork;
     * - static corner/edge light fields describe material thickness without any animation clock.
     *
     * Chromatic aberration and depthEffect stay disabled deliberately. They cost extra GPU work
     * and are not needed to make the mini-player feel liquid on a surface that can remain visible
     * for hours.
     */
    if (backdrop != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val localDensity = LocalDensity.current
        val blurRadiusPx =
            remember(localDensity) {
                with(localDensity) { 3.75.dp.toPx() }
            }
        val maxRefractionHeightPx =
            remember(localDensity) {
                with(localDensity) { 8.dp.toPx() }
            }
        val maxRefractionAmountPx =
            remember(localDensity) {
                with(localDensity) { 13.dp.toPx() }
            }

        val glassShape =
            remember(shape) {
                { shape }
            }
        val glassHighlight =
            remember {
                {
                    // Kyant's directional rim follows the rounded outline instead of painting a
                    // straight fake shine. Keep it restrained: it should appear when the material
                    // catches light, not read as a white border.
                    Highlight.Default.copy(
                        width = 0.6.dp,
                        blurRadius = 0.35.dp,
                        alpha = 0.62f,
                    )
                }
            }
        val glassEffects: BackdropEffectScope.() -> Unit =
            remember(
                blurRadiusPx,
                maxRefractionHeightPx,
                maxRefractionAmountPx,
            ) {
                {
                    /*
                     * SimpMusic's successful glass stack is lens-first: preserve enough source
                     * detail for refraction to read, enrich it a little, then bend the perimeter.
                     * A single colour-control pass is cheaper than stacking multiple colour filters.
                     */
                    colorControls(
                        brightness = 0.015f,
                        contrast = 1.04f,
                        saturation = 1.42f,
                    )
                    blur(blurRadiusPx)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        val shortSide = size.minDimension

                        /*
                         * Keep refraction in a narrow perimeter band. The previous 23% / 47%
                         * geometry was visually impressive on abstract backgrounds, but it bent
                         * recognisable artwork too far: circular artist cards became oval slices
                         * and square covers looked folded across the middle.
                         *
                         * Roughly 78% of the centre is now optically stable. Hard dp caps also stop
                         * the effect becoming disproportionately strong on taller layouts/tablets.
                         */
                        lens(
                            refractionHeight =
                                minOf(shortSide * 0.11f, maxRefractionHeightPx),
                            refractionAmount =
                                minOf(shortSide * 0.20f, maxRefractionAmountPx),
                            depthEffect = false,
                            chromaticAberration = false,
                        )
                    }
                }
            }
        val glassTint: DrawScope.() -> Unit =
            remember(videoTint) {
                {
                    // Less milk, more lens. The page underneath supplies the colour and movement.
                    drawRect(Color(0x2C101116))
                    if (videoTint.alpha > 0f) drawRect(videoTint.copy(alpha = 0.23f))
                }
            }

        Box(
            modifier =
                modifier
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = glassShape,
                        effects = glassEffects,
                        highlight = glassHighlight,
                        // Backdrop's default shadow allocates a separate offscreen layer and applies
                        // a 24dp BlurMaskFilter every draw. The mini-player already has depth from
                        // refraction + cached edge shading, so paying for that shadow is wasted GPU.
                        shadow = null,
                        onDrawSurface = glassTint,
                    )
                    .drawWithCache {
                        /*
                         * The library now owns the actual rim. These broad cached fields only give
                         * the material a little volume; there are deliberately no straight shine
                         * lines and no animation clock.
                         */
                        val upperLeftBloom =
                            Brush.radialGradient(
                                colors =
                                    listOf(
                                        Color.White.copy(alpha = 0.055f),
                                        Color.White.copy(alpha = 0.015f),
                                        Color.Transparent,
                                    ),
                                center = Offset(size.width * 0.07f, size.height * 0.02f),
                                radius = max(size.width, size.height) * 0.64f,
                            )
                        val edgeDepth =
                            Brush.verticalGradient(
                                0f to Color.White.copy(alpha = 0.018f),
                                0.2f to Color.Transparent,
                                0.7f to Color.Transparent,
                                1f to Color.Black.copy(alpha = 0.085f),
                            )

                        onDrawWithContent {
                            drawContent()
                            // Two cached fields are enough now that the library owns the real rim.
                            // This removes two full-surface blend passes from every glass redraw.
                            drawRect(edgeDepth)
                            drawRect(upperLeftBloom)
                        }
                    },
        )
        return
    }

    /*
     * Compatibility/fallback path keeps the same hierarchy without pretending to refract a layer.
     * There are intentionally no painted highlight lines here either.
     */
    Box(
        modifier =
            modifier.drawWithCache {
                val body =
                    Brush.linearGradient(
                        colors =
                            listOf(
                                lerp(Color(0xE61A1B20), videoTint.copy(alpha = 0.90f), if (liveVideoPalette) 0.30f else 0f),
                                lerp(Color(0xD9121318), videoTint.copy(alpha = 0.85f), if (liveVideoPalette) 0.18f else 0f),
                                Color(0xE00B0C10),
                            ),
                        start = Offset.Zero,
                        end = Offset(size.width, size.height),
                    )
                val upperLeftBloom =
                    Brush.radialGradient(
                        colors =
                            listOf(
                                Color.White.copy(alpha = 0.085f),
                                Color.White.copy(alpha = 0.022f),
                                Color.Transparent,
                            ),
                        center = Offset(size.width * 0.1f, size.height * 0.03f),
                        radius = max(size.width, size.height) * 0.65f,
                    )
                val edgeDepth =
                    Brush.verticalGradient(
                        0f to Color.White.copy(alpha = 0.025f),
                        0.2f to Color.Transparent,
                        0.72f to Color.Transparent,
                        1f to Color.Black.copy(alpha = 0.12f),
                    )

                onDrawBehind {
                    drawRect(body)
                    drawRect(edgeDepth)
                    drawRect(upperLeftBloom)
                }
            },
    )
}

/** Reduce saturation and cap brightness before a cover colour reaches UI. */
internal fun capsuleMutedArtworkColor(color: Color): Color {
    val luminance =
        color.red * 0.2126f +
            color.green * 0.7152f +
            color.blue * 0.0722f
    val gray = Color(luminance, luminance, luminance, color.alpha)
    val desaturated = lerp(color, gray, 0.3f)
    val softened = lerp(desaturated, Color(0xFFE5E0E8), 0.08f)
    val maximum = max(softened.red, max(softened.green, softened.blue))
    if (maximum <= 0.74f) return softened

    val scale = 0.74f / maximum
    return Color(
        red = softened.red * scale,
        green = softened.green * scale,
        blue = softened.blue * scale,
        alpha = softened.alpha,
    )
}

internal fun capsuleSurfaceOutline(
    colors: List<Color>,
    glass: Boolean = false,
): Color {
    if (glass) {
        return Color.White.copy(alpha = 0.14f)
    }

    val accent =
        capsuleMutedArtworkColor(
            colors.firstOrNull() ?: Color(0xFF6F7180),
        )
    return lerp(Color(0xFF353640), deepColor(accent, 0.48f), 0.24f)
}

internal fun capsuleDockIndicatorColor(
    colors: List<Color>,
    glass: Boolean = false,
): Color {
    if (glass) {
        return Color(0xFFE4E2E8).copy(alpha = 0.88f)
    }

    val accent =
        capsuleMutedArtworkColor(
            colors.firstOrNull() ?: Color(0xFFAAA7B3),
        )
    return lerp(Color(0xFFE4E2E8), accent, 0.18f)
}

private fun deepColor(
    color: Color,
    amount: Float,
): Color = lerp(color, Color(0xFF030303), amount.coerceIn(0f, 1f))

/** Same light profile and geometry as drawSoftLight. Translate a cached shader
 * instead of constructing three radial gradients and color-stop arrays per frame. */
internal class CachedSoftLight(color: Color, radius: Float, opacity: Float, private val verticalScale: Float) {
    private val radius = radius.coerceAtLeast(1f)
    private val brush = Brush.radialGradient(
        0f to color.copy(alpha = opacity), 0.34f to color.copy(alpha = opacity * 0.6f),
        0.7f to color.copy(alpha = opacity * 0.16f), 1f to Color.Transparent,
        center = Offset.Zero, radius = this.radius)

    fun draw(scope: DrawScope, center: Offset) = with(scope) {
        translate(center.x, center.y) {
            scale(scaleX = 1f, scaleY = verticalScale, pivot = Offset.Zero) {
                drawCircle(brush = brush, radius = radius, center = Offset.Zero)
            }
        }
    }
}

/** Diffuse elliptical light; no blur bitmap, texture uploads or per-frame palette extraction. */








private fun DrawScope.drawSoftColorFlow(
    elapsedMs: Long,
    lights: List<CachedSoftLight>,
    baseBrush: Brush,
    vignette: Brush,
) {
    val angle = capsuleBackgroundAngle(elapsedMs) * 1.55
    drawRect(baseBrush)
    lights.forEachIndexed { index, light ->
        val center = when (index) {
            0 -> Offset(size.width * (0.18f + 0.22f * waveSin(angle)),
                size.height * (0.18f + 0.14f * waveCos(angle * 0.72)))
            1 -> Offset(size.width * (0.80f + 0.17f * waveCos(angle * 0.62)),
                size.height * (0.48f + 0.16f * waveSin(angle * 0.66)))
            else -> Offset(size.width * (0.48f + 0.22f * waveSin(angle * 0.48 + 2.2)),
                size.height * (0.76f + 0.16f * waveCos(angle * 0.52 + 1.4)))
        }
        light.draw(this, center)
    }
    drawRect(vignette)
}

private fun DrawScope.drawCapsuleStarField(
    palette: List<Color>,
    starInk: List<Color>,
    elapsedMs: Long,
    compact: Boolean,
    blackArtwork: Boolean,
    fields: CapsuleStarFields,
    baseBrush: Brush,
    sweepBrush: Brush,
    bloomBrush: Brush,
    vignette: Brush,
) {
    drawRect(baseBrush)

    val angle = capsuleBackgroundAngle(elapsedMs)
    val center = Offset(size.width * (0.44f + 0.1f * waveSin(angle * 0.34f)),
        size.height * (0.38f + 0.08f * waveCos(angle * 0.3f)))
    val bounds = size
    translate(center.x, center.y) {
        drawRect(bloomBrush, topLeft = Offset(-center.x, -center.y), size = bounds)
    }
    drawRect(sweepBrush)

    val blend = constellationBlend(elapsedMs)
    fields.update(blend.generation)
    drawConstellation(fields.current, palette, starInk, elapsedMs, compact, blackArtwork,
        1f - blend.nextAlpha)
    if (blend.nextAlpha > 0f) {
        drawConstellation(fields.next, palette, starInk, elapsedMs, compact, blackArtwork,
            blend.nextAlpha)
    }
    drawRect(vignette)
}

private class CapsuleStarFields(private val count: Int) {
    private var generation = Long.MIN_VALUE
    var current: List<CapsuleStar> = emptyList()
        private set
    var next: List<CapsuleStar> = emptyList()
        private set

    fun update(value: Long) {
        if (value == generation) return
        current = if (value == generation + 1L && next.isNotEmpty()) next else capsuleConstellation(value, count)
        next = capsuleConstellation(value + 1L, count)
        generation = value
    }
}

private fun DrawScope.drawConstellation(
    stars: List<CapsuleStar>,
    palette: List<Color>,
    starInk: List<Color>,
    elapsedMs: Long,
    compact: Boolean,
    blackArtwork: Boolean,
    opacity: Float,
) {
    if (opacity <= 0f) return
    val angle = capsuleBackgroundAngle(elapsedMs)
    val inset = 8f * density
    val widthInside = (size.width - 2f * inset).coerceAtLeast(1f)
    val heightInside = (size.height - 2f * inset).coerceAtLeast(1f)
    val driftScale = if (compact) 1.1f * density else 3.2f * density
    val highlightStroke = 0.45f * density
    stars.forEachIndexed { index, star ->
        val depth = star.depth
        val drift = (depth - 0.32f) * driftScale
        // The angle is shared across all stars in this frame; do not recompute it or
        // allocate a Pair for every star on every wallpaper redraw.
        val x = inset + star.x * widthInside + capsuleStarDriftX(star, angle) * drift
        val y = inset + star.y * heightInside + capsuleStarDriftY(star, angle) * drift
        val pulse = (waveSin(angle * (0.18f + depth * 0.24f) + star.phase) + 1f) / 2f
        val alpha = (if (blackArtwork) {
            0.24f + depth * 0.39f + pulse * 0.15f
        } else {
            0.14f + depth * 0.24f + pulse * 0.09f
        }).coerceAtMost(if (blackArtwork) 0.87f else 0.6f) * opacity
        // Real, softly twinkling pinpoints only. No crosshair sparkles.
        val patternStar = depth >= 0.93f
        val radius = (if (patternStar) {
            if (blackArtwork) 1.12f else 0.88f
        } else {
            if (blackArtwork) 0.48f + depth * 0.44f else 0.38f + depth * 0.34f
        }) * density
        val starColor = starInk[index % starInk.size]
        if (blackArtwork && patternStar) {
            drawCircle(
                color = starColor.copy(alpha = alpha * 0.16f),
                radius = radius * 2.6f,
                center = Offset(x, y),
            )
        }
        drawCircle(
            color = starColor.copy(alpha = if (patternStar) (alpha * 1.28f).coerceAtMost(0.95f) else alpha),
            radius = radius,
            center = Offset(x, y),
        )
    }

}

private data class NebulaSpark(val center: Offset, val color: Color, val radius: Float)

private fun DrawScope.drawArtworkNebula(
    elapsedMs: Long,
    lights: List<CachedSoftLight>,
    vignette: Brush,
    baseColor: Color,
    sparks: List<NebulaSpark>,
) {
    val angle = capsuleBackgroundAngle(elapsedMs) * 0.42
    drawRect(baseColor)
    lights.forEachIndexed { index, light ->
        val center = when (index) {
            0 -> Offset(size.width * (0.16f + 0.07f * waveCos(angle * 0.36)),
                size.height * (0.24f + 0.07f * waveSin(angle * 0.32)))
            1 -> Offset(size.width * (0.84f + 0.08f * waveSin(angle * 0.3 + 1.8)),
                size.height * (0.5f + 0.09f * waveCos(angle * 0.28 + 1.2)))
            else -> Offset(size.width * (0.48f + 0.08f * waveCos(angle * 0.24 + 3.1)),
                size.height * (0.68f + 0.06f * waveSin(angle * 0.26 + 2.4)))
        }
        light.draw(this, center)
    }
    sparks.forEachIndexed { index, spark ->
        val twinkle = 0.08f + 0.09f * ((waveSin(angle * 0.44 + index * 0.91) + 1f) / 2f)
        drawCircle(
            color = spark.color.copy(alpha = twinkle),
            radius = spark.radius * density,
            center = spark.center,
        )
    }
    drawRect(vignette)
}



private fun wrapCoordinate(
    value: Float,
    maximum: Float,
): Float {
    if (maximum <= 0f) return 0f
    val wrapped = value % maximum
    return if (wrapped < 0f) wrapped + maximum else wrapped
}

private fun deterministicFraction(seed: Int): Float =
    (abs(sin(seed * 12.9898)) * 43_758.5453).toFloat() % 1f

// Evaluate long-running waves in double precision, then convert only coordinates.
private fun waveSin(value: Double): Float = sin(value).toFloat()
private fun waveCos(value: Double): Float = cos(value).toFloat()

/** Artwork light above a dark base, with a softer rim glow around the cover. */
