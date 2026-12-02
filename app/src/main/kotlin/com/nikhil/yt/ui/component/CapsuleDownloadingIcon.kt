/* Capsule MUSIC — unified native download glyph. GPL-3.0. */
package com.nikhil.yt.ui.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

/** Matches the canonical download vector: a rounded tray and down arrow.
 * Only the arrow moves; the icon retains its optical center and footprint. */
@Composable
internal fun CapsuleDownloadingIcon(size: Dp = 24.dp, color: Color = LocalContentColor.current) {
    val clock = rememberInfiniteTransition(label = "download-arrow")
    val phase = clock.animateFloat(0f, 1f,
        infiniteRepeatable(tween(1050, easing = LinearEasing)), label = "download-travel")
    Canvas(Modifier.size(size).semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }) {
        val u = minOf(this.size.width, this.size.height) / 24f
        val stroke = Stroke(2f*u, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val tray = Path().apply {
            moveTo(5f*u, 16f*u); lineTo(5f*u, 18f*u)
            quadraticBezierTo(5f*u, 19f*u, 6f*u, 19f*u)
            lineTo(18f*u, 19f*u)
            quadraticBezierTo(19f*u, 19f*u, 19f*u, 18f*u)
            lineTo(19f*u, 16f*u)
        }
        drawPath(tray, color, style = stroke)
        val bob = (0.5f - 0.5f * kotlin.math.cos(phase.value * 2f * PI.toFloat())) * 2.1f*u
        translate(top = bob) {
            val arrow = Path().apply {
                moveTo(12f*u, 4.2f*u); lineTo(12f*u, 13f*u)
                moveTo(8f*u, 9f*u); lineTo(12f*u, 13f*u); lineTo(16f*u, 9f*u)
            }
            drawPath(arrow, color, style = stroke)
        }
    }
}
