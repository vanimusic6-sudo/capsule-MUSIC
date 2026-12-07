package com.nikhil.yt.playback.audio

import org.junit.Assert.*
import org.junit.Test

class AudioAccessDisciplineTest {
    @Test fun wireEntitlementIsAnItemLocalVerdictNotAChallenge() {
        val login = com.nikhil.yt.innertube.YouTubeFailureKind.LOGIN_REQUIRED
        val age = com.nikhil.yt.innertube.YouTubeFailureKind.AGE_RESTRICTED
        val bot = com.nikhil.yt.innertube.YouTubeFailureKind.BOT_CHECK
        assertEquals(com.nikhil.yt.playback.PlaybackFailureKind.AUTH_REQUIRED, wireAudioEntitlement(login, false))
        assertEquals(com.nikhil.yt.playback.PlaybackFailureKind.ACCESS_RESTRICTED, wireAudioEntitlement(login, true))
        assertEquals(com.nikhil.yt.playback.PlaybackFailureKind.AGE_RESTRICTED, wireAudioEntitlement(age, true))
        assertNull(wireAudioEntitlement(bot, false))
        val wrapped = java.io.IOException("wrapper", AudioWireEntitlementException(login))
        assertEquals(login, wrapped.audioWireEntitlementOrNull()?.kind)
    }

    @Test fun explicitRefusalDoesNotBecomeARequestOnManualRetryOrAnotherTrack() {
        var now = 0L
        val policy = AudioAccessDiscipline({ now })
        policy.recordTrack("a")
        assertEquals(AudioAccessStopReason.TRACK_REFUSED, policy.stopFor("a")?.reason)
        assertNull(policy.stopFor("b"))
        now = 299_999L
        policy.recordTrack("a") // duplicate callback must not extend the quiet interval
        assertEquals(1L, policy.stopFor("a")?.remainingMs)
        now++
        assertNull(policy.stopFor("a"))
    }

    @Test fun threeRealWireRefusalsStopNewOnlineWorkAndExpireWithoutAProbe() {
        var now = 0L
        val policy = AudioAccessDiscipline({ now })
        repeat(2) { policy.recordWireRefusal(); now += 1_000L }
        assertNull(policy.stopFor())
        policy.recordWireRefusal()
        assertEquals(AudioAccessStopReason.SERVER_COOLDOWN, policy.stopFor("unrelated")?.reason)
        assertEquals(AudioCooldownOrigin.ROUTE_REFUSALS, policy.stopFor()?.cooldownOrigin)
        now += 14_999L
        policy.recordWireRefusal() // in-flight response does not endlessly extend a burst
        assertEquals(1L, policy.globalRemainingMs())
        now++
        assertNull(policy.stopFor())
    }

    @Test fun oldRefusalsDoNotCreateAFalseNetworkWideCooldown() {
        var now = 0L
        val policy = AudioAccessDiscipline({ now })
        repeat(8) { policy.recordWireRefusal(); now += 60_000L }
        assertNull(policy.stopFor())
    }

    @Test fun serverChallengeStopsBothForegroundAndBackgroundWork() {
        var now = 0L
        val policy = AudioAccessDiscipline({ now })
        policy.recordChallenge()
        assertNotNull(policy.stopFor())
        assertNotNull(policy.stopFor("a"))
        now += 120_000L
        assertNull(policy.stopFor())
    }
    @Test fun rawWireRefusalDoesNotQuarantineTheSelectedTrack() {
        val policy = AudioAccessDiscipline({ 0L })
        policy.recordWireRefusal()
        assertNull(policy.stopFor("selected"))
        assertNull(policy.stopFor("other"))
        policy.recordRateLimit("700", wallMs = 0L)
        assertEquals(AudioAccessStopReason.SERVER_COOLDOWN, policy.stopFor("selected")?.reason)
        assertEquals(700_000L, policy.globalRemainingMs())
    }

    @Test fun heuristicRefusalCooldownIsResetOnNetworkChangeButStaleResponsesAreIgnored() {
        val policy = AudioAccessDiscipline({ 0L })
        val oldRoute = policy.routeSnapshot()
        repeat(3) { policy.recordWireRefusal(oldRoute) }
        assertEquals(15_000L, policy.globalRemainingMs())
        policy.onNetworkChanged()
        assertNull(policy.stopFor())
        repeat(3) { policy.recordWireRefusal(oldRoute) }
        assertNull(policy.stopFor())
        val newRoute = policy.routeSnapshot()
        repeat(3) { policy.recordWireRefusal(newRoute) }
        assertEquals(15_000L, policy.globalRemainingMs())
    }

    @Test fun explicitServerLimitsAndTrackVerdictsSurviveNetworkHandoff() {
        val policy = AudioAccessDiscipline({ 0L })
        policy.recordTrack("restricted")
        policy.recordChallenge(retryAfter = "180", wallMs = 0L)
        policy.onNetworkChanged()
        assertEquals(180_000L, policy.globalRemainingMs())
        assertEquals(AudioCooldownOrigin.SERVER_CHALLENGE, policy.stopFor()?.cooldownOrigin)
        policy.recordRateLimit("900", wallMs = 0L)
        policy.onNetworkChanged()
        assertEquals(900_000L, policy.globalRemainingMs())
        assertEquals(AudioCooldownOrigin.SERVER_RATE_LIMIT, policy.stopFor()?.cooldownOrigin)

        val trackOnly = AudioAccessDiscipline({ 0L })
        trackOnly.recordTrack("restricted")
        trackOnly.onNetworkChanged()
        assertEquals(AudioAccessStopReason.TRACK_REFUSED, trackOnly.stopFor("restricted")?.reason)
        assertNull(trackOnly.stopFor("other"))
    }

    @Test fun routeChallengeLocalPauseDoesNotPoisonNewRouteOrAcceptLateResponses() {
        val policy = AudioAccessDiscipline({ 0L })
        val old = policy.routeSnapshot()
        assertTrue(policy.recordChallenge(old))
        assertEquals(AudioCooldownOrigin.SERVER_CHALLENGE, policy.stopFor()?.cooldownOrigin)
        policy.onNetworkChanged()
        assertNull(policy.stopFor())
        assertFalse(policy.recordChallenge(old))
        assertNull(policy.stopFor())
        assertTrue(policy.recordChallenge(policy.routeSnapshot()))
        assertNotNull(policy.stopFor())
    }

    @Test fun staleChallengeWithRetryAfterStillHonorsServerWait() {
        val policy = AudioAccessDiscipline({ 0L })
        val old = policy.routeSnapshot()
        policy.onNetworkChanged()
        assertFalse(policy.recordChallenge(old, "240", wallMs = 0L))
        assertEquals(240_000L, policy.globalRemainingMs())
    }

    @Test fun invisibleVpnExitChangeCannotRetainHeuristicForTwoMinutes() {
        var now = 0L
        val policy = AudioAccessDiscipline({ now })
        repeat(3) { policy.recordWireRefusal() }
        assertEquals(15_000L, policy.globalRemainingMs())
        now += 15_000L
        assertNull(policy.stopFor())
        policy.recordRateLimit("900", wallMs = 0L)
        now += 15_000L
        assertEquals(885_000L, policy.globalRemainingMs())
    }

    @Test fun sharedServerRateLimitStopsAudioAcrossRouteChanges() {
        var remaining = 900_000L
        val policy = AudioAccessDiscipline({ 0L }, sharedRateLimitRemainingMs = { remaining })
        assertEquals(AudioCooldownOrigin.SERVER_RATE_LIMIT, policy.stopFor("song")?.cooldownOrigin)
        policy.onNetworkChanged()
        assertEquals(900_000L, policy.globalRemainingMs())
        remaining = 0L
        assertNull(policy.stopFor("song"))
    }

    @Test fun unrelatedNumbersDoNotTriggerRateLimit() {
        assertEquals(com.nikhil.yt.innertube.YouTubeFailureKind.NONE,
            CapsulePlaybackSafety.classifyFailure(java.io.IOException("range 429 bytes")))
        assertEquals(com.nikhil.yt.innertube.YouTubeFailureKind.RATE_LIMITED,
            CapsulePlaybackSafety.classifyFailure(java.io.IOException("HTTP 429")))
    }
}
