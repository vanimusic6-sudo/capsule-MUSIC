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
        val matching = song("1", "Монеточка в гостях").copy(duration = 1800)
        val unrelated = song("2", "Чужой подкаст")
        val normalSong = song("3", "Монеточка", "Монеточка")
        val page = SearchSummaryPage(listOf(SearchSummary("Songs", listOf(normalSong))))
        assertEquals(listOf("1"), buildSearchCollection(page, intent, listOf(matching, matching, unrelated)).map { it.id })
    }
    @Test fun podcastRejectsMusicAndChannelOnlyMatchesButAcceptsDeclinedNames() {
        val intent = podcastSearchIntent("Монеточка подкасты")
        val interview = song("i", "Интервью с Монеточкой").copy(duration = 3600, selectedFromVideoResults = true)
        val unrelated = song("u", "Интервью другого артиста", "Монеточка").copy(duration = 3600, selectedFromVideoResults = true)
        val music = song("m", "Монеточка official music video").copy(duration = 600, selectedFromVideoResults = true)
        val short = song("s", "Монеточка").copy(duration = 150)
        assertEquals(listOf("i"), buildSearchCollection(SearchSummaryPage(emptyList()), intent, listOf(short), listOf(interview, unrelated, music)).map { it.id })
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
        assertEquals(listOf("PL1", "PL2"), findSearchPlaylists("jazz", listOf(unrelated,matching)).map { it.id })
    }
    @Test fun russianPodcastTypoIsCorrectedWithoutLosingSubject() {
        assertEquals("монеточка", podcastSearchIntent("монеточка подкачты")?.subject)
        assertEquals("монеточка подкасты", correctedPodcastQuery("монеточка подкачты"))
        assertEquals("C++", correctedPodcastQuery("C++"))
    }
    @Test fun providerSuggestionsAreNotRestrictedToLocalGenreSpellings() {
        assertEquals("deep house", providerSearchAlternative("дипхаус", listOf("дипхаус", "deep house")))
        assertEquals("новый жанр", providerSearchAlternative("новй жанр", listOf("новый жанр")))
        assertNull(providerSearchAlternative("C++", listOf("C++", "")))
        assertTrue(searchSubjectMatches("Монеточка", "Monetochka interview"))
    }
    @Test fun mixStartsFromDifferentSeedAndOnlyAppendsUniqueAvailableSongs() {
        val a = song("a", "First")
        val b = song("b", "Second")
        val blocked = song("c", "Unavailable").copy(unavailable = true)
        val explicit = song("d", "Explicit").copy(explicit = true)
        assertEquals("b", chooseSearchMixSeed(listOf(a,b), "a")?.id)
        assertEquals("a", chooseSearchMixSeed(listOf(a), "a")?.id)
        assertEquals(listOf("a","b"), appendSearchMix(listOf(a), listOf(a,b,blocked,explicit), true).map { it.id })
        assertEquals(listOf("a","b"), searchMixSeeds(listOf(a,b,blocked,a)).map { it.id })
    }
    @Test fun styleGateRejectsNamedArtistAndTrackEvenWhenCatalogMatches() {
        val artist = com.nikhil.yt.innertube.models.ArtistItem("UC1", "Монеточка", null, shuffleEndpoint = null, radioEndpoint = null)
        assertFalse(isStyleCollectionQuery("Монеточка", listOf(artist), listOf("Монеточка"), emptyList()))
        assertFalse(isStyleCollectionQuery("Монеточка", listOf(song("1", "Крошка", "Монеточка")), emptyList(), emptyList()))
        assertFalse(isStyleCollectionQuery("Крошка", listOf(song("1", "Крошка", "Монеточка")), emptyList(), emptyList()))
        assertTrue(isStyleCollectionQuery("Deep-house", emptyList(), listOf("Deep House"), emptyList()))
        assertFalse(isStyleCollectionQuery("Random words", emptyList(), listOf("Jazz"), emptyList()))
        assertFalse(isStyleCollectionQuery("Jazz podcasts", emptyList(), listOf("Jazz podcasts"), emptyList()))
    }
    @Test fun translatedSectionLabelsAndStructuralTopAreRecognized() {
        assertEquals(SearchSectionKind.TOP, searchSectionKind(SearchSummary("anything", emptyList(), true)))
        assertEquals(SearchSectionKind.EPISODES, searchSectionKind(SearchSummary("Эпизоды", emptyList())))
        assertEquals(SearchSectionKind.VIDEOS, searchSectionKind(SearchSummary("動画", emptyList())))
    }
}
