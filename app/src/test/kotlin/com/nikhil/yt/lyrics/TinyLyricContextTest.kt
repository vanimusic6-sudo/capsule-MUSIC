package com.nikhil.yt.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TinyLyricContextTest {
    @Test fun groupsContinuationsWithoutChangingTimeOrSpeaker() {
        val lines = listOf(
            LyricsEntry(1000, "I never knew", agent = "a"),
            LyricsEntry(2000, "how much I needed you.", agent = "a"),
            LyricsEntry(3000, "I miss you", agent = "a"),
            LyricsEntry(4000, "I know", agent = "b"),
            LyricsEntry(15000, "we will be fine", agent = "b"),
        )
        assertEquals(listOf(listOf(lines[0], lines[1]), listOf(lines[2]), listOf(lines[3]), listOf(lines[4])),
            tinyContextGroups(lines))
    }

    @Test fun rejectsMissingExtraAndNonRussianSegments() {
        assertEquals(listOf("Я не знал", "как мне тебя не хватало"), alignTinyContext("Я не знал / как мне тебя не хватало", 2))
        assertNull(alignTinyContext("Я не знал как мне тебя не хватало", 2))
        assertNull(alignTinyContext("Я / не знал / тебя", 2))
        assertNull(alignTinyContext("Я не знал / English", 2))
        assertNull(alignTinyContext("Я не знал / ", 2))
    }

    @Test fun repairsOnlySpecificIdiomaticClauses() {
        assertEquals("You disappointed me when I needed your help the most.",
            normalizeLyricTranslationSource("You let me down when I needed you most."))
        assertEquals("I stay hopeful even when the world falls apart.",
            normalizeLyricTranslationSource("I keep my head up even when the world falls apart."))
        assertEquals("You let me down from the roof.", normalizeLyricTranslationSource("You let me down from the roof."))
    }
}
