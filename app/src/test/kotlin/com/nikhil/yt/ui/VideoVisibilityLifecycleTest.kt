package com.nikhil.yt.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Source-level lifecycle contracts; device test remains necessary. */
class VideoVisibilityLifecycleTest {
    private fun source(relative: String): String =
        listOf(File("src/main/kotlin/com/nikhil/yt/$relative"), File("app/src/main/kotlin/com/nikhil/yt/$relative"))
            .first { it.isFile }.readText()

    @Test
    fun activityReassertsVisibilityOnResumeAndRejectsLateBindingAfterStop() {
        val activity = source("MainActivity.kt")
        assertTrue(activity.contains("service.service.setVideoAppForeground(videoActivityStarted)"))
        assertTrue(activity.substringAfter("override fun onResume()").substringBefore("private fun safeUnbindMusicService").contains("setVideoAppForeground(true)"))
        assertTrue(activity.substringAfter("override fun onStop()").substringBefore("override fun onDestroy()").contains("videoActivityStarted = false"))
    }

    @Test
    fun foregroundReturnRebuildsOnlyNativeOutputAndRecoversMissingTextureFrameOnce() {
        val service = source("playback/MusicService.kt")
        val visibility = service.substringAfter("private fun updateVideoScreenVisibility()")
            .substringBefore("private var videoOriginalMediaItem")
        assertTrue(visibility.contains("visibilityChanged && visible && videoPlaybackState.value.needsSurface"))
        assertTrue(visibility.contains("videoSurfaceRevision.value += 1L"))
        val recovery = service.substringAfter("internal fun requestVideoUiSurfaceRecovery(")
            .substringBefore("private fun cancelVideoRecovery()")
        assertTrue(recovery.contains("videoSurfaceOwner !== owner"))
        assertTrue(recovery.contains("videoUiSurfaceRecoveryMediaId == mediaId"))
        assertTrue(recovery.contains("videoSurfaceRevision.value += 1L"))
        val surface = source("ui/player/CapsuleVideoSurface.kt")
        assertTrue(surface.contains("decoderFrameSignal, firstFrameReady, audioMediaId"))
        assertTrue(surface.contains("if (timestamp != 0L)"))
        assertTrue(surface.contains("service.requestVideoUiSurfaceRecovery(owner, mediaId)"))
        assertTrue(!surface.contains("attempt >= 12"))
    }

    @Test
    fun screenOffDoesNotForgetActivityAndUnlockRecomputesVisibility() {
        val service = source("playback/MusicService.kt")
        assertTrue(service.contains("val visible = videoActivityForeground && canUseCapsuleVideoForScreen()"))
        assertTrue(service.substringAfter("private fun suspendCapsuleVideoForScreenOff()").substringBefore("private fun resumeCapsuleVideoAfterUnlockIfAllowed()").contains("updateVideoScreenVisibility()"))
        assertTrue(service.substringAfter("private fun resumeCapsuleVideoAfterUnlockIfAllowed()").substringBefore("private fun isCurrentCapsuleVideoItem()").contains("updateVideoScreenVisibility()"))
    }
}
