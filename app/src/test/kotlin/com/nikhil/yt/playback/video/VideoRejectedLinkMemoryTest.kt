package com.nikhil.yt.playback.video

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class VideoRejectedLinkMemoryTest {
    @org.junit.Test fun restartIsRestrictedToTransportFailures() {
        org.junit.Assert.assertTrue(canRestartVideoTransport(java.net.SocketTimeoutException("read timed out")))
        org.junit.Assert.assertTrue(canRestartVideoTransport(java.io.IOException("wrapper", java.net.SocketException("Connection reset"))))
        org.junit.Assert.assertFalse(canRestartVideoTransport(VideoRetiredLinkException()))
        org.junit.Assert.assertFalse(canRestartVideoTransport(java.io.IOException("bad media format")))
        org.junit.Assert.assertFalse(canRestartVideoTransport(java.io.InterruptedIOException("Canceled")))
        org.junit.Assert.assertFalse(canRestartVideoTransport(javax.net.ssl.SSLException("certificate error", java.net.SocketException("reset"))))
    }

    @Test fun accessVerdictsNeverEnterTransportRecovery() {
        for (kind in listOf(CapsuleVideoFailure.BOT_BLOCKED, CapsuleVideoFailure.RATE_LIMITED, CapsuleVideoFailure.UNAVAILABLE)) {
            val failure = YouTubeVideoResolver.VideoBackendException(kind, "not available",
                java.net.SocketTimeoutException("wrapped"))
            assertTrue(isVideoAccessStop(failure))
            assertFalse(canRestartVideoTransport(failure))
        }
    }

    @Test fun videoRecoveryReducesQualityWithoutChangingThePreference() {
        val auto = com.nikhil.yt.constants.CapsuleVideoQuality.AUTO
        val low = com.nikhil.yt.constants.CapsuleVideoQuality.P360
        val mid = com.nikhil.yt.constants.CapsuleVideoQuality.P480
        assertEquals(mid, capsuleVideoRecoveryQuality(auto, 720, 2))
        assertEquals(low, capsuleVideoRecoveryQuality(auto, 480, 2))
        assertEquals(low, capsuleVideoRecoveryQuality(auto, 720, 3))
        assertEquals(low, capsuleVideoRecoveryQuality(low, 720, 1))
    }

    @Test fun rejectsOnlyTheExactLinkForABoundedInterval() {
        var now = 0L
        val memory = VideoRejectedLinkMemory { now }
        val url = "https://rr.googlevideo.com/videoplayback?sig=old"
        memory.reject(url)
        assertTrue(memory.isRejected(url))
        assertFalse(memory.isRejected(url.replace("old", "new")))
        now = 600_001L
        assertFalse(memory.isRejected(url))
    }

    @Test fun retiredLinkDoesNotRetryInsideMedia3() {
        assertTrue(isTerminalVideoLoadFailure(IOException("wrapper", VideoRetiredLinkException())))
        assertFalse(isTerminalVideoLoadFailure(IOException("temporary reset")))
    }
}
