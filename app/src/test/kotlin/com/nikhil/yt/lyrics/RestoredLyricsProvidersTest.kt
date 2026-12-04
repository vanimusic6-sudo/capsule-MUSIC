package com.nikhil.yt.lyrics

import org.junit.Assert.*
import org.junit.Test

class RestoredLyricsProvidersTest {
    @Test fun youLyPlusUnderstandsRawAndWrappedTtml() {
        val ttml = """<tt xmlns="http://www.w3.org/ns/ttml"><body><div><p begin="00:00:01.000" end="00:00:02.000">one</p></div></body></tt>"""
        assertEquals(ttml, extractYouLyPlusTtml(ttml))
        assertNull(extractYouLyPlusTtml("""{"error":"missing"}"""))
    }
}
