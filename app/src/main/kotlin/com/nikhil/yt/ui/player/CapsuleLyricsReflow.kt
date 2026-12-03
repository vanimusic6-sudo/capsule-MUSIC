/* Capsule MUSIC — in-place player mode geometry. GPL-3.0. */
package com.nikhil.yt.ui.player

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

internal enum class LyricsReflowPart { TITLE, TIMELINE, TRANSPORT }

internal class CapsuleLyricsReflow(val closed: State<Float>) {
    private val source = mutableStateMapOf<LyricsReflowPart, Rect>()
    private val destination = mutableStateMapOf<LyricsReflowPart, Rect>()
    var viewport by mutableStateOf(Rect.Zero)

    fun measure(part: LyricsReflowPart, incoming: Boolean, bounds: Rect) {
        if (bounds.width <= 0f || bounds.height <= 0f ||
            !bounds.left.isFinite() || !bounds.top.isFinite()) return
        // onPlaced is before graphicsLayer. Capture layout, not animated pixels;
        // never subscribe placement to the clock. A late remeasure must not
        // redirect a moving element halfway through its trajectory.
        Snapshot.withoutReadObservation {
            val positions = if (incoming) destination else source
            val p = closed.value
            if ((p <= 0.001f || p >= 0.9999f || positions[part] == null) &&
                positions[part] != bounds) positions[part] = bounds
        }
    }

    fun clearDestination() = destination.clear()

    fun offset(part: LyricsReflowPart, incoming: Boolean): Offset {
        val from = source[part] ?: return Offset.Zero
        val to = destination[part] ?: return Offset.Zero
        // Do not drag an off-screen element out of the scrolled inline preview.
        if (!viewport.contains(from.center) || !viewport.contains(to.center)) return Offset.Zero
        val p = 1f - closed.value.coerceIn(0f, 1f)
        val delta = to.center - from.center
        return if (incoming) delta * (p - 1f) else delta * p
    }
}

internal data class LyricsReflowSide(val motion: CapsuleLyricsReflow, val incoming: Boolean)
internal val LocalLyricsReflowSide = staticCompositionLocalOf<LyricsReflowSide?> { null }

internal fun Modifier.lyricsModePart(part: LyricsReflowPart): Modifier = composed {
    val side = LocalLyricsReflowSide.current ?: return@composed this
    this.onPlaced { coordinates ->
        if (!coordinates.isAttached) return@onPlaced
        val origin = coordinates.positionInRoot()
        side.motion.measure(part, side.incoming, Rect(origin, Size(
            coordinates.size.width.toFloat(), coordinates.size.height.toFloat(),
        )))
    }.graphicsLayer {
        val offset = side.motion.offset(part, side.incoming)
        translationX = offset.x
        translationY = offset.y
    }
}

internal fun Modifier.lyricsModeIncoming(distance: Dp): Modifier = composed {
    val side = LocalLyricsReflowSide.current ?: return@composed this
    if (!side.incoming) return@composed this
    this.graphicsLayer {
        translationY = distance.toPx() * side.motion.closed.value.coerceIn(0f, 1f)
    }
}

internal fun Modifier.lyricsModeArtwork(): Modifier = composed {
    val side = LocalLyricsReflowSide.current ?: return@composed this
    if (side.incoming) return@composed this
    this.graphicsLayer {
        val reveal = lyricsModeReveal(side.motion.closed.value)
        scaleX = 1f - 0.055f * reveal
        scaleY = scaleX
        translationY = -10.dp.toPx() * reveal
    }
}
