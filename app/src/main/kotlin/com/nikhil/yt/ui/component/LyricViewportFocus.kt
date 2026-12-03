/* Capsule MUSIC — position-based optical focus, GPL-3.0. */
package com.nikhil.yt.ui.component

/** Zero blur near the center, smoothly increasing toward BOTH viewport edges. */
internal fun lyricViewportDefocus(distanceFromCenter: Float): Float {
    val t = ((distanceFromCenter - 0.13f) / 0.82f).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
