/* Capsule MUSIC — compact read-only lyrics and its shared fullscreen backdrop. GPL-3.0. */
package com.nikhil.yt.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import com.nikhil.yt.ui.motion.CapsuleStandardEasing
import kotlinx.coroutines.flow.collect
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.nikhil.yt.R
import com.nikhil.yt.ui.component.Lyrics

/**
 * The transition aperture may temporarily freeze its own painted colors for
 * geometric continuity. Once it settles, compact and fullscreen Lyrics consume
 * the exact same already-animated palette as the ordinary player.
 *
 * No second extraction, stale-track holder, delayed grey timer or 1400ms tween.
 */
internal fun capsuleLyricsSharedColors(
    frozenDuringOpening: List<Color>?,
    playerColors: List<Color>,
): List<Color> =
    frozenDuringOpening?.takeIf { it.size >= 3 }
        ?: playerColors.takeIf { it.size >= 3 }
        ?: List(3) { Color(0xFF1A1B21) }

/** One cheap threshold, evaluated only when scrolling crosses the gate. */
internal fun capsuleShouldPrefetchInlineLyrics(scrollPx: Int, viewportPx: Float): Boolean =
    viewportPx.isFinite() && viewportPx > 0f && scrollPx > viewportPx * 0.025f

/**
 * The Immersion cover is a photographic crop with its own sampled 2D field.
 * The regular player's album-palette source can be neutral while this image
 * already paints a richly coloured floor. Derive the compact card from the
 * very same prepared lower edge rather than an unrelated album guess.
 *
 * This is O(1) and allocates no bitmaps or independent image requests.
 */
internal fun capsuleInlineLyricsSceneColors(
    playerColors: List<Color>,
    immersiveTone: ImmersiveArtworkTone?,
): List<Color> {
    val tone = immersiveTone?.takeIf { it.ready } ?: return playerColors
    val field = tone.colorField ?: return listOf(tone.edge, tone.edge, tone.edge)
    if (field.width <= 0 || field.height <= 0)
        return listOf(tone.edge, tone.edge, tone.edge)
    // The Immersion page blurs a 2D field and darkens its lower edge.
    // Three VERTICAL points at the centre gave lyrics an unrelated opaque
    // rectangle. Sample one lower-page latitude ACROSS the same artwork.
    // Only three cached cell reads, no bitmap or second image request.
    val row = (field.height * 0.64f).toInt().coerceIn(0, field.height - 1)
    return listOf(
        field.cell((field.width * 0.12f).toInt(), row),
        field.cell(field.width / 2, row),
        field.cell((field.width * 0.88f).toInt(), row),
    )
}

/**
 * Keep a stable cover-based luminance from top to bottom.
 * The card and its expanded counterpart paint these exact same stops.
 */
internal fun capsuleInlineLyricsStops(colors: List<Color>): List<Color> {
    val ink = Color(0xFF15161B)
    val upper = colors.getOrNull(0) ?: Color(0xFF1A1B21)
    val lower = colors.getOrNull(1) ?: upper
    val tail = colors.getOrNull(2) ?: lower
    // Keep the real Immersion hue, but protect legibility on near-white,
    // pale-yellow and other very bright covers. Avoid dimming the *bottom*
    // much more than the top: that produces a visible artificial dark band.
    val brightCover = listOf(upper, lower, tail).any { color ->
        maxOf(color.red, color.green, color.blue) > 0.86f
    }
    val rawStops = if (brightCover) {
        listOf(
            lerp(ink, upper, 0.46f),
            lerp(ink, lower, 0.43f),
            lerp(ink, tail, 0.41f),
        )
    } else {
        // Keep the same hue through the whole card; the former tail factor
        // of 0.34 made even a colourful Immersion cover turn nearly black.
        listOf(
            lerp(ink, upper, 0.55f),
            lerp(ink, lower, 0.50f),
            lerp(ink, tail, 0.45f),
        )
    }

    // A bright album paired with dark accent samples used to produce an
    // unrelated near-black band as the compact card scrolled into view.
    // Limit only an excessive luminance drop, keeping the original shades
    // untouched for dark covers and naturally balanced artwork palettes.
    val minimumLuminance = rawStops.first().luminance() * 0.65f
    return rawStops.mapIndexed { index, stop ->
        if (index == 0 || stop.luminance() >= minimumLuminance) stop
        else {
            var lo = 0f
            var hi = 1f
            repeat(8) {
                val t = (lo + hi) / 2f
                if (lerp(stop, rawStops.first(), t).luminance() < minimumLuminance) lo = t else hi = t
            }
            lerp(stop, rawStops.first(), hi)
        }
    }
}

/**
 * The bottom scanline of the photo-to-floor bitmap is the pixel row actually
 * visible at the end of Immersion's page. This is the only seam-safe source:
 * album palette samples from a different latitude cannot match a blurred
 * and already-darkened background. No new bitmap is allocated or decoded.
 */
internal fun capsuleInlineLyricsPreparedSeamColors(
    prepared: ImmersivePreparedScene?,
    mediaId: String,
): List<Color>? {
    val scene = prepared?.takeIf { it.frame.mediaId == mediaId } ?: return null
    val source = scene.bitmap.asAndroidBitmap()
    if (source.width <= 0 || source.height <= 0) return null
    val y = source.height - 1
    return listOf(
        Color(source.getPixel(0, y)),
        Color(source.getPixel(source.width / 2, y)),
        Color(source.getPixel(source.width - 1, y)),
    )
}

/**
 * Lower boundary of the very same Nov-13 Canvas VIDEO light shader. The
 * stage's final row corresponds to source Y=0.80 and mix amount=0.12; do not
 * use album-colour samples under a moving native Canvas frame.
 * Three cheap cell reads; no bitmap readback, network request or timer.
 */
internal fun capsuleCanvasLyricsSeamColors(field: CapsuleColorField): List<Color> {
    val row = (field.height * 0.80f).toInt().coerceIn(0, field.height - 1)
    val base = Color(0.050f, 0.054f, 0.061f)
    return listOf(0.12f, 0.5f, 0.88f).map { x ->
        val column = (field.width * x).toInt().coerceIn(0, field.width - 1)
        lerp(base, field.cell(column, row), 0.12f)
    }
}

/** Share Immersion's horizontal page continuation across the gap and card. */
internal fun capsuleInlineLyricsImmersiveStops(colors: List<Color>): List<Color> {
    // Paint exactly the same seam colours. The scrollable parent gradually
    // darkens BELOW the seam; dimming these upfront recreated the hard line.
    return colors.takeIf { it.size >= 3 }?.take(3)
        ?: List(3) { Color(0xFF202027) }
}

/** A separate, softly illuminated card on top of the *same* immersive photo.
 *  These are translucent tints, not an independently invented wallpaper. */
internal fun capsuleInlineLyricsImmersivePanelStops(colors: List<Color>): List<Color> {
    val source = colors.getOrNull(1) ?: Color(0xFF262225)
    val ink = Color(0xFF14151A)
    val brightest = maxOf(source.red, source.green, source.blue)
    // The card sits OVER the live photo reflection. Semi-transparent reds
    // add to the already red photo and produce an opaque saturated rectangle.
    // Work in the DARK scene-light range instead, with nearly opaque paper.
    // Preserve hue (especially warm red vs purple) but not raw cover brightness.
    val strength = if (brightest > 0.65f) 0.20f else 0.30f
    val base = lerp(ink, source, strength)
    val lift = if (brightest > 0.65f) 0.016f else 0.028f
    val top = lerp(base, Color.White, lift)
    val bottom = lerp(base, Color.White, lift * 0.55f)
    return listOf(top.copy(alpha = 0.985f), bottom.copy(alpha = 0.99f))
}

/**
 * Exactly one opaque, inexpensive gradient for compact AND full lyrics.
 * Do not render MiniPlayerSurface behind it: its glass/nebula layers were
 * completely covered by this opaque brush, wasting draw/GPU work.
 * Remember the brush across progress ticks and the page reveal.
 */
/** Only an ink veil overlays the shared prepared bitmap in full Lyrics. */
internal const val FULLSCREEN_LYRICS_VEIL_TOP = 0.12f
internal const val FULLSCREEN_LYRICS_VEIL_BOTTOM = 0.28f

@Composable
internal fun CapsuleInlineLyricsBackdrop(
    colors: List<Color>,
    modifier: Modifier = Modifier,
    immersive: Boolean = false,
    immersiveBitmap: ImageBitmap? = null,
    fullscreenImmersion: Boolean = false,
) {
    // The regular player already animates its shared artworkScene.colors.
    // Re-animating the same RGB values here for 1400ms made Lyrics lag behind
    // the player and left a gray/old gradient after a series of rapid skips.
    // Use those SAME prepared/animated colors, at the SAME frame, with one
    // inexpensive draw-cache brush and no independent timing coroutine.
    // Do not discard a prepared matte on a track change. Only the newest
    // fully prepared image can replace it. Sequential collection lets a
    // running blend settle instead of snapping back on rapid track skips.
    // A prepared matte is the initial destination, not a new track transition.
    // Reopening the same song must not fade from a second, differently coloured
    // fallback while the player-to-lyrics optical mask is already running.
    val retainedMatte = remember(immersive, fullscreenImmersion) {
        mutableStateOf(immersiveBitmap.takeIf { immersive && fullscreenImmersion })
    }
    val incomingMatte = remember(immersive, fullscreenImmersion) { mutableStateOf<ImageBitmap?>(null) }
    val matteBlend = remember(immersive, fullscreenImmersion) { Animatable(1f) }
    val latestMatte = rememberUpdatedState(immersiveBitmap)
    LaunchedEffect(immersive, fullscreenImmersion) {
        if (!immersive || !fullscreenImmersion) {
            retainedMatte.value = null
            incomingMatte.value = null
            return@LaunchedEffect
        }
        snapshotFlow { latestMatte.value }.collect { next ->
            if (next != null && next !== retainedMatte.value) {
                matteBlend.snapTo(0f)
                incomingMatte.value = next
                matteBlend.animateTo(1f, tween(560, easing = CapsuleStandardEasing))
                retainedMatte.value = next
                incomingMatte.value = null
            }
        }
    }
    val stops = remember(colors, immersive) {
        if (immersive) capsuleInlineLyricsImmersiveStops(colors)
        else capsuleInlineLyricsStops(colors)
    }
    val panelStops = remember(colors, immersive, fullscreenImmersion) {
        if (immersive && !fullscreenImmersion)
            capsuleInlineLyricsImmersivePanelStops(colors) else emptyList()
    }
    Box(modifier.drawWithCache {
        // On a genuinely missing matte, use a muted palette with the same
        // dark paper policy. A saturated/near-white seam is not a whole-page
        // background and used to flash before the prepared matte appeared.
        val fallback = if (fullscreenImmersion) {
            Brush.horizontalGradient(capsuleInlineLyricsStops(colors))
        } else if (immersive) Brush.horizontalGradient(stops)
            else Brush.verticalGradient(capsuleInlineLyricsStops(colors))
        val panel = if (immersive && !fullscreenImmersion)
            Brush.verticalGradient(panelStops) else null
        val inkVeil = if (fullscreenImmersion) Brush.verticalGradient(
            0f to Color.Black.copy(alpha = FULLSCREEN_LYRICS_VEIL_TOP),
            0.35f to Color.Black.copy(alpha = 0.15f),
            0.70f to Color.Black.copy(alpha = 0.22f),
            1f to Color.Black.copy(alpha = FULLSCREEN_LYRICS_VEIL_BOTTOM),
        ) else null
        onDrawBehind {
            if (immersive && fullscreenImmersion) {
                val dst = IntSize(size.width.roundToInt().coerceAtLeast(1),
                    size.height.roundToInt().coerceAtLeast(1))
                val previous = retainedMatte.value
                val incoming = incomingMatte.value
                if (previous == null) drawRect(fallback)
                else drawImage(image = previous, dstSize = dst)
                if (incoming != null) {
                    drawImage(image = incoming, alpha = matteBlend.value, dstSize = dst)
                }
                inkVeil?.let { drawRect(it) }
            } else if (immersive && immersiveBitmap != null) {
                // Inline lyrics reveal the same lower photo crop as the
                // compact panel. Its prepared blur is reused: no extra decode.
                val slice = (immersiveBitmap.height * 0.52f).roundToInt()
                    .coerceIn(1, immersiveBitmap.height)
                withTransform({
                    scale(scaleX = 1f, scaleY = -1f,
                        pivot = Offset(size.width / 2f, size.height / 2f))
                }) {
                    drawImage(
                        image = immersiveBitmap,
                        srcOffset = IntOffset(0, immersiveBitmap.height - slice),
                        srcSize = IntSize(immersiveBitmap.width, slice),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(
                            size.width.roundToInt().coerceAtLeast(1),
                            size.height.roundToInt().coerceAtLeast(1),
                        ),
                    )
                }
                // Only compact cards use dense tonal paper. The full page
                // uses its unreflected matte and ink veil above.
                panel?.let { drawRect(it) }
            } else {
                drawRect(fallback)
                inkVeil?.let { drawRect(it) }
            }
        }
    })
}

@Composable
internal fun CapsuleInlineLyricsCard(
    colors: List<Color>,
    visible: Boolean,
    immersive: Boolean = false,
    sliderPosition: Long?,
    onFullScreen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .padding(horizontal = 16.dp, vertical = 16.dp)
            .clip(RoundedCornerShape(28.dp))
            .then(if (immersive) Modifier.border(
                1.dp, Color.White.copy(alpha = 0.13f), RoundedCornerShape(28.dp),
            ) else Modifier),
    ) {
        if (immersive) {
            // Restore the distinct rounded lyrics card. The reflected photo
            // stays behind it; the panel adds only a translucent tonal lift.
            val panelColors = remember(colors) { capsuleInlineLyricsImmersivePanelStops(colors) }
            Box(Modifier.matchParentSize().drawWithCache {
                val brush = Brush.verticalGradient(panelColors)
                onDrawBehind { drawRect(brush) }
            })
        } else {
            CapsuleInlineLyricsBackdrop(
                colors = colors,
                modifier = Modifier.matchParentSize(),
            )
        }
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            Column(
                Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 16.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.capsule_inline_lyrics_heading),
                        color = LocalContentColor.current,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 20.sp,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    FilledTonalButton(onClick = onFullScreen) {
                        Text(
                            stringResource(R.string.capsule_inline_lyrics_expand),
                            color = LocalContentColor.current,
                            fontSize = 13.sp,
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth().weight(1f)) {
                    if (visible) {
                        // Keep the original synced text read-only. There is no
                        // transitional "scroll down" hint to flash on open.
                        Lyrics(
                            sliderPositionProvider = { sliderPosition },
                            isVisible = true,
                            modifier = Modifier.fillMaxSize(),
                            allowUserInteraction = false,
                            inkColor = Color.White,
                        )
                    }
                }
            }
        }
    }
}
