package com.nikhil.yt.ui.player

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/** A shared rounded perimeter, clockwise from top centre, for audio and VIDEO. */
internal fun Modifier.miniPlayerProgress(position: Long, duration: Long): Modifier = drawWithContent {
    drawContent()
    val progress = if (duration > 0L) (position.toDouble() / duration).coerceIn(0.0, 1.0).toFloat() else 0f
    val width = 1.5.dp.toPx()
    val inset = width / 2f + 0.5.dp.toPx()
    val l = inset
    val t = inset
    val r = size.width - inset
    val b = size.height - inset
    if (r <= l || b <= t) return@drawWithContent
    val radius = (11.dp.toPx() - inset).coerceIn(0f, minOf(r-l, b-t)/2f)
    val stroke = Stroke(width = width, cap = StrokeCap.Round)
    drawRoundRect(Color.White.copy(alpha = 0.20f), Offset(l,t), Size(r-l,b-t),
        CornerRadius(radius,radius), style = stroke)
    if (progress <= 0f) return@drawWithContent
    val path = Path().apply {
        moveTo((l+r)/2f,t)
        lineTo(r-radius,t)
        quadraticBezierTo(r,t,r,t+radius)
        lineTo(r,b-radius)
        quadraticBezierTo(r,b,r-radius,b)
        lineTo(l+radius,b)
        quadraticBezierTo(l,b,l,b-radius)
        lineTo(l,t+radius)
        quadraticBezierTo(l,t,l+radius,t)
        lineTo((l+r)/2f,t)
        close()
    }
    val measure = PathMeasure().apply { setPath(path, false) }
    val segment = Path()
    if (progress >= 1f) drawPath(path, Color(0xFFF1F1F1), style = stroke)
    else if (measure.getSegment(0f, measure.length * progress, segment, true))
        drawPath(segment, Color(0xFFF1F1F1), style = stroke)
}
