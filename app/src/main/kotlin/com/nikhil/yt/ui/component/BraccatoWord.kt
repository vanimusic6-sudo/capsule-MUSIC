/*
 * Metrolist Project (C) 2026 — GPL-3.0, see upstream git history.
 * Adapted from https://github.com/MetrolistGroup/Metrolist/blob/main/shared/src/commonMain/kotlin/com/metrolist/shared/ui/components/lyrics/words/Braccato.kt
 * Original Braccato: Copyright (c) 2025 Better Lyrics (MIT).
 * See assets/braccato-license.txt. Capsule: shared position clock,
 * cached mask, bounded wobble, no independent frame loop.
 */
package com.nikhil.yt.ui.component

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.structuralEqualityPolicy
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit

private val BraccatoEase = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)
private val BraccatoEaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)

internal fun braccatoSwipe(elapsedMs: Long, durationMs: Long): Float {
    val duration = durationMs.coerceAtLeast(1L).toFloat()
    // Start 10% early, end at the timestamp. Soft edge reaches exactly
    // the completed glyph at endTime instead of jumping at a line boundary.
    val time = ((elapsedMs.toFloat() + duration * 0.1f) / (duration * 1.1f)).coerceIn(0f, 1f)
    return -0.1f + 1.2f * time
}

internal fun braccatoWobble(elapsedMs: Long): Float {
    if (elapsedMs <= 0L || elapsedMs >= 1000L) return 0f
    val p = BraccatoEase.transform(elapsedMs / 1000f)
    return when {
        p < 0.125f -> p / 0.125f
        p < 0.75f -> 1f - BraccatoEaseInOut.transform((p - 0.125f) / 0.625f)
        else -> 0f
    }.coerceIn(0f, 1f)
}

@Composable
internal fun BraccatoWord(
    text: String,
    startTime: Long,
    endTime: Long,
    playbackPosition: State<Long>,
    isRtl: Boolean,
    fontSize: TextUnit,
    textColor: Color,
    isBackground: Boolean,
    activeLine: Boolean,
    motionEnabled: Boolean,
    passedLine: Boolean,
) {
    val effectiveSize = if (isBackground) fontSize * 0.82f else fontSize
    val fontPx = with(LocalDensity.current) { effectiveSize.toPx() }
    val duration = (endTime - startTime).coerceAtLeast(1L)
    val swipeState = remember(playbackPosition, startTime, endTime, duration, activeLine, passedLine) {
        derivedStateOf(structuralEqualityPolicy()) {
            if (!activeLine && !passedLine) -0.1f
            else if (playbackPosition.value >= endTime) 1.1f
            else braccatoSwipe(playbackPosition.value - startTime, duration).coerceIn(-0.1f, 1.1f)
        }
    }
    val wobbleState = remember(playbackPosition, startTime, motionEnabled) {
        derivedStateOf(structuralEqualityPolicy()) {
            if (motionEnabled) braccatoWobble(playbackPosition.value - startTime) else 0f
        }
    }
    // Only the words with a moving fill need two glyph layers and DstIn.
    // derivedStateOf prevents recomposition on every clock tick: each word
    // changes its paint mode only at the two boundaries (also handles seek).
    val paintMode = remember(swipeState) {
        derivedStateOf(structuralEqualityPolicy()) {
            when {
                swipeState.value <= -0.1f -> 0
                swipeState.value >= 1.1f -> 2
                else -> 1
            }
        }
    }.value
    Box(Modifier.graphicsLayer {
        val wobble = if (motionEnabled) wobbleState.value else 0f
        scaleX = 1f + 0.025f * wobble
        translationX = (if (isRtl) -1f else 1f) * 0.05f * fontPx * wobble
        translationY = -0.025f * fontPx * wobble
        transformOrigin = TransformOrigin.Center
        clip = false
    }) {
        Text(text = text, fontSize = effectiveSize, fontWeight = FontWeight.Bold,
            color = textColor.copy(alpha = when {
                paintMode == 2 -> if (isBackground) 0.95f else 1f
                isBackground -> 0.64f
                else -> 0.79f
            }))
        if (paintMode == 1) {
            Text(
                text = text, fontSize = effectiveSize, fontWeight = FontWeight.Bold,
                color = textColor,
                modifier = Modifier.clearAndSetSemantics {}.graphicsLayer {
                    alpha = if (isBackground) (0.95f - 0.64f) / (1f - 0.64f) else 1f
                    compositingStrategy = CompositingStrategy.Offscreen
                }.drawWithCache {
                    val edge = (size.width * 0.10f).coerceAtLeast(1f)
                    val mask = Brush.horizontalGradient(
                        colors = if (isRtl) listOf(Color.Transparent, Color.Black)
                            else listOf(Color.Black, Color.Transparent),
                        startX = -edge, endX = edge,
                    )
                    onDrawWithContent {
                        val swipe = swipeState.value
                        if (swipe >= 1.1f) {
                            drawContent()
                        } else if (swipe > -0.1f) {
                            drawContent()
                            val shift = size.width * (if (isRtl) 1f - swipe else swipe)
                            translate(left = shift) {
                                drawRect(brush = mask, topLeft = Offset(-shift, 0f),
                                    size = size, blendMode = BlendMode.DstIn)
                            }
                        }
                    }
                },
            )
        }
    }
}
