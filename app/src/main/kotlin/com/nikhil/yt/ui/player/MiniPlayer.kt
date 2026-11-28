/**
 * Capsule MUSIC
 *
 * Shared mini-player entry point for the standard layout and Capsule Dock.
 *
 * GPL-3.0
 */

package com.nikhil.yt.ui.player

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.kyant.backdrop.Backdrop

@Composable
fun MiniPlayer(
    position: Long,
    duration: Long,
    modifier: Modifier = Modifier,
    pureBlack: Boolean,
    visible: Boolean = true,
    foregroundAlpha: () -> Float = { 1f },
    foregroundInteractive: Boolean = true,
    glassBackdrop: Backdrop? = null,
    keepWarm: Boolean = false,
    allowVideoPreview: Boolean = false,
) {
    CapsuleMiniPlayer(
        position = position,
        duration = duration,
        modifier = modifier,
        pureBlack = pureBlack,
        standardStyle = true,
        visible = visible,
        foregroundAlpha = foregroundAlpha,
        foregroundInteractive = foregroundInteractive,
        glassBackdrop = glassBackdrop,
        keepWarm = keepWarm,
        allowVideoPreview = allowVideoPreview,
    )
}
