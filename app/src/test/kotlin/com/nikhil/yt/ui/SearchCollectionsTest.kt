package com.nikhil.yt.ui

import com.nikhil.yt.innertube.models.SongItem
import com.nikhil.yt.innertube.models.Artist
import com.nikhil.yt.innertube.models.PlaylistItem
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
    @Test fun genreCollectionNeverInventsAPlaylistFromSearchRows() {
        val a = song("a", "Jazz a")
        val b = song("b", "Jazz b")
        val page = SearchSummaryPage(listOf(SearchSummary("Songs", listOf(b,a)), SearchSummary("Top result", listOf(a), true)))
        assertNull(podcastSearchIntent("jazz"))
        assertTrue(buildSearchCollection(page,null,emptyList()).isEmpty())
        assertNull(findSearchPlaylist("jazz", listOf(a,b)))
        val unrelated = PlaylistItem("PL1", "Rock", null, null, null, null, null, null)
        val matching = PlaylistItem("PL2", "Jazz classics", null, null, null, null, null, null)
        assertEquals("PL2", findSearchPlaylist("jazz", listOf(unrelated,matching))?.id)
    }
    @Test fun russianPodcastTypoIsCorrectedWithoutLosingSubject() {
        assertEquals("монеточка", podcastSearchIntent("монеточка подкачты")?.subject)
        assertEquals("монеточка подкасты", correctedPodcastQuery("монеточка подкачты"))
        assertEquals("C++", correctedPodcastQuery("C++"))
    }
    @Test fun genreAliasesAndTyposSelectRealPlaylistsAcrossScripts() {
        listOf("дипхаус", "дип хауз", "deep-house", "deep house", "дипхаусс", "dip haus").forEach {
            assertEquals(it, "deep house", searchQueryVariants(it).first())
        }
        val a = PlaylistItem("PL3", "Deep House 2026", null, null, null, null, null, null)
        val b = PlaylistItem("PL4", "Дип-хаус микс", null, null, null, null, null, null)
        val c = PlaylistItem("PL5", "Tech House", null, null, null, null, null, null)
        assertEquals(setOf("PL3","PL4"), findSearchPlaylists("дипхаус", listOf(c,a,b,a)).map { it.id }.toSet())
        assertEquals("Монеточка", searchQueryVariants("Монеточка").first())
        assertTrue(searchSubjectMatches("Монеточка", "Monetochka interview"))
        assertEquals("C++", searchQueryVariants("C++").first())
        assertEquals("drum and bass", searchQueryVariants("драм энд бейс").first())
    }
    @Test fun translatedSectionLabelsAndStructuralTopAreRecognized() {
        assertEquals(SearchSectionKind.TOP, searchSectionKind(SearchSummary("anything", emptyList(), true)))
        assertEquals(SearchSectionKind.EPISODES, searchSectionKind(SearchSummary("Эпизоды", emptyList())))
        assertEquals(SearchSectionKind.VIDEOS, searchSectionKind(SearchSummary("動画", emptyList())))
    }
}
