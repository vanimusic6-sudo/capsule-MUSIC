package com.nikhil.yt.playback

import com.nikhil.yt.constants.AudioQuality
import com.nikhil.yt.constants.CapsuleVideoQuality
import org.junit.Assert.assertEquals
import org.junit.Test

class WeakRoutePlaybackPolicyTest {
    @Test fun degradesOnlyTheFailedRouteAndRestoresAfterCooldown() {
        var now = 100L
        val p = WeakRoutePlaybackPolicy({ now }, 120_000L)
        assertEquals(AudioQuality.HIGH, p.audioQuality(1L, AudioQuality.HIGH))
        p.onTransportFailure(1L)
        assertEquals(AudioQuality.LOW, p.audioQuality(1L, AudioQuality.HIGH))
        assertEquals(AudioQuality.LOW, p.audioQuality(1L, AudioQuality.AUTO))
        assertEquals(AudioQuality.AAC, p.audioQuality(1L, AudioQuality.AAC))
        assertEquals(AudioQuality.HIGH, p.audioQuality(2L, AudioQuality.HIGH))
        assertEquals(CapsuleVideoQuality.P360, p.videoQuality(1L, CapsuleVideoQuality.AUTO))
        assertEquals(CapsuleVideoQuality.P720, p.videoQuality(2L, CapsuleVideoQuality.P720))
        now += 120_000
        assertEquals(AudioQuality.HIGH, p.audioQuality(1L, AudioQuality.HIGH))
    }

    @Test fun missingNetworkDoesNotPoisonFutureRouteAndResetRestoresPreferences() {
        val p = WeakRoutePlaybackPolicy({ 100L })
        p.onTransportFailure(null)
        assertEquals(AudioQuality.HIGH, p.audioQuality(1L, AudioQuality.HIGH))
        p.onTransportFailure(1L)
        p.clear()
        assertEquals(CapsuleVideoQuality.P480, p.videoQuality(1L, CapsuleVideoQuality.P480))
    }

    @Test fun delaysAreBounded() {
        assertEquals(0L, WeakRoutePlaybackPolicy.videoRetryDelayMs(1))
        assertEquals(2_000L, WeakRoutePlaybackPolicy.videoRetryDelayMs(Int.MAX_VALUE))
        assertEquals(4_000L, WeakRoutePlaybackPolicy.downloadRetryDelayMs(Int.MAX_VALUE))
    }
}
