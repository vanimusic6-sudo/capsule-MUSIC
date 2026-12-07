/* Capsule MUSIC — original regression tests, GPL-3.0. */
package com.nikhil.yt.viewmodels

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchStyleRegressionTest {
    @Test fun deepHouseDoesNotDependOnProviderGenreCatalogue() {
        for (query in listOf("Deep House", "deep-house", "deephouse", "дипхаус", "дип хаус")) {
            assertTrue(query, isStyleCollectionQuery(query, emptyList(), emptyList(), emptyList()))
            assertTrue(query, stylePlaylistMatches(query, "Best Deep House 2026"))
        }
    }

    @Test fun arbitraryArtistAndPodcastQueriesDoNotBecomeStyles() {
        assertFalse(isStyleCollectionQuery("Монеточка", emptyList(), emptyList(), emptyList()))
        assertFalse(isStyleCollectionQuery("Deep House podcast", emptyList(), listOf("Deep House podcast"), emptyList()))
        assertFalse(stylePlaylistMatches("Deep House", "Progressive House"))
        assertFalse(stylePlaylistMatches("Deep House", "Deep Houseboat"))
    }
}
