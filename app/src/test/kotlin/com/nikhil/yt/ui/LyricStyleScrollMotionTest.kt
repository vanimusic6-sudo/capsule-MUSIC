/* Capsule MUSIC — GPL-3.0 */
package com.nikhil.yt.ui

import com.nikhil.yt.constants.LyricsAnimationStyle
import com.nikhil.yt.ui.component.lyricStyleScrollDistance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricStyleScrollMotionTest {
    private val styles = listOf(
        LyricsAnimationStyle.APPLE, LyricsAnimationStyle.ARCHIVE_TUNE,
        LyricsAnimationStyle.BRACCATO, LyricsAnimationStyle.KARAOKE,
        LyricsAnimationStyle.FADE, LyricsAnimationStyle.GLOW,
        LyricsAnimationStyle.SLIDE, LyricsAnimationStyle.NONE,
    )

    @Test fun eachStyleConvergesWithoutOvershootAtCommonRefreshRates() {
        for (style in styles) for (hz in listOf(60, 90, 120)) {
            for (distance in listOf(24f, 300f, 1000f)) {
                var error = distance
                var velocity = 0f
                val dt = 1f / hz
                repeat(hz * 2) { frame ->
                    val delta = lyricStyleScrollDistance(
                        style, error, 800f, dt, (frame + 1) * dt, velocity,
                    )
                    assertTrue(delta.isFinite() && delta >= 0f && delta <= error)
                    error -= delta
                    velocity = delta / dt
                }
                assertTrue("$style at $hz Hz: remaining $error", error < 1.5f)
            }
        }
    }

    @Test fun stylesHaveDistinctOnsets() {
        val steps = styles.map {
            lyricStyleScrollDistance(it, 300f, 800f, 1f / 60f, 1f / 60f, 0f)
        }
        assertEquals(styles.size, steps.distinct().size)
    }

    @Test fun rejectsInvalidGeometryAndFrameValues() {
        val style = LyricsAnimationStyle.APPLE
        assertEquals(0f, lyricStyleScrollDistance(style, 0f, 800f, 0.016f, 0.016f, 0f), 0f)
        assertEquals(0f, lyricStyleScrollDistance(style, 300f, 0f, 0.016f, 0.016f, 0f), 0f)
        assertEquals(0f, lyricStyleScrollDistance(style, 300f, 800f, Float.NaN, 0.016f, 0f), 0f)
        assertEquals(0f, lyricStyleScrollDistance(style, 300f, 800f, 0.016f, 0.016f, Float.NaN), 0f)
    }
}
