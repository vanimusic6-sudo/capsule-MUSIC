package com.nikhil.yt.ui

import com.nikhil.yt.constants.LyricsProviderOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class LyricsProviderOrderTest {
    private val eleven = listOf(
        LyricsProviderOrder.BETTER_LYRICS_PORTATO,
        LyricsProviderOrder.BETTER_LYRICS,
        LyricsProviderOrder.LRCLIB,
        LyricsProviderOrder.YOUTUBE_SYNCED,
        LyricsProviderOrder.KUGOU,
        LyricsProviderOrder.BINIMUM,
        LyricsProviderOrder.YOULYPLUS,
        LyricsProviderOrder.PAXSENIX_APPLE_MUSIC,
        LyricsProviderOrder.PAXSENIX_SPOTIFY,
        LyricsProviderOrder.PAXSENIX,
        LyricsProviderOrder.YOUTUBE,
    )

    @Test fun exactlyElevenProvidersInRequestedPriority() {
        assertEquals(eleven, LyricsProviderOrder.supportedProviders)
        assertEquals(eleven, LyricsProviderOrder.resolve(null))
        assertEquals(eleven, LyricsProviderOrder.resolve(""))
        assertEquals(11, eleven.distinct().size)
    }

    @Test fun oldFiveAndSevenSourceSettingsMigrate() {
        val five = "BETTER_LYRICS_PORTATO,SIMPMUSIC,LYRICS_PLUS,LRCLIB,YOUTUBE"
        val oldSeven = "SIMPMUSIC,PAXSENIX_APPLE_MUSIC,BETTER_LYRICS_PORTATO," +
            "LYRICS_PLUS,LRCLIB,KUGOU,YOUTUBE"
        assertEquals(eleven, LyricsProviderOrder.resolve(five))
        assertEquals(eleven, LyricsProviderOrder.resolve(oldSeven))
    }

    @Test fun retiredSourcesAreAbsentAndPlainYoutubeStaysLast() {
        assertFalse(eleven.any { it in setOf("SIMPMUSIC", "LYRICS_PLUS", "NETEASE", "LYPRIO") })
        assertEquals(LyricsProviderOrder.YOUTUBE, eleven.last())
    }

    @Test fun customElevenSourceOrderSurvivesSerialization() {
        val custom = eleven.reversed()
        assertEquals(custom, LyricsProviderOrder.resolve(LyricsProviderOrder.encode(custom)))
    }

    @Test fun implicitOldLrcLibDoesNotOverrideTheNewDefaults() {
        assertEquals(eleven, LyricsProviderOrder.resolve(null, "LRCLIB"))
        assertEquals(eleven, LyricsProviderOrder.resolve(null, "PAXSENIX_APPLE_MUSIC"))
    }
}
