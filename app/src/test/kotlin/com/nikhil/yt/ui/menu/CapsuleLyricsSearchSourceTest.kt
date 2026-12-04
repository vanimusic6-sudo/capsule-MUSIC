package com.nikhil.yt.ui.menu

import com.nikhil.yt.constants.LyricsProviderOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Test

class CapsuleLyricsSearchSourceTest {
    @Test fun pickerOffersEveryCurrentProviderWithDistinctNames() {
        val titles = LyricsProviderOrder.supportedProviders.map(::lyricsSearchSourceTitle)
        assertEquals(11, titles.size)
        assertEquals(11, titles.distinct().size)
        assertTrue(titles.all { !it.isNullOrBlank() })
    }

    @Test fun allSourcesArePresentedAsAnExplicitChoice() {
        assertNull(lyricsSearchSourceTitle(null)) // UI uses the localized all-sources resource.
        assertNull(lyricsSearchSourceTitle("unknown-provider"))
    }

    @Test fun youtubeTimedAndUntimedSourcesStayDistinct() {
        assertEquals("YouTube Sync", lyricsSearchSourceTitle(LyricsProviderOrder.YOUTUBE_SYNCED))
        assertEquals("YouTube Plain", lyricsSearchSourceTitle(LyricsProviderOrder.YOUTUBE))
    }
}
