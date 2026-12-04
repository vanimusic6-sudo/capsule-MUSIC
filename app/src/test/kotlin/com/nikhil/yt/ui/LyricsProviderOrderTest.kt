package com.nikhil.yt.ui

import com.nikhil.yt.constants.LyricsProviderOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LyricsProviderOrderTest {
    private val nine = listOf(
        LyricsProviderOrder.BETTER_LYRICS_PORTATO,
        LyricsProviderOrder.BETTER_LYRICS,
        LyricsProviderOrder.LRCLIB,
        LyricsProviderOrder.YOUTUBE_SYNCED,
        LyricsProviderOrder.KUGOU,
        LyricsProviderOrder.BINIMUM,
        LyricsProviderOrder.YOULYPLUS,
        LyricsProviderOrder.PAXSENIX,
        LyricsProviderOrder.YOUTUBE,
    )

    @Test fun exactlyNineProvidersInRequestedPriority() {
        assertEquals(nine, LyricsProviderOrder.supportedProviders)
        assertEquals(nine, LyricsProviderOrder.resolve(null))
        assertEquals(nine, LyricsProviderOrder.resolve(""))
        assertEquals(9, nine.distinct().size)
    }

    @Test fun oldFiveAndSevenSourceSettingsMigrate() {
        val five = "BETTER_LYRICS_PORTATO,SIMPMUSIC,LYRICS_PLUS,LRCLIB,YOUTUBE"
        val oldSeven = "SIMPMUSIC,PAXSENIX_APPLE_MUSIC,BETTER_LYRICS_PORTATO," +
            "LYRICS_PLUS,LRCLIB,KUGOU,YOUTUBE"
        assertEquals(nine, LyricsProviderOrder.resolve(five))
        assertEquals(nine, LyricsProviderOrder.resolve(oldSeven))
    }

    @Test fun retiredSourcesAreAbsentAndPlainYoutubeStaysLast() {
        assertFalse(nine.any { it in setOf("SIMPMUSIC", "LYRICS_PLUS", "NETEASE", "LYPRIO") })
        assertEquals(LyricsProviderOrder.YOUTUBE, nine.last())
    }

    @Test fun customNineSourceOrderSurvivesSerialization() {
        val custom = nine.reversed()
        assertEquals(custom, LyricsProviderOrder.resolve(LyricsProviderOrder.encode(custom)))
    }

    @Test fun implicitOldLrcLibDoesNotOverrideTheNewDefaults() {
        assertEquals(nine, LyricsProviderOrder.resolve(null, "LRCLIB"))
        assertEquals(nine, LyricsProviderOrder.resolve(null, "PAXSENIX_APPLE_MUSIC"))
    }
}
