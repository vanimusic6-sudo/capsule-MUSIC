package com.nikhil.yt.ui

import com.nikhil.yt.innertube.models.SongItem
import com.nikhil.yt.innertube.models.Artist
import com.nikhil.yt.innertube.pages.SearchSummary
import com.nikhil.yt.innertube.pages.SearchSummaryPage
import com.nikhil.yt.viewmodels.*
import org.junit.Assert.*
import org.junit.Test

class SearchCollectionsTest {
    private fun song(id: String, title: String, artist: String = "") =
        SongItem(id = id, title = title, artists = listOf(Artist(artist, null)), thumbnail = "cover")
    @Test fun episodesAreRelevantAndNotOrdinarySongs() {
        val intent = podcastSearchIntent("Монеточка подкасты")
        assertEquals("монеточка", intent?.subject)
        val matching = song("1", "Монеточка в гостях")
        val unrelated = song("2", "Чужой подкаст")
        val normalSong = song("3", "Монеточка", "Монеточка")
        val page = SearchSummaryPage(listOf(SearchSummary("Songs", listOf(normalSong))))
        assertEquals(listOf("1"), buildSearchCollection(page, intent, listOf(matching, matching, unrelated)).map { it.id })
    }
    @Test fun genreCollectionPreservesProviderRankAndDeduplicates() {
        val a = song("a", "Jazz a")
        val b = song("b", "Jazz b")
        val page = SearchSummaryPage(listOf(SearchSummary("Songs", listOf(b,a)), SearchSummary("Top result", listOf(a), true)))
        assertNull(podcastSearchIntent("jazz"))
        assertEquals(listOf("a","b"), buildSearchCollection(page,null,emptyList()).map { it.id })
    }
    @Test fun translatedSectionLabelsAndStructuralTopAreRecognized() {
        assertEquals(SearchSectionKind.TOP, searchSectionKind(SearchSummary("anything", emptyList(), true)))
        assertEquals(SearchSectionKind.EPISODES, searchSectionKind(SearchSummary("Эпизоды", emptyList())))
        assertEquals(SearchSectionKind.VIDEOS, searchSectionKind(SearchSummary("動画", emptyList())))
    }
}
