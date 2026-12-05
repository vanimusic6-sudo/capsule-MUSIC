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
}
