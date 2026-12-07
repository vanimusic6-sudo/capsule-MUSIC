package com.nikhil.yt.playback

import com.nikhil.yt.innertube.models.Artist
import com.nikhil.yt.innertube.models.SongItem
import com.nikhil.yt.models.MediaMetadata
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class KaraokeSourceRouterTest {
    private val metadata = MediaMetadata("abcdefghijk", "Song", listOf(MediaMetadata.Artist(null, "Artist")), 180)
    private val cover = SongItem("lmnopqrstuv", "Artist Song Karaoke", listOf(Artist("Studio", null)), duration = 180, thumbnail = "cover")
    @Test fun selectsOneSourceAndCachesAcrossToggles() = runBlocking {
        val router = KaraokeSourceRouter { 1000L }
        assertTrue(router.changeMode(true))
        val key = requireNotNull(router.keyFor(metadata.id))
        assertEquals(key, KaraokeSourceRouter.parse(key.toString()))
        assertNull(router.selectedId(metadata.id))
        var searches = 0
        suspend fun resolve() = router.resolve(key, metadata, false, { searches++; cover }, { true })
        val first = async { resolve() }
        val second = async { resolve() }
        assertEquals(cover.id, first.await().sourceId)
        assertEquals(cover.id, second.await().sourceId)
        assertEquals(1, searches)
        assertEquals(cover.id, router.selectedId(metadata.id))
        assertFalse(router.changeMode(true))
        assertTrue(router.changeMode(false))
        assertEquals(metadata.id, router.selectedId(metadata.id))
        assertTrue(router.changeMode(true))
        val next = requireNotNull(router.keyFor(metadata.id))
        assertFalse(router.current(key))
        assertEquals(cover.id, router.resolve(next, metadata, false, { error("repeat search") }, { true }).sourceId)
        assertTrue(router.fallback(metadata.id))
        assertFalse(router.fallback(metadata.id))
        assertEquals(metadata.id, router.selectedId(metadata.id))
    }
    @Test fun staleModeCannotPublishLateSearchResult() = runBlocking {
        val router = KaraokeSourceRouter { 1000L }
        router.changeMode(true)
        val key = requireNotNull(router.keyFor(metadata.id))
        try {
            router.resolve(key, metadata, false, { router.changeMode(false); cover }, { true })
            fail("obsolete source published")
        } catch (_: CancellationException) { }
        assertEquals(metadata.id, router.selectedId(metadata.id))
    }
}
