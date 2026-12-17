// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.playback.audio

import com.nikhil.yt.playback.audioPrefetchWaitMs
import com.nikhil.yt.playback.canResolveUpcomingAudioWhile

/** The worker builds a closed decision table. Only the UI sees live Media3 counters. */
internal object QuickJsPrefetchPolicy {
    // Five state bits: playing, video, warmed up, positive remainder, buffered.
    // Bit 29 is the only eligible combination. No caller-supplied script or JSON.
    const val SOURCE = """
        (() => {
          const warm = 3000, reserve = 12000, lead = 45000, paused = 30000;
          function eligible(playing, video, position, remaining, ahead) {
            if (!playing || video || position < warm) return false;
            const required = Math.min(reserve, remaining);
            return required > 0 && ahead >= required;
          }
          let mask = 0;
          for (let i = 0; i < 32; ++i) {
            if (eligible(i & 1, i & 2, i & 4 ? warm : warm-1,
                         i & 8 ? 20000 : 0, i & 16 ? reserve : reserve-1)) mask |= 1 << i;
          }
          return [mask, warm, reserve, lead, paused].join(',');
        })()
    """
    const val CANONICAL = "536870912,3000,12000,45000,30000"
    data class Sample(val eligible: Boolean, val waitMs: Long, val matches: Boolean)
    fun compare(mask: Int, playing: Boolean, video: Boolean, position: Long, duration: Long, ahead: Long): Sample {
        val pos = position.coerceAtLeast(0)
        val remaining = if (duration > 0) (duration - pos).coerceAtLeast(0) else Long.MAX_VALUE
        val key = (if (playing) 1 else 0) or (if (video) 2 else 0) or
            (if (pos >= 3000) 4 else 0) or (if (remaining > 0) 8 else 0) or
            (if (ahead >= minOf(12000L, remaining)) 16 else 0)
        val eligible = mask and (1 shl key) != 0
        val wait = if (!playing) 30000L else maxOf(0L, 3000L - pos,
            if (duration > 0) remaining - 45000L else 0L)
        return Sample(eligible, wait,
            eligible == canResolveUpcomingAudioWhile(playing, pos, video, ahead, duration) &&
                wait == audioPrefetchWaitMs(duration, pos, playing))
    }
}
