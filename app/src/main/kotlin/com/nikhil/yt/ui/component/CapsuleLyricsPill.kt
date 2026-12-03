/* Capsule MUSIC — transparent lyrics action using the shared Capsule shape. GPL-3.0 */
package com.nikhil.yt.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.nikhil.yt.ui.player.CapsuleLightPanelShape
import com.valentinilk.shimmer.shimmer

@Composable
internal fun CapsuleLyricsPill(
    label: String,
    ink: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    shimmer: Boolean = false,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed = interaction.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed.value && enabled) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.92f, stiffness = 350f),
        label = "lyricsPillPress",
    )
    Box(
        modifier = modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clip(CapsuleLightPanelShape)
            .border(1.dp, ink.copy(alpha = 0.16f), CapsuleLightPanelShape)
            .clickable(enabled = enabled, interactionSource = interaction, indication = null,
                role = Role.Button, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = ink.copy(alpha = if (enabled) 0.94f else 0.35f),
            style = MaterialTheme.typography.labelLarge,
            modifier = if (shimmer && enabled) Modifier.shimmer() else Modifier,
        )
    }
}
