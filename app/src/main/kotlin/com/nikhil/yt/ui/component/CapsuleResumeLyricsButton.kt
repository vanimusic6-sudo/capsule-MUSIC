/* Capsule MUSIC — original More acrylic, restored for the resume action only. GPL-3.0 */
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

// From More's c23cdfc material: exactly its theme surface and 22% transparency.
// The menu itself is intentionally not touched.
internal const val LyricsResumeMoreOpacity = 0.78f

@Composable
internal fun CapsuleResumeLyricsButton(label: String, running: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val base = capsuleMenuOpaqueSurface(scheme.surface, scheme.surface, scheme.surfaceContainerHigh)
        .copy(alpha = LyricsResumeMoreOpacity)
    val ink = scheme.onSurface
    val accent = scheme.primary
    val source = remember { MutableInteractionSource() }
    val pressed = source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed.value) 0.97f else 1f,
        spring(dampingRatio = 0.94f, stiffness = 480f), label = "resumeLyricsPress")
    val shine = remember { Animatable(-1f) }
    LaunchedEffect(running) {
        shine.snapTo(-1f)
        if (running) while (isActive) {
            shine.animateTo(2f, tween(1800, easing = LinearEasing))
            delay(1100)
            shine.snapTo(-1f)
        }
    }
    Box(
        Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clip(RoundedCornerShape(26.dp))
            .drawWithCache {
                val wash = Brush.verticalGradient(0f to accent.copy(alpha = 0.035f),
                    0.62f to accent.copy(alpha = 0.012f), 1f to Color.Transparent)
                val sheen = Brush.linearGradient(
                    listOf(Color.Transparent, accent.copy(alpha = 0.11f), Color.Transparent),
                    start = Offset(-size.width * 0.30f, size.height),
                    end = Offset(size.width * 0.30f, 0f),
                )
                onDrawBehind {
                    drawRect(base)
                    drawRect(wash)
                    if (pressed.value) drawRect(ink.copy(alpha = 0.065f))
                    if (running) {
                        val shift = shine.value * size.width
                        translate(left = shift) {
                            drawRect(sheen, topLeft = Offset(-shift, 0f), size = size)
                        }
                    }
                }
            }
            .clickable(interactionSource = source, indication = null, role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 22.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = ink, style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium)
    }
}
