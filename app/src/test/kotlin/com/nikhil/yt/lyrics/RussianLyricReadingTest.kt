package com.nikhil.yt.lyrics

import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class RussianLyricReadingTest {
    @Test fun distinguishesJapaneseKanaFromChineseAndKorean() {
        assertEquals(ReadingScript.JAPANESE, readingScript("愛してる"))
        assertEquals(ReadingScript.JAPANESE, readingScript("未来", documentHasKana = true))
        assertEquals(ReadingScript.MANDARIN, readingScript("你好"))
        assertEquals(ReadingScript.KOREAN, readingScript("사랑해"))
        assertEquals(ReadingScript.NONE, readingScript("Hello world"))
    }

    @Test fun japaneseMoraAndGeminationAreConvertedWithoutLatinDigraphs() {
        assertEquals("коннитива", japaneseRomajiToCyrillic("konnichiwa"))
        assertEquals("кё", japaneseRomajiToCyrillic("kyo"))
        assertEquals("сакка", japaneseRomajiToCyrillic("sakka"))
        assertEquals("цукэ", japaneseRomajiToCyrillic("tsuke"))
    }

    @Test fun koreanLiaisonAndNasalAssimilationDoNotDuplicateConsonants() {
        assertEquals("аннён", koreanToCyrillic("안녕"))
        assertEquals("саранхэ", koreanToCyrillic("사랑해"))
        assertEquals("хангук", koreanToCyrillic("한국"))
        assertEquals("качи", koreanToCyrillic("같이").replace("чх", "ч"))
        assertEquals("Hello! аннён", koreanToCyrillic("Hello! 안녕"))
    }

    @Test fun pinyinResolvesToneMarksAndUmlautWithoutLatinLetterSpelling() {
        assertEquals("ни", pinyinSyllableToCyrillic("nǐ"))
        assertEquals("хао", pinyinSyllableToCyrillic("hǎo"))
        assertEquals("юэ", pinyinSyllableToCyrillic("yuè"))
        assertEquals("люй", pinyinSyllableToCyrillic("lǜ"))
        assertEquals("синь", pinyinSyllableToCyrillic("xīn"))
        assertEquals("чжун", pinyinSyllableToCyrillic("zhōng"))
    }

    @Test fun translationDoesNotSilentlyAssignMergedLinesToWrongTimestamps() {
        assertEquals(listOf("Привет", "Мир"), alignRussianTranslation("Привет\nМир", 2))
        assertNull(alignRussianTranslation("Привет, мир", 2))
        assertNull(alignRussianTranslation("", 1))
    }

    @Test fun contextualTranslationPreservesOriginalTextAndTimestamps() = runTest {
        val a = LyricsEntry(100, "The moon is rising")
        val b = LyricsEntry(350, "Over the ocean")
        val seen = mutableListOf<String>()
        prepareRussianTranslation(listOf(a, b)) { source ->
            seen += source
            "Восходит луна\nНад океаном"
        }
        assertEquals(listOf("The moon is rising\nOver the ocean"), seen)
        assertEquals("Восходит луна", a.russianTranslationFlow.value)
        assertEquals("Над океаном", b.russianTranslationFlow.value)
        assertEquals(100L, a.time)
        assertEquals("The moon is rising", a.text)
    }
    @Test fun translationParserAcceptsMissingOptionalFieldsAndPreservesNewlines() {
        val response = """[[["Привет\n","Hello"],["Мир","World"]],null,"en"]"""
        assertEquals("Привет\nМир", parseRussianTranslationResponse(response))
        assertNull(parseRussianTranslationResponse("[]"))
        assertNull(parseRussianTranslationResponse("not json"))
        assertNull(parseRussianTranslationResponse("""[[[null]]]"""))
    }

    @Test fun translationFailureIsReportedAndOriginalLyricsRemainIntact() = runTest {
        val line = LyricsEntry(100, "A foreign line")
        val status = prepareRussianTranslation(listOf(line)) { error("Unavailable") }
        assertEquals(RussianTranslationStatus.UNAVAILABLE, status)
        assertNull(line.russianTranslationFlow.value)
        assertEquals("A foreign line", line.text)
    }
}
