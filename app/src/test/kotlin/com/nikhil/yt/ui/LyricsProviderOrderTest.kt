package com.nikhil.yt.ui

import com.nikhil.yt.constants.LyricsProviderOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LyricsProviderOrderTest {
    private val eight = listOf(
        LyricsProviderOrder.BETTER_LYRICS_PORTATO,
        LyricsProviderOrder.BETTER_LYRICS,
        LyricsProviderOrder.LRCLIB,
        LyricsProviderOrder.YOUTUBE_SYNCED,
        LyricsProviderOrder.KUGOU,
        LyricsProviderOrder.BINIMUM,
        LyricsProviderOrder.YOULYPLUS,
        LyricsProviderOrder.YOUTUBE,
    )

    @Test fun exactlyEightProvidersInRequestedPriority() {
        assertEquals(eight, LyricsProviderOrder.supportedProviders)
        assertEquals(eight, LyricsProviderOrder.resolve(null))
        assertEquals(eight, LyricsProviderOrder.resolve(""))
        assertEquals(8, eight.distinct().size)
    }

    @Test fun oldFiveAndSevenSourceSettingsMigrate() {
        val five = "BETTER_LYRICS_PORTATO,SIMPMUSIC,LYRICS_PLUS,LRCLIB,YOUTUBE"
        val oldSeven = "SIMPMUSIC,PAXSENIX_APPLE_MUSIC,BETTER_LYRICS_PORTATO," +
            "LYRICS_PLUS,LRCLIB,KUGOU,YOUTUBE"
        assertEquals(eight, LyricsProviderOrder.resolve(five))
        assertEquals(eight, LyricsProviderOrder.resolve(oldSeven))
    }

    @Test fun retiredSourcesAreAbsentAndPlainYoutubeStaysLast() {
        assertFalse(eight.any { it in setOf("SIMPMUSIC", "LYRICS_PLUS", "NETEASE", "LYPRIO") })
        assertEquals(LyricsProviderOrder.YOUTUBE, eight.last())
    }

    @Test fun customEightSourceOrderSurvivesSerialization() {
        val custom = eight.reversed()
        assertEquals(custom, LyricsProviderOrder.resolve(LyricsProviderOrder.encode(custom)))
    }

    @Test fun implicitOldLrcLibDoesNotOverrideTheNewDefaults() {
        assertEquals(eight, LyricsProviderOrder.resolve(null, "LRCLIB"))
        assertEquals(eight, LyricsProviderOrder.resolve(null, "PAXSENIX_APPLE_MUSIC"))
    }
}
