@file:Suppress("UnsafeOptInUsageError")
package com.nikhil.yt.playback.video

import android.app.Application
import android.graphics.Bitmap
import androidx.media3.common.FlagSet
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.test.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.lang.reflect.Proxy

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class CapsuleVideoFrameRetentionTest {
    private class Clip {
        var play = false
        var id: String? = "song"
        val listeners = mutableListOf<Player.Listener>()
        val player = Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) { _, method, args ->
            when (method.name) {
                "getPlayWhenReady" -> play
                "getCurrentMediaItem" -> id?.let { MediaItem.Builder().setMediaId(it).build() }
                "addListener" -> { listeners += args!![0] as Player.Listener; null }
                "removeListener" -> { listeners -= args!![0] as Player.Listener; null }
                else -> null
            }
        } as Player
        fun event(flag: Int) = listeners.toList().forEach {
            it.onEvents(player, Player.Events(FlagSet.Builder().add(flag).build()))
        }
    }
    @Test fun aRecreatedSurfaceCannotReplaceThePausedFrameWithItsNextDecodedFrame() = runTest {
        val clip = Clip()
        val retained = CapsuleVideoFrameRetention(clip.player, this)
        val frozen = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        val next = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        var reads = 0
        val oldSurface = Any()
        retained.registerCapture(oldSurface) { reads++; frozen }
        retained.retainPausedFrame()
        retained.unregisterCapture(oldSurface)
        val replacement = Any()
        retained.registerCapture(replacement) { reads++; next }
        repeat(3) { retained.retainPausedFrame() }
        assertSame(frozen, retained.frame.value!!.bitmap)
        assertEquals("no readback loop while paused", 1, reads)
        clip.play = true; clip.event(Player.EVENT_PLAY_WHEN_READY_CHANGED)
        assertNull(retained.frame.value)
        retained.release()
    }
    @Test fun pausedSeekWaitsForTheNewFrameAndNeverKeepsTheOldSnapshot() = runTest {
        val clip = Clip(); val retained = CapsuleVideoFrameRetention(clip.player, this)
        var available: Bitmap? = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        retained.registerCapture(Any()) { available }
        retained.retainPausedFrame()
        available = null
        clip.event(Player.EVENT_POSITION_DISCONTINUITY)
        assertNull(retained.frame.value)
        retained.retainPausedFrame()
        assertNull(retained.frame.value)
        available = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        retained.retainPausedFrame()
        assertSame(available, retained.frame.value!!.bitmap)
        clip.id = "next"; clip.event(Player.EVENT_MEDIA_ITEM_TRANSITION)
        assertNull(retained.frame.value)
        retained.release()
    }
    @Test fun closingStillSurvivesStopEventsButExpiresAfterTheReverseMotion() = runTest {
        val clip = Clip().apply { play = true }
        val retained = CapsuleVideoFrameRetention(clip.player, this)
        val still = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        retained.registerCapture(Any()) { still }
        retained.retainPausedFrame()
        assertNull(retained.frame.value)
        retained.retainExitFrame()
        clip.play = false; clip.id = null; clip.event(Player.EVENT_POSITION_DISCONTINUITY)
        assertTrue(retained.frame.value!!.exiting)
        advanceTimeBy(500); runCurrent()
        assertSame(still, retained.frame.value!!.bitmap)
        advanceTimeBy(1_101); runCurrent()
        assertNull(retained.frame.value)
        retained.release()
    }
    @Test fun playingSurfaceHandoffSurvivesPlaybackEventsUntilReceiverPresents() = runTest {
        val clip = Clip().apply { play = true }
        val retained = CapsuleVideoFrameRetention(clip.player, this)
        val old = Any(); val next = Any()
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        var reads = 0
        retained.registerCapture(old) { reads++; bitmap }
        retained.retainHandoffFrame(old)
        retained.retainHandoffFrame(old)
        retained.onHandoffFramePresented(old) // late callback before replacement is bound
        assertFalse(retained.handoff.value!!.presented)
        retained.registerCapture(next) { null }
        retained.unregisterCapture(old)
        clip.event(Player.EVENT_PLAYBACK_STATE_CHANGED)
        retained.onHandoffFramePresented(old)
        advanceTimeBy(2_000); runCurrent()
        assertSame(bitmap, retained.handoff.value!!.bitmap)
        assertFalse(retained.handoff.value!!.presented)
        assertEquals(1, reads)
        retained.onHandoffFramePresented(next)
        assertTrue(retained.handoff.value!!.presented)
        advanceTimeBy(1_201); runCurrent()
        assertNull(retained.handoff.value)
        retained.release()
    }
    @Test fun captureBeforeDetachSurvivesUnavailableOldTextureAndRapidReversal() = runTest {
        val clip = Clip().apply { play = true }
        val retained = CapsuleVideoFrameRetention(clip.player, this)
        val old = Any(); val next = Any(); val third = Any()
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        var available = true
        retained.registerCapture(old) { if (available) bitmap else null }
        retained.retainCurrentHandoffFrame()
        available = false
        retained.unregisterCapture(old)
        retained.registerCapture(next) { null }
        assertSame(bitmap, retained.handoff.value!!.bitmap)
        retained.onHandoffFramePresented(next)
        retained.retainCurrentHandoffFrame() // reverse before the next capture succeeds
        retained.unregisterCapture(next)
        retained.registerCapture(third) { null }
        assertSame(bitmap, retained.handoff.value!!.bitmap)
        assertFalse(retained.handoff.value!!.presented)
        retained.onHandoffFramePresented(next)
        assertFalse(retained.handoff.value!!.presented)
        assertTrue(retained.isCaptureOwner(third))
        retained.onHandoffFramePresented(third)
        assertTrue(retained.handoff.value!!.presented)
        retained.release()
    }
    @Test fun backgroundResumeOnSameNativeOwnerCanRetireTheFrozenFrame() = runTest {
        val clip = Clip().apply { play = true }
        val retained = CapsuleVideoFrameRetention(clip.player, this)
        val surface = Any()
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        retained.registerCapture(surface) { bitmap }
        retained.retainHandoffFrame(surface)
        // A late callback before an actual rebinding cannot release the still.
        retained.onHandoffFramePresented(surface)
        assertFalse(retained.handoff.value!!.presented)
        retained.registerCapture(surface) { null }
        retained.onHandoffFramePresented(surface)
        assertTrue(retained.handoff.value!!.presented)
        advanceTimeBy(1_201); runCurrent()
        assertNull(retained.handoff.value)
        retained.release()
    }

    @Test fun incomingRegistrationCapturesOutgoingAndTrackChangeInvalidatesIt() = runTest {
        val clip = Clip().apply { play = true }
        val retained = CapsuleVideoFrameRetention(clip.player, this)
        val old = Any(); val next = Any()
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        retained.registerCapture(old) { bitmap }
        retained.registerCapture(next) { null }
        assertSame(bitmap, retained.handoff.value!!.bitmap)
        clip.id = "next"
        clip.event(Player.EVENT_MEDIA_ITEM_TRANSITION)
        assertNull(retained.handoff.value)
        retained.release()
    }
    @Test fun retiringAnOldSurfaceCannotRemoveTheReplacementCaptureSource() = runTest {
        val clip = Clip(); val retained = CapsuleVideoFrameRetention(clip.player, this)
        val old = Any(); val new = Any()
        val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        retained.registerCapture(old) { null }
        retained.registerCapture(new) { bitmap }
        retained.unregisterCapture(old)
        retained.retainPausedFrame()
        assertSame(bitmap, retained.frame.value!!.bitmap)
        retained.release()
    }
}
