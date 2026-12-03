package com.nikhil.yt.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import kotlin.math.PI
import kotlin.math.sin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * Capsule switch with Material3's visual metrics: 52 x 32 dp track, 16 -> 24
 * dp empty thumb, and the same scheme colors. Only its MOTION differs.
 *
 * Standard Material3 Switch has a fixed internal thumb timing and can't be
 * given an animationSpec. Reimplement the tiny draw surface so a SINGLE
 * interruption-safe spring controls track, thumb position and thumb radius.
 * No layout/measure changes during animation, no thumb check icon, no ripple,
 * no extra graphicsLayer, and no frame clock while idle.
 */
@Composable
internal fun CapsuleSoftSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    isEnabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(
            dampingRatio = 0.90f,
            stiffness = 540f,
            visibilityThreshold = 0.001f,
        ),
        label = "capsuleSwitchSlide",
    )

    val pressSource = remember { MutableInteractionSource() }
    val rtl=LocalLayoutDirection.current==LayoutDirection.Rtl
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .size(width = 52.dp, height = 48.dp)
            .toggleable(
                value = checked,
                enabled = isEnabled,
                role = Role.Switch,
                interactionSource = pressSource,
                indication = null, // No Material press scrim/ripple over Capsule.
                onValueChange = onCheckedChange,
            ),
        contentAlignment=Alignment.Center,
    ) {
    Canvas(Modifier.size(width=52.dp,height=32.dp)) {
        val amount = motion.value.coerceIn(0f, 1f)
        val physicalPosition = motion.value.coerceIn(0f, 1f)
        val enabledAlpha = if (isEnabled) 1f else 0.38f
        val background = lerp(
            scheme.surfaceContainerHighest,
            scheme.primary,
            amount,
        ).copy(alpha = enabledAlpha)
        val border = scheme.outline.copy(alpha = (1f - amount) * enabledAlpha)
        val thumbColor = lerp(scheme.outline, scheme.onPrimary, amount)
            .copy(alpha = enabledAlpha)
        val unit=minOf(size.width/52f,size.height/32f)
        if(unit<=0f)return@Canvas
        val trackRadius = 16f*unit
        drawRoundRect(
            color = background,
            size = size,
            cornerRadius = CornerRadius(trackRadius),
        )
        if (amount < 1f) {
            drawRoundRect(
                color = border,
                topLeft = Offset(unit,unit),
                size = Size(size.width-2f*unit,size.height-2f*unit),
                cornerRadius = CornerRadius(trackRadius-unit),
                style = Stroke(width = 2f*unit),
            )
        }
        // The small shape change follows the same bounded position.
        val center = size.width*.5f + (20f * physicalPosition-10f)*unit
        val x = if(rtl) size.width-center else center
        val compression = sin(PI * amount.toDouble()).toFloat().coerceAtLeast(0f)
        val thumbRadius = 8f + 4f * amount
        val horizontalRadiusPx = (thumbRadius + 0.8f * compression)*unit
        val verticalRadiusPx = (thumbRadius - 0.4f * compression)*unit
        drawOval(
            color = thumbColor,
            topLeft = Offset(x - horizontalRadiusPx, size.height / 2f - verticalRadiusPx),
            size = Size(horizontalRadiusPx * 2f, verticalRadiusPx * 2f),
        )
    }
}
}
