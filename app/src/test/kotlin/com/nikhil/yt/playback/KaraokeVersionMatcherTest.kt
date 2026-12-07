package com.nikhil.yt.playback

import com.nikhil.yt.innertube.models.Artist
import com.nikhil.yt.innertube.models.SongItem
import com.nikhil.yt.models.MediaMetadata
import org.junit.Assert.*
import org.junit.Test

class KaraokeVersionMatcherTest {
    private val original = MediaMetadata("abcdefghijk", "Example Song", listOf(MediaMetadata.Artist(null, "Example Artist")), 200)
    private val author = Artist("Karaoke Studio", "UCabcdefghijklmnopqrstuv")
    private fun candidate(id: String = "lmnopqrstuv", title: String = "Example Artist - Example Song (Karaoke Version)", duration: Int? = 202) =
        SongItem(id, title, listOf(author), duration = duration, thumbnail = "cover")

    @Test fun displayPreservesOriginalIdentityAndArtwork() {
        val metadata = original.copy(thumbnailUrl = "original-art")
        val state = KaraokeVersionState(enabled = true, original = metadata, version = candidate())
        val display = requireNotNull(state.display(metadata))
        assertEquals(metadata.id, display.id)
        assertEquals("original-art", display.thumbnailUrl)
        assertEquals("Example Song (Karaoke)", display.title)
        assertEquals("Karaoke Studio", display.artists.single().name)
        assertEquals(metadata, state.copy(enabled = false).display(metadata))
    }
    @Test fun prefersVerifiedProducerThenTopResultAndRejectsKnownVocalRemoval() {
        val unknown = candidate("12345678901", duration = 200)
        val trusted = candidate("12345678902", duration = 206).copy(
            artists = listOf(Artist("Sing King", "UCwTRjvjVge51X-ILJ4i22ew")))
        val top = candidate("12345678903", duration = 204)
        val ai = candidate("12345678904", title = "Example Artist - Example Song Karaoke (AI generated)", duration = 200)
        assertEquals(trusted, KaraokeVersionMatcher.select(original, listOf(ai, unknown, top, trusted), false, setOf(top.id)))
        assertEquals(top, KaraokeVersionMatcher.select(original, listOf(unknown, top), false, setOf(top.id)))
        assertNull(KaraokeVersionMatcher.select(original, listOf(ai), false, setOf(ai.id)))
        val spoof = unknown.copy(artists = listOf(Artist("Sing King", author.id)))
        assertEquals(trusted, KaraokeVersionMatcher.select(original, listOf(spoof, trusted), false))
    }

    @Test fun ordinaryInstrumentalsAreExcludedEvenWhenTrustedOrTopResult() {
        val generic = candidate("12345678901", title = "Example Artist - Example Song (Instrumental Version)")
        val trusted = generic.copy(id = "12345678902", artists = listOf(Artist("Sing King", "UCwTRjvjVge51X-ILJ4i22ew")))
        val official = trusted.copy(id = "12345678903", title = "Example Artist - Example Song (Official Instrumental)")
        val unverifiedOfficial = generic.copy(title = official.title)
        val karaoke = candidate("12345678904", title = "Example Artist - Example Song (Karaoke Instrumental)")
        val removed = karaoke.copy(title = karaoke.title + " (Vocals Removed)")
        assertNull(KaraokeVersionMatcher.select(original, listOf(generic, trusted), false, setOf(generic.id, trusted.id)))
        assertNull(KaraokeVersionMatcher.select(original, listOf(unverifiedOfficial), false))
        assertEquals(official, KaraokeVersionMatcher.select(original, listOf(official), false))
        assertEquals(karaoke, KaraokeVersionMatcher.select(original, listOf(generic, karaoke), false, setOf(generic.id)))
        assertNull(KaraokeVersionMatcher.select(original, listOf(removed), false))
    }

    @Test fun mixedCreditsNeverDisplayOriginalArtists() {
        val mixed = candidate().copy(artists = listOf(Artist("Example Artist", "UC1234567890123456789012"), author))
        val chosen = requireNotNull(KaraokeVersionMatcher.select(original, listOf(mixed), false))
        assertEquals(listOf(author), chosen.artists)
        val display = KaraokeVersionState(enabled = true, original = original, version = mixed).display(original)
        assertEquals(listOf("Karaoke Studio"), display?.artists?.map { it.name })
    }

    @Test fun requiresTitleArtistDurationAndVerifiableCredit() {
        val good = candidate()
        assertEquals(good, KaraokeVersionMatcher.select(original, listOf(
            candidate("12345678901", "Other Artist - Example Song Karaoke"),
            candidate("12345678902", "Example Artist - Other Song Karaoke"),
            candidate("12345678903", duration = 280),
            candidate("12345678904", "Example Artist - Example Song Karaoke with vocals"),
            good), false))
        assertEquals("https://music.youtube.com/channel/UCabcdefghijklmnopqrstuv", KaraokeVersionMatcher.creatorUrl(good))
        assertNull(KaraokeVersionMatcher.select(original, listOf(good.copy(artists = listOf(Artist("Unknown", null)))), false))
        assertNull(KaraokeVersionMatcher.select(original, listOf(good.copy(explicit = true)), true))
        assertNull(KaraokeVersionMatcher.select(original, listOf(good.copy(id = original.id)), false))
    }
}
