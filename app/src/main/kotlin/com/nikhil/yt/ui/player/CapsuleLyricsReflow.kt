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

internal enum class LyricsReflowPart { TITLE, TIMELINE, TIME_LABELS, TRANSPORT }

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

    private fun usable(from: Rect, to: Rect): Boolean =
        viewport.contains(from.center) && viewport.contains(to.center)

    fun offset(part: LyricsReflowPart, incoming: Boolean): Offset {
        val from = source[part] ?: return Offset.Zero
        val to = destination[part] ?: return Offset.Zero
        if (!usable(from, to)) return Offset.Zero
        val p = lyricsModeReveal(closed.value)
        // Text baselines and the bar stay together, using the same clock.
        val delta = to.center - from.center
        return if (incoming) delta * (p - 1f) else delta * p
    }

    fun widthScale(part: LyricsReflowPart, incoming: Boolean): Float {
        // Match actual outer edges for the bar/transport. Never stretch glyphs
        // in titles or time labels. Extremely different custom layouts simply fade.
        if (part != LyricsReflowPart.TIMELINE && part != LyricsReflowPart.TRANSPORT) return 1f
        val from = source[part] ?: return 1f
        val to = destination[part] ?: return 1f
        if (!usable(from, to)) return 1f
        val ratio = to.width / from.width
        if (ratio !in 0.80f..1.25f) return 1f
        val p = lyricsModeReveal(closed.value)
        val width = from.width + (to.width - from.width) * p
        return width / if (incoming) to.width else from.width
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
        scaleX = side.motion.widthScale(part, side.incoming)
        // Metadata uses different font/alignment in the two modes. Do not
        // leave both glyph runs fully visible over one another at mid-flight.
        if (part == LyricsReflowPart.TITLE || part == LyricsReflowPart.TIME_LABELS) {
            val p = lyricsModeReveal(side.motion.closed.value)
            alpha = if (side.incoming) lyricsModeLocalReveal(p, 0.26f, 0.74f)
                else 1f - lyricsModeLocalReveal(p, 0.26f, 0.74f)
        }
    }
}

internal fun Modifier.lyricsModeIncoming(distance: Dp): Modifier = composed {
    val side = LocalLyricsReflowSide.current ?: return@composed this
    if (!side.incoming) return@composed this
    this.graphicsLayer {
        val p = lyricsModeReveal(side.motion.closed.value)
        // Let the cover yield before the new document becomes legible.
        val reveal = lyricsModeLocalReveal(p, 0.10f, 0.78f)
        translationY = distance.toPx() * (1f - p)
        alpha = reveal
    }
}

internal fun Modifier.lyricsModeArtwork(): Modifier = composed {
    val side = LocalLyricsReflowSide.current ?: return@composed this
    if (side.incoming) return@composed this
    this.graphicsLayer {
        val reveal = lyricsModeReveal(side.motion.closed.value)
        scaleX = 1f - 0.075f * reveal
        scaleY = scaleX
        translationY = -14.dp.toPx() * reveal
        alpha = 1f - lyricsModeLocalReveal(reveal, 0.14f, 0.82f)
    }
}
