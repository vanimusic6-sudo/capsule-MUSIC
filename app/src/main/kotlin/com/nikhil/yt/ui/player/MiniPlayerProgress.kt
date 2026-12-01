/* Capsule MUSIC — shared compact media geometry and playback perimeter. GPL-3.0. */
package com.nikhil.yt.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import kotlin.math.abs

/** Optical pause feedback; the measured surface and touch bounds stay unchanged. */
internal fun capsuleMiniPauseScale(playbackIntent: Boolean): Float = if (playbackIntent) 1f else 0.88f

// Audio art is deliberately smaller than the rectangular video preview.
internal val MiniArtworkSize = 48.dp
internal val MiniArtworkRadius = 8.dp
internal val MiniMediaHeight = 56.dp
internal val MiniMediaRadius = 12.dp
internal val MiniMediaStroke = 1.5.dp
internal val MiniMediaTrackInset = 1.25.dp
internal val MiniMediaGap = 2.dp
// The stroke centerline and the inset picture are parallel contours of
// the very same outer round rect, with an explicit gap after the stroke.
internal val MiniMediaTrackRadius = MiniMediaRadius - MiniMediaTrackInset
internal val MiniMediaInset = MiniMediaTrackInset + MiniMediaStroke / 2f + MiniMediaGap
internal val MiniMediaInnerRadius = MiniMediaTrackRadius - MiniMediaStroke / 2f - MiniMediaGap
internal val MiniMediaShape = RoundedCornerShape(MiniMediaRadius)
internal val MiniMediaInnerShape = RoundedCornerShape(MiniMediaInnerRadius)

/** Fit the whole tile inside the actual Row constraints using one aspect
 * ratio. Independent width/height requests can silently squash an audio
 * square when vertical padding or narrow layouts reduce available space. */
internal fun capsuleMiniMediaSize(
    maxWidth: Int, maxHeight: Int, preferredHeight: Int, aspect: Float,
): IntSize {
    val ratio = if (aspect.isFinite()) aspect.coerceIn(1f, 2f) else 1f
    val w = maxWidth.coerceAtLeast(0)
    val h = maxHeight.coerceAtLeast(0)
    val height = minOf(h, preferredHeight.coerceAtLeast(0), (w / ratio).toInt())
    return IntSize((height * ratio).roundToInt().coerceIn(0, w), height)
}

internal fun Modifier.miniMediaSize(
    preferredHeight: Dp = MiniMediaHeight,
    aspect: () -> Float,
): Modifier = layout { measurable, constraints ->
    val desired = capsuleMiniMediaSize(
        constraints.maxWidth, constraints.maxHeight, preferredHeight.roundToPx(), aspect(),
    )
    val width = desired.width.coerceIn(constraints.minWidth, constraints.maxWidth)
    val height = desired.height.coerceIn(constraints.minHeight, constraints.maxHeight)
    val child = measurable.measure(Constraints.fixed(width, height))
    layout(width, height) { child.placeRelative(0, 0) }
}

/** All artwork and live/retained video content is clipped INSIDE the reserved gap. */
internal fun miniMediaInnerShape(outerRadius: Dp) =
    if (outerRadius == MiniMediaRadius) MiniMediaInnerShape
    else RoundedCornerShape((outerRadius - MiniMediaInset).coerceAtLeast(0.dp))

internal fun Modifier.miniMediaViewport(outerRadius: Dp = MiniMediaRadius): Modifier =
    padding(MiniMediaInset).clip(miniMediaInnerShape(outerRadius)).background(Color.Black)

internal fun capsuleMiniVideoWidth(availableDp: Int): Int =
    // Keep title/artist space on small windows; audio uses MiniArtworkSize.
    (availableDp / 3 - 20).coerceIn(76, 96)

internal fun capsuleMiniProgressFraction(position: Long, duration: Long): Float =
    if (duration > 0L) (position.toDouble() / duration).coerceIn(0.0, 1.0).toFloat() else 0f

/** Same linear sample interpolation as CapsuleThinSlider, with the mini's 1s clock.
 * A seek, track change, pause or hidden window snaps instead of running a stale tween. */
@Composable
internal fun rememberMiniProgress(
    position: Long, duration: Long, mediaKey: String?, discontinuity: Long,
    running: Boolean,
): () -> Float {
    val target = capsuleMiniProgressFraction(position, duration)
    val progress = remember(mediaKey, discontinuity, duration) { Animatable(target) }
    LaunchedEffect(target, running, duration) {
        val deltaMs = abs(progress.value - target).toDouble() * duration.coerceAtLeast(0L)
        if (!running || duration <= 0L || target < progress.value || deltaMs > 2_000.0) {
            progress.snapTo(target)
        } else {
            progress.animateTo(target, tween(950, easing = LinearEasing))
        }
    }
    // Read the animated value in drawing only, never in the mini's Row layout.
    return remember(progress) { { progress.value } }
}

internal fun Modifier.miniPlayerProgress(position: Long, duration: Long): Modifier =
    miniPlayerProgress { capsuleMiniProgressFraction(position, duration) }

/** Both the inactive and active stroke use exactly the same circular-corner path.
 * Cache the path and measure until the bounds actually change (e.g. a video morph). */
internal fun Modifier.miniPlayerProgress(progress: () -> Float): Modifier =
    miniPlayerProgress(MiniMediaRadius, progress)

internal fun Modifier.miniPlayerProgress(outerRadius: Dp, progress: () -> Float): Modifier =
    clip(if (outerRadius == MiniMediaRadius) MiniMediaShape else RoundedCornerShape(outerRadius))
        .background(Color(0xFF101014)).drawWithCache {
        val stroke = Stroke(width = MiniMediaStroke.toPx(), cap = StrokeCap.Round)
        val inset = MiniMediaTrackInset.toPx()
        val l = inset
        val t = inset
        val r = size.width - inset
        val b = size.height - inset
        val radius = (outerRadius - MiniMediaTrackInset).toPx()
            .coerceIn(0f, minOf(r-l, b-t).coerceAtLeast(0f)/2f)
        val path = Path()
        if (r > l && b > t && radius > 0f) path.apply {
            moveTo((l+r)/2f,t)
            lineTo(r-radius,t)
            arcTo(Rect(r-2*radius,t,r,t+2*radius),270f,90f,false)
            lineTo(r,b-radius)
            arcTo(Rect(r-2*radius,b-2*radius,r,b),0f,90f,false)
            lineTo(l+radius,b)
            arcTo(Rect(l,b-2*radius,l+2*radius,b),90f,90f,false)
            lineTo(l,t+radius)
            arcTo(Rect(l,t,l+2*radius,t+2*radius),180f,90f,false)
            lineTo((l+r)/2f,t)
            close()
        }
        val measure = PathMeasure().apply { setPath(path, false) }
        val segment = Path()
        onDrawWithContent {
            drawContent()
            if (measure.length <= 0f) return@onDrawWithContent
            drawPath(path, Color.White.copy(alpha = 0.18f), style = stroke)
            val fraction = progress().let { if (it.isFinite()) it.coerceIn(0f, 1f) else 0f }
            if (fraction >= 1f) drawPath(path, Color(0xFFF1F1F1), style = stroke)
            else if (fraction > 0f) {
                segment.reset()
                if (measure.getSegment(0f, measure.length * fraction, segment, true))
                    drawPath(segment, Color(0xFFF1F1F1), style = stroke)
            }
        }
    }
