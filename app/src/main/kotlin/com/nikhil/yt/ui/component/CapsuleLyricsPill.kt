/* Capsule MUSIC — original More acrylic texture on a transparent action. GPL-3.0. */
package com.nikhil.yt.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.nikhil.yt.ui.player.CapsuleLightPanelShape
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Shared More grain; only the optional surface highlight moves. Never dim the
 * label with a loading-placeholder shimmer. The layer is clipped to its own
 * contour, with no screen scrim, solid grey fill or offscreen blur.
 */
@Composable
internal fun CapsuleLyricsPill(
    label: String,
    ink: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shimmer: Boolean = false,
    acrylic: Boolean = false,
    selected: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed = interaction.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed.value && enabled) 0.965f else 1f,
        animationSpec = spring(dampingRatio = 0.92f, stiffness = 450f),
        label = "lyricsPillPress",
    )
    val phase = remember { Animatable(-1f) }
    LaunchedEffect(shimmer, enabled) {
        phase.snapTo(-1f)
        if (shimmer && enabled) {
            while (isActive) {
                phase.animateTo(2f, tween(1800, easing = LinearEasing))
                delay(1000)
                phase.snapTo(-1f)
            }
        }
    }
    val shape = if (acrylic) RoundedCornerShape(26.dp) else CapsuleLightPanelShape
    Box(
        modifier = modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clip(shape)
            .drawWithCache {
                val bandWidth = size.width * 0.70f
                val highlight = Brush.linearGradient(
                    colors = listOf(Color.Transparent, ink.copy(alpha = 0.20f), Color.Transparent),
                    start = Offset(-bandWidth, size.height),
                    end = Offset(bandWidth, 0f),
                )
                onDrawBehind {
                    val tint = when {
                        pressed.value -> 0.15f
                        selected -> 0.13f
                        acrylic -> 0.035f
                        else -> 0.055f
                    }
                    drawRect(ink.copy(alpha = tint))
                    if (acrylic) drawRect(capsuleMenuGrain)
                    if (shimmer && enabled) {
                        val shift = phase.value * size.width
                        translate(left = shift) {
                            drawRect(highlight, topLeft = Offset(-shift, 0f), size = size)
                        }
                    }
                }
            }
            .clickable(enabled = enabled, interactionSource = interaction, indication = null,
                role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = if (acrylic) 22.dp else 10.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = ink.copy(alpha = if (!enabled) 0.38f else if (selected || acrylic) 1f else 0.90f),
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
