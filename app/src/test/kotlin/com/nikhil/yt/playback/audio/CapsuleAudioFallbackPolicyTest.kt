package com.nikhil.yt.playback.audio

import com.nikhil.yt.innertube.YouTubeFailureKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CapsuleAudioFallbackPolicyTest {
    @Test
    fun networkDnsFailureIsSharedAndMustNotQuarantineOneClient() {
        val root = java.net.UnknownHostException("youtubei.googleapis.com")
        assertTrue(root.isSharedAudioDnsFailure())
        assertTrue(java.io.IOException("wrapped", root).isSharedAudioDnsFailure())
        assertFalse(java.net.SocketTimeoutException("read timed out").isSharedAudioDnsFailure())
        assertTrue(java.net.NoRouteToHostException("No route to host").isSharedAudioConnectivityFailure())
        assertTrue(java.io.IOException("wrapped", java.net.NoRouteToHostException("VPN route")).isSharedAudioConnectivityFailure())
        assertFalse(java.net.ConnectException("Connection refused").isSharedAudioConnectivityFailure())
        assertFalse(java.net.SocketException("Connection reset").isSharedAudioDnsFailure())
        assertFalse(IllegalArgumentException("bad cipher").isSharedAudioDnsFailure())
    }


    @Test
    fun legacySignedOutWebPlaybackKeepsBoundedFallbacks() {
        val plan =
            CapsuleAudioFallbackPolicy.profilePlan(
                primaryProfileId = CapsuleAudioFallbackPolicy.WEB_REMIX,
                priority = AudioResolvePriority.PLAYBACK,
                authenticated = false,
                isUploaded = false,
                excludedProfiles = emptySet(),
            )

        assertEquals(
            listOf(
                "WEB_REMIX",
                "VISIONOS_0_1",
            ),
            plan,
        )
        assertFalse("TVHTML5" in plan)
    }

    @Test
    fun manualOrderDrivesForegroundResolveOrder() {
        val custom =
            listOf(
                "TVHTML5_SIMPLY",
                "WEB_REMIX",
                "VISIONOS_0_1",
                "WEB_EMBEDDED_PLAYER",
                "VISIONOS",
                "WEB_CREATOR",
            )

        val plan =
            CapsuleAudioFallbackPolicy.profilePlan(
                primaryProfileId = "VISIONOS",
                priority = AudioResolvePriority.PLAYBACK,
                authenticated = false,
                isUploaded = false,
                excludedProfiles = emptySet(),
                preferredProfiles = custom,
            )

        assertEquals(custom.take(2), plan)
    }

    @Test
    fun authenticatedManualOrderIsCappedAtTwoForegroundProfiles() {
        val custom =
            listOf(
                "WEB_CREATOR",
                "TVHTML5_SIMPLY",
                "WEB_EMBEDDED_PLAYER",
                "VISIONOS_0_1",
                "VISIONOS",
                "WEB_REMIX",
            )

        val plan =
            CapsuleAudioFallbackPolicy.profilePlan(
                primaryProfileId = "VISIONOS",
                priority = AudioResolvePriority.PLAYBACK,
                authenticated = true,
                isUploaded = false,
                excludedProfiles = emptySet(),
                preferredProfiles = custom,
            )

        assertEquals(custom.take(2), plan)
    }

    @Test
    fun authenticatedWebRemixKeepsConfiguredOrderUntilEntitlementFailure() {
        val plan =
            CapsuleAudioFallbackPolicy.profilePlan(
                primaryProfileId = "WEB_REMIX",
                priority = AudioResolvePriority.PLAYBACK,
                authenticated = true,
                isUploaded = false,
                excludedProfiles = emptySet(),
                preferredProfiles =
                    listOf(
                        "WEB_REMIX",
                        "VISIONOS_0_1",
                        "WEB_EMBEDDED_PLAYER",
                        "WEB_CREATOR",
                        "TVHTML5_SIMPLY",
                    ),
            )

        assertEquals(
            listOf("WEB_REMIX", "VISIONOS_0_1"),
            plan,
        )
    }

    @Test
    fun authenticatedWebRemixDoesNotInventAnotherPreference() {
        val plan =
            CapsuleAudioFallbackPolicy.profilePlan(
                primaryProfileId = "WEB_REMIX",
                priority = AudioResolvePriority.PLAYBACK,
                authenticated = true,
                isUploaded = false,
                excludedProfiles = emptySet(),
                preferredProfiles =
                    listOf(
                        "WEB_REMIX",
                        "VISIONOS_0_1",
                        "WEB_EMBEDDED_PLAYER",
                        "TVHTML5_SIMPLY",
                    ),
            )

        assertEquals(
            listOf("WEB_REMIX", "VISIONOS_0_1"),
            plan,
        )
    }

    @Test fun entitlementFallbackRequiresAccountAndUnusedCreator() {
        assertEquals("WEB_CREATOR", CapsuleAudioFallbackPolicy.entitlementRecoveryProfile(
            authenticated = true, attemptedProfiles = setOf("WEB_REMIX"),
        ))
        assertNull(CapsuleAudioFallbackPolicy.entitlementRecoveryProfile(
            authenticated = false, attemptedProfiles = setOf("WEB_REMIX"),
        ))
        assertNull(CapsuleAudioFallbackPolicy.entitlementRecoveryProfile(
            authenticated = true, attemptedProfiles = setOf("WEB_REMIX", "WEB_CREATOR"),
        ))
    }

    @Test fun requestedFourClientOrderRemainsIntact() {
        val desired = listOf("WEB_REMIX", "TVHTML5_SIMPLY", "VISIONOS_0_1", "WEB_CREATOR")
        val plan = CapsuleAudioFallbackPolicy.profilePlan(
            "WEB_REMIX", AudioResolvePriority.PLAYBACK, true, false, emptySet(), desired,
        )
        assertEquals(desired.take(2), plan)
    }

    @Test
    fun signedOutWebRemixDoesNotInjectCreator() {
        val custom =
            listOf(
                "WEB_REMIX",
                "VISIONOS_0_1",
                "WEB_EMBEDDED_PLAYER",
                "WEB_CREATOR",
            )

        val plan =
            CapsuleAudioFallbackPolicy.profilePlan(
                primaryProfileId = "WEB_REMIX",
                priority = AudioResolvePriority.PLAYBACK,
                authenticated = false,
                isUploaded = false,
                excludedProfiles = emptySet(),
                preferredProfiles = custom,
            )

        assertEquals(custom.take(2), plan)
    }

    @Test
    fun backgroundUsesOnlyConfiguredFirstProfile() {
        val custom = listOf("WEB_REMIX", "VISIONOS_0_1", "TVHTML5_SIMPLY")
        val plan =
            CapsuleAudioFallbackPolicy.profilePlan(
                primaryProfileId = "VISIONOS",
                priority = AudioResolvePriority.PREFETCH,
                authenticated = false,
                isUploaded = false,
                excludedProfiles = emptySet(),
                preferredProfiles = custom,
            )
        assertEquals(listOf("WEB_REMIX"), plan)

        val quarantined =
            CapsuleAudioFallbackPolicy.profilePlan(
                primaryProfileId = "VISIONOS",
                priority = AudioResolvePriority.PREFETCH,
                authenticated = false,
                isUploaded = false,
                excludedProfiles = setOf("WEB_REMIX"),
                preferredProfiles = custom,
            )
        assertTrue(quarantined.isEmpty())
    }

    @Test
    fun foregroundSkipsQuarantinedClientsWithoutReorderingTheRest() {
        val plan =
            CapsuleAudioFallbackPolicy.profilePlan(
                primaryProfileId = "VISIONOS",
                priority = AudioResolvePriority.PLAYBACK,
                authenticated = false,
                isUploaded = false,
                excludedProfiles = setOf("WEB_REMIX", "WEB_CREATOR"),
                preferredProfiles =
                    listOf(
                        "WEB_REMIX",
                        "WEB_CREATOR",
                        "TVHTML5_SIMPLY",
                        "VISIONOS_0_1",
                        "WEB_EMBEDDED_PLAYER",
                    ),
            )

        assertEquals(
            listOf("TVHTML5_SIMPLY", "VISIONOS_0_1"),
            plan,
        )
    }

    @Test fun explicitDownloadsHaveBoundedFallbacksButPrefetchDoesNot() {
        val custom = listOf("WEB_REMIX", "VISIONOS_0_1", "VISIONOS", "WEB_EMBEDDED_PLAYER")
        val plan = CapsuleAudioFallbackPolicy.profilePlan(
            "WEB_REMIX", AudioResolvePriority.DOWNLOAD, false, false, setOf("WEB_REMIX"), custom,
        )
        assertEquals(custom.drop(1).take(2), plan)
        assertTrue(plan.size <= CapsuleAudioFallbackPolicy.MAX_RESOLVE_ATTEMPTS)
        val speculative = CapsuleAudioFallbackPolicy.profilePlan(
            "WEB_REMIX", AudioResolvePriority.PREFETCH, false, false, setOf("WEB_REMIX"), custom,
        )
        assertTrue(speculative.isEmpty())
    }

    @Test
    fun uploadedPlaybackKeepsOnlyUploadCompatibleProfilesInUserOrder() {
        val plan =
            CapsuleAudioFallbackPolicy.profilePlan(
                primaryProfileId = "VISIONOS",
                priority = AudioResolvePriority.PLAYBACK,
                authenticated = true,
                isUploaded = true,
                excludedProfiles = emptySet(),
                preferredProfiles =
                    listOf(
                        "TVHTML5_SIMPLY",
                        "WEB_CREATOR",
                        "VISIONOS",
                        "WEB_REMIX",
                    ),
            )

        assertEquals(listOf("WEB_CREATOR", "WEB_REMIX"), plan)
    }

    @Test
    fun fallbackPacingIsDeterministicAndRateLimitsNeverRetry() {
        assertEquals(0L, CapsuleAudioFallbackPolicy.fallbackDelayMs(YouTubeFailureKind.NONE))
        assertEquals(0L, CapsuleAudioFallbackPolicy.fallbackDelayMs(YouTubeFailureKind.UNPLAYABLE))
        assertEquals(1_000L, CapsuleAudioFallbackPolicy.fallbackDelayMs(YouTubeFailureKind.BOT_CHECK))
        assertEquals(0L, CapsuleAudioFallbackPolicy.fallbackDelayMs(YouTubeFailureKind.RATE_LIMITED))
    }

    @Test fun extraFormatCompatibilityAttemptRequiresPositivePlayableEvidence() {
        val policy = CapsuleAudioFallbackPolicy
        assertTrue(policy.formatCompatibilityFailure(YouTubeFailureKind.NONE, true, listOf("playable_response")))
        assertTrue(policy.formatCompatibilityFailure(YouTubeFailureKind.NONE, true, listOf("selection:excluded", "playable_response")))
        assertTrue(policy.formatCompatibilityFailure(YouTubeFailureKind.NONE, true, listOf("playability:OK")))
        assertFalse(policy.formatCompatibilityFailure(YouTubeFailureKind.NONE, true, emptyList()))
        assertFalse(policy.formatCompatibilityFailure(YouTubeFailureKind.NONE, true, listOf("selection:excluded")))
        for (outcome in listOf("playability:LOGIN_REQUIRED", "playability:AGE_CHECK_REQUIRED",
            "playability:ERROR", "playability:UNPLAYABLE", "request:IOException",
            "po_token_unavailable", "request_budget_exhausted", "no_playable_response", "response_shape:unknown")) {
            assertFalse(outcome, policy.formatCompatibilityFailure(
                YouTubeFailureKind.NONE, true, listOf("playable_response", outcome),
            ))
        }
        for (kind in YouTubeFailureKind.entries.filter { it != YouTubeFailureKind.NONE }) {
            assertFalse(policy.formatCompatibilityFailure(kind, true, listOf("playable_response")))
        }
        assertFalse(policy.formatCompatibilityFailure(YouTubeFailureKind.NONE, false, listOf("playable_response")))
    }

    @Test
    fun networkAndRateFailuresDoNotRotateIdentity() {
        assertTrue(CapsuleAudioFallbackPolicy.canFallbackAfter(YouTubeFailureKind.TRANSIENT))
        assertFalse(CapsuleAudioFallbackPolicy.canFallbackAfter(YouTubeFailureKind.RATE_LIMITED))
        assertFalse(CapsuleAudioFallbackPolicy.canFallbackAfter(YouTubeFailureKind.PERMANENT))
        assertFalse(CapsuleAudioFallbackPolicy.canFallbackAfter(YouTubeFailureKind.FORBIDDEN))
        assertFalse(CapsuleAudioFallbackPolicy.canFallbackAfter(YouTubeFailureKind.UNPLAYABLE))
    }

    @Test
    fun rejectedPrimaryIsSkippedForOnlyThatTracksFreshResolve() {
        val plan =
            CapsuleAudioFallbackPolicy.profilePlan(
                primaryProfileId = CapsuleAudioFallbackPolicy.WEB_REMIX,
                priority = AudioResolvePriority.PLAYBACK,
                authenticated = false,
                isUploaded = false,
                excludedProfiles = setOf(CapsuleAudioFallbackPolicy.WEB_REMIX),
            )

        assertEquals(
            listOf(
                CapsuleAudioFallbackPolicy.VISIONOS_0_1,
                CapsuleAudioFallbackPolicy.WEB_EMBEDDED,
            ),
            plan,
        )
    }
}
