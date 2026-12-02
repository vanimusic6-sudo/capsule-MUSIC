/* Capsule MUSIC — paused/exit frame retention. GPL-3.0. */
@file:Suppress("UnsafeOptInUsageError")
package com.nikhil.yt.playback.video

import android.graphics.Bitmap
import androidx.media3.common.Player
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

internal data class CapsuleRetainedVideoFrame(val mediaId: String, val bitmap: Bitmap, val exiting: Boolean)
internal data class CapsuleVideoHandoffFrame(val mediaId: String, val bitmap: Bitmap, val presented: Boolean = false)

/** One still per clip. Surface reconstruction never replaces a user's paused frame. */
internal class CapsuleVideoFrameRetention(private val player: Player, private val scope: CoroutineScope) {
    private val mutableFrame = MutableStateFlow<CapsuleRetainedVideoFrame?>(null)
    val frame = mutableFrame.asStateFlow()
    private val mutableHandoff = MutableStateFlow<CapsuleVideoHandoffFrame?>(null)
    val handoff = mutableHandoff.asStateFlow()
    private var handoffExpiry: Job? = null
    private var handoffSource: Any? = null
    private var handoffReceiver: Any? = null
    private var owner: Any? = null
    private var capture: (() -> Bitmap?)? = null
    private var expiry: Job? = null
    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (events.contains(Player.EVENT_POSITION_DISCONTINUITY) ||
                events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) ||
                mutableHandoff.value?.mediaId?.let { it != player.currentMediaItem?.mediaId } == true) clearHandoff()
            if (mutableFrame.value?.exiting == true) return // Player.stop() must not clear the reverse-motion still.
            if (player.playWhenReady) {
                clearStill()
            } else {
                if (events.contains(Player.EVENT_POSITION_DISCONTINUITY) ||
                    events.contains(Player.EVENT_MEDIA_ITEM_TRANSITION) ||
                    mutableFrame.value?.mediaId?.let { it != player.currentMediaItem?.mediaId } == true) {
                    clear()
                    return
                }
                // A seek needs its newly decoded frame, not the old surface bitmap.
                if (events.contains(Player.EVENT_PLAY_WHEN_READY_CHANGED)) retainPausedFrame()
            }
        }
    }
    init { player.addListener(listener) }

    fun registerCapture(owner: Any, capture: () -> Bitmap?) {
        // The receiving view may attach before the outgoing view is disposed.
        // Capture the old, still-bound TextureView before changing ownership.
        val previous = this.owner
        previous?.takeIf { it !== owner }?.let(::retainHandoffFrame)
        // registerCapture is called only for a real native binding. A resumed
        // TextureView can legitimately be both the old source and new receiver.
        if (mutableHandoff.value?.presented == false) handoffReceiver = owner
        this.owner = owner
        this.capture = capture
    }
    fun unregisterCapture(owner: Any) {
        if (this.owner !== owner) return
        this.owner = null
        capture = null
    }
    fun isCaptureOwner(source: Any): Boolean = owner === source

    /** Called before the UI changes the output lease, while the old view is still alive. */
    fun retainCurrentHandoffFrame() { owner?.let(::retainHandoffFrame) }

    /** Snapshot only on an output lease change, not every playback frame. */
    fun retainHandoffFrame(source: Any) {
        if (owner !== source || mutableFrame.value?.exiting == true) return
        val mediaId = player.currentMediaItem?.mediaId ?: return
        if (handoffSource === source && mutableHandoff.value?.presented == false) return
        val bitmap = mutableFrame.value?.takeIf { !player.playWhenReady && it.mediaId == mediaId }?.bitmap
            ?: capture?.invoke()
            ?: mutableHandoff.value?.takeIf { it.mediaId == mediaId }?.bitmap
            ?: return
        handoffExpiry?.cancel()
        handoffSource = source
        handoffReceiver = null
        mutableHandoff.value = CapsuleVideoHandoffFrame(mediaId, bitmap)
    }

    /** Only the current native output can retire the snapshot. The outgoing
     * compact/full window keeps it briefly while the whole shell crossfades. */
    fun onHandoffFramePresented(receiver: Any) {
        val current = mutableHandoff.value ?: return
        if (owner !== receiver || handoffReceiver !== receiver || current.presented ||
            current.mediaId != player.currentMediaItem?.mediaId) return
        val presented = current.copy(presented = true)
        mutableHandoff.value = presented
        handoffExpiry?.cancel()
        handoffExpiry = scope.launch {
            delay(1_200L)
            if (mutableHandoff.value === presented) clearHandoff()
        }
    }

    private fun clearHandoff() {
        handoffExpiry?.cancel(); handoffExpiry = null
        handoffSource = null
        handoffReceiver = null
        mutableHandoff.value = null
    }

    fun retainPausedFrame() {
        if (player.playWhenReady || mutableFrame.value != null) return
        val mediaId = player.currentMediaItem?.mediaId ?: return
        val bitmap = capture?.invoke() ?: return
        mutableFrame.value = CapsuleRetainedVideoFrame(mediaId, bitmap, exiting = false)
    }
    fun retainExitFrame() {
        if (mutableFrame.value?.exiting == true) return
        val mediaId = player.currentMediaItem?.mediaId ?: return
        val bitmap = mutableFrame.value?.takeIf { it.mediaId == mediaId }?.bitmap ?: capture?.invoke()
            ?: mutableHandoff.value?.takeIf { it.mediaId == mediaId }?.bitmap ?: return
        expiry?.cancel()
        val still = CapsuleRetainedVideoFrame(mediaId, bitmap, exiting = true)
        mutableFrame.value = still
        expiry = scope.launch {
            delay(1_600L) // Keep the exit frame through the softer reverse motion.
            if (mutableFrame.value === still) mutableFrame.value = null
            expiry = null
        }
    }
    fun clear() {
        clearHandoff()
        clearStill()
    }
    private fun clearStill() {
        expiry?.cancel(); expiry = null
        // Let Bitmap/ImageBitmap references retire normally; never recycle a frame being drawn.
        mutableFrame.value = null
    }
    fun release() {
        player.removeListener(listener)
        clear()
        owner = null; capture = null
    }
}
