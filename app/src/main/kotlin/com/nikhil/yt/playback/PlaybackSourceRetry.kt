@file:Suppress("UnsafeOptInUsageError")
package com.nikhil.yt.playback

import androidx.media3.common.Player
import com.nikhil.yt.extensions.prepareIdlePlayback

/** An errored IDLE source is discarded by prepare(); rebuilding its queue is unnecessary.
 * Only a stuck active source needs full recreation. Preserve the captured play intent. */
internal fun prepareAudioSourceRetry(
    player: Player,
    index: Int,
    positionMs: Long,
    playWhenReady: Boolean,
    forceRecreateSources: Boolean,
    recreate: () -> Unit,
) {
    if (player.playbackState == Player.STATE_IDLE) {
        // Retain the live position (Media3 may correct it while entering IDLE).
        // A synthetic seek here can invalidate or cancel the retry itself.
        prepareIdlePlayback(player, playWhenReady)
    } else if (forceRecreateSources) {
        recreate()
    } else {
        if (player.currentMediaItemIndex != index || player.currentPosition != positionMs) {
            player.seekTo(index, positionMs)
        }
        player.playWhenReady = playWhenReady
        player.prepare()
    }
}

/** Unknown stream/device volume is not evidence of a muted local output. */
internal fun isSystemMediaMuted(volume: Int?, explicitlyMuted: Boolean?, volumeFixed: Boolean): Boolean? =
    if (volumeFixed) false else when {
        explicitlyMuted == true -> true
        volume != null && volume >= 0 -> volume == 0
        else -> null
    }
