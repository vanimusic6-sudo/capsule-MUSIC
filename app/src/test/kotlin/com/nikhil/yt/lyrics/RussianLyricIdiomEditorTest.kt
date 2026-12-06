package com.nikhil.yt.lyrics

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class RussianLyricIdiomEditorTest {
    @Test fun humanInsultIsNaturalAndKeepsInstrumentalAgreement() {
        assertEquals(
            "Ты называешь меня никчёмным, пустым местом.",
            refineRussianLyricTranslation(
                "You call me good for nothing, a waste of space",
                "Ты называешь меня ни на что не годным, пустая трата места.",
            ),
        )
        assertEquals("Она — пустое место.", refineRussianLyricTranslation(
            "She's a waste of space", "Она — пустая трата места."))
        assertEquals("Ты считаешь её никчёмной.", refineRussianLyricTranslation(
            "You consider her good-for-nothing", "Ты считаешь её ни на что не годной."))
    }

    @Test fun literalPhysicalSpaceAndAlreadyNaturalTranslationsAreUntouched() {
        val literal = "Я думаю, что эта комната — пустая трата пространства."
        assertEquals(literal, refineRussianLyricTranslation("I think this room is a waste of space", literal))
        assertEquals("Ты называешь меня никчёмным, пустым местом.",
            refineRussianLyricTranslation("You call me good for nothing, a waste of space",
                "Ты называешь меня никчёмным, пустым местом."))
        assertEquals("Последняя соломинка", refineRussianLyricTranslation("The last straw in the box", "Последняя соломинка"))
        assertEquals("Я падаю ради тебя", refineRussianLyricTranslation("I'm falling down for you", "Я падаю ради тебя"))
        assertEquals("Пустая трата места", refineRussianLyricTranslation("A waste of space", "Пустая трата места"))
    }

    @Test fun contextualPhrasalVerbsAreRefinedOnlyWhenSourceMatches() {
        assertEquals("Я влюбляюсь в тебя", refineRussianLyricTranslation("I’m falling for you", "Я падаю ради тебя"))
        assertEquals("Я не могу выбросить тебя из головы", refineRussianLyricTranslation(
            "I can't get you out of my head", "Я не могу вытащить тебя из моей головы"))
        assertEquals("Это последняя капля", refineRussianLyricTranslation("That's the last straw", "Это последняя соломинка"))
        assertEquals("Я падаю ради тебя", refineRussianLyricTranslation("I jump for you", "Я падаю ради тебя"))
    }

    @Test fun publishingEditedTranslationPreservesSourceAndTiming() = runTest {
        val line = LyricsEntry(1500L, "You call me good for nothing, a waste of space")
        val status = prepareRussianTranslation(listOf(line)) {
            "Ты называешь меня ни на что не годным, пустая трата места."
        }
        assertEquals(RussianTranslationStatus.READY, status)
        assertEquals("Ты называешь меня никчёмным, пустым местом.", line.russianTranslationFlow.value)
        assertEquals(1500L, line.time)
        assertEquals("You call me good for nothing, a waste of space", line.text)
    }

    @Test fun colloquialLyricsKeepTheirIdiomaticMeaning() {
        assertEquals("Somebody should have supported you",
            normalizeLyricTranslationSource("Somebody shoulda had your back"))
        assertEquals("Maybe it was me who was messing everything up",
            normalizeLyricTranslationSource("Maybe it was me who was fucking up"))
        assertEquals("Кто-то должен был тебя поддержать",
            refineRussianLyricTranslation("Somebody shoulda had your back", "Кто-то должен был приличить тебя спиной"))
        assertEquals("Кто-то должен был тебя поддержать",
            refineRussianLyricTranslation("Somebody shoulda had your back", "Кто-то должен был прикрыть вашу спину"))
        assertEquals("Может, это я всё портил",
            refineRussianLyricTranslation("Maybe it was me who was fucking up", "Может быть, это я трахался."))
    }

    @Test fun literalAnatomicalUsesAndAlreadyGoodTranslationsArePreserved() {
        val literal = "Somebody shoulda had your back examined"
        assertEquals("Somebody should have had your back examined", normalizeLyricTranslationSource(literal))
        assertEquals("У тебя болит спина", refineRussianLyricTranslation("Your back hurts", "У тебя болит спина"))
        assertEquals("Может, это я всё испортил", refineRussianLyricTranslation(
            "Maybe it was me who was fucking up", "Может, это я всё испортил"))
    }
}
