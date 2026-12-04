package com.nikhil.yt.lyrics

import org.junit.Assert.*
import org.junit.Test

class RestoredLyricsProvidersTest {
    @Test fun paxsenixAcceptsTimedPayloadsButNotErrorMessages() {
        val lrc = "[00:01.00]one\n[00:02.00]two"
        assertEquals(lrc, extractPaxsenixTimedLyrics(lrc))
        assertEquals(lrc, extractPaxsenixTimedLyrics("""{"data":{"lyrics":"[00:01.00]one\n[00:02.00]two"}}"""))
        assertNull(extractPaxsenixTimedLyrics("""{"error":"Unauthorized"}"""))
        assertNull(extractPaxsenixTimedLyrics("""{"success":false,"lyrics":"[00:01.00]one"}"""))
        assertFalse(PaxsenixLyricsProvider.isValidSessionKey("a\nb"))
    }

    @Test fun youLyPlusUnderstandsRawAndWrappedTtml() {
        val ttml = """<tt xmlns="http://www.w3.org/ns/ttml"><body><div><p begin="00:00:01.000" end="00:00:02.000">one</p></div></body></tt>"""
        assertEquals(ttml, extractYouLyPlusTtml(ttml))
        assertNull(extractYouLyPlusTtml("""{"error":"missing"}"""))
    }

    @Test fun paxsenixRejectsWrongTrackAndWrongEdition() {
        val search = """{"data":[
            {"id":"wrong","name":"Song","artistName":"Other","durationInMillis":200000},
            {"id":"live","name":"Song","artistName":"Artist","durationInMillis":215000},
            {"id":"right","name":"Song","artistName":"Artist","durationInMillis":200500}
        ]}"""
        assertEquals("right", selectPaxsenixTrack(search, "Song", "Artist", 200, PaxsenixSource.APPLE))
        assertNull(selectPaxsenixTrack(search, "Song", "Artist", 180, PaxsenixSource.SPOTIFY))
        assertNull(selectPaxsenixTrack(search, "Song", "Unrelated", 200, PaxsenixSource.APPLE))
    }

    @Test fun paxsenixStructuredTimingIsPreserved() {
        val apple = """{"content":[{"timestamp":1200,"text":[{"text":"one","timestamp":1200},{"text":"two","timestamp":1700}]}]}"""
        assertEquals("[00:01.200]<00:01.200>one <00:01.700>two", extractPaxsenixTimedLyrics(apple))
        val spotify = """{"lyrics":{"lines":[{"startTimeMs":"2000","words":"one"},{"startTimeMs":"4000","words":"two"}]}}"""
        assertEquals("[00:02.000]one\n[00:04.000]two", extractPaxsenixTimedLyrics(spotify))
        assertNull(extractPaxsenixTimedLyrics("""{"error":"Forbidden","content":[{"timestamp":1,"text":"no"}]}"""))
    }
}
