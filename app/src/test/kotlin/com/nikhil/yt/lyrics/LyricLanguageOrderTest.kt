package com.nikhil.yt.lyrics

import org.junit.Assert.*
import org.junit.Test

class LyricLanguageOrderTest {
    @Test fun explicitOrderSelectsOnlyRequestedAvailableAuxiliary() {
        assertNull(primaryLyricAuxiliary(LyricLanguageOrder.ORIGINAL, "Перевод", "Чтение"))
        assertEquals("Перевод", primaryLyricAuxiliary(LyricLanguageOrder.TRANSLATION, "Перевод", "Чтение"))
        assertEquals("Чтение", primaryLyricAuxiliary(LyricLanguageOrder.PRONUNCIATION, "Перевод", "Чтение"))
    }

    @Test fun absentOrBlankAuxiliaryNeverDisplacesOriginal() {
        assertNull(primaryLyricAuxiliary(LyricLanguageOrder.TRANSLATION, null, "Чтение"))
        assertNull(primaryLyricAuxiliary(LyricLanguageOrder.TRANSLATION, "  ", "Чтение"))
        assertNull(primaryLyricAuxiliary(LyricLanguageOrder.PRONUNCIATION, "Перевод", null))
    }
    @Test fun translatedPrimaryUsesPresentationEnvelopeWithinRealLine() {
        val original = LyricsEntry(1000, "Original text", words = listOf(
            WordTimestamp("Original", 1.0, 2.0),
            WordTimestamp("text", 2.0, 3.0),
        ))
        val display = auxiliaryLyricDisplayEntry(original, "Новая строка текста", 2500L, true)
        val words = requireNotNull(display.words)
        assertEquals("Новая строка текста", display.text)
        assertEquals(listOf("Новая", "строка", "текста"), words.map { it.text })
        assertEquals(1.0, words.first().startTime, 0.00001)
        assertEquals(2.5, words.last().endTime, 0.00001)
        assertTrue(words.zipWithNext().all { (a, b) -> a.endTime <= b.startTime })
        assertEquals("Original text", original.text)
        assertEquals(3.0, original.words!!.last().endTime, 0.00001)
    }

    @Test fun unsyncedAuxiliaryDoesNotAcquireInventedTimestamps() {
        val original = LyricsEntry(0, "Original")
        assertNull(auxiliaryLyricDisplayEntry(original, "Перевод", null, false).words)
    }
}
