package com.nikhil.yt.constants

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LyricsProviderOrderTest {
    @Test fun eightProvidersUseRequestedOrder() {
        assertEquals(
            listOf("BETTER_LYRICS_PORTATO", "BETTER_LYRICS", "LRCLIB",
                "YOUTUBE_SYNCED", "KUGOU", "BINIMUM", "YOULYPLUS", "YOUTUBE"),
            LyricsProviderOrder.resolve(null),
        )
    }

    @Test fun oldFiveSourcePriorityMigratesWithoutRetiredProviders() {
        assertEquals(
            LyricsProviderOrder.supportedProviders,
            LyricsProviderOrder.resolve("BETTER_LYRICS_PORTATO,SIMPMUSIC,LYRICS_PLUS,LRCLIB,YOUTUBE"),
        )
        assertFalse(LyricsProviderOrder.resolve("SIMPMUSIC,YOUTUBE").contains("SIMPMUSIC"))
    }

    @Test fun aReorderedNewSetSurvivesRoundTrip() {
        val requested = listOf("YOUTUBE_SYNCED", "LRCLIB", "BETTER_LYRICS", "YOUTUBE")
        val actual = LyricsProviderOrder.resolve(requested.joinToString(","))
        assertEquals(requested, actual.take(4))
        assertEquals(LyricsProviderOrder.supportedProviders.toSet(), actual.toSet())
        assertEquals(actual, LyricsProviderOrder.resolve(LyricsProviderOrder.encode(actual)))
    }

    @Test fun oldYoutubeIdStaysPlainAndSyncedGetsSeparateId() {
        assertEquals("YOUTUBE", LyricsProviderOrder.YOUTUBE)
        assertEquals("YOUTUBE_SYNCED", LyricsProviderOrder.YOUTUBE_SYNCED)
    }
    @Test fun removedPaxsenixSourcesDoNotResetCustomOrder() {
        val actual = LyricsProviderOrder.resolve(
            "KUGOU,PAXSENIX_APPLE_MUSIC,YOULYPLUS,PAXSENIX_SPOTIFY,LRCLIB,PAXSENIX",
        )
        assertEquals(listOf("KUGOU", "YOULYPLUS", "LRCLIB"), actual.take(3))
        assertEquals(LyricsProviderOrder.supportedProviders.toSet(), actual.toSet())
        assertFalse(actual.any { it.startsWith("PAXSENIX") })
    }
}
