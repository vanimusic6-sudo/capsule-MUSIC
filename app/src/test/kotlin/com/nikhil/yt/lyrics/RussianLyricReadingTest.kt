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

    @Test fun contextWindowsCoverEachLineExactlyOnceWithoutCrossingStanzas() {
        val verse = (0 until 24).map { LyricsEntry(it * 1000L, "A verse line number $it") }
        val breakLine = LyricsEntry(24_000L, "", isInstrumental = true)
        val chorus = (25 until 29).map { LyricsEntry(it * 1000L, "A chorus line number $it") }
        val blocks = lyricTranslationBlocks(verse + breakLine + chorus)
        assertEquals(verse + chorus, blocks.flatMap { it.core })
        assertTrue(blocks.first().after.isNotEmpty())
        assertTrue(blocks[1].before.isNotEmpty())
        assertTrue(blocks[1].after.isEmpty())
        assertTrue(blocks.last().before.isEmpty())
        assertTrue(blocks.all { (it.before + it.core + it.after).joinToString("\n") { row -> row.text }.toByteArray(Charsets.UTF_8).size <= 2400 })
    }

    @Test fun translationStartsWithCurrentVerseAndPreservesOverlappingOwnership() = runTest {
        val verse = (0 until 24).map { LyricsEntry(it * 1000L, "Context line $it") }
        val requests = mutableListOf<String>()
        val status = prepareRussianTranslation(verse, preferredLineMs = 23_000L) { source ->
            requests += source
            source.lines().joinToString("\n") { "Строка " + it.substringAfterLast(' ') }
        }
        assertEquals(RussianTranslationStatus.READY, status)
        assertTrue(requests.first().contains("Context line 23"))
        assertEquals((0 until 24).map { "Строка $it" }, verse.map { it.russianTranslationFlow.value })
    }

    @Test fun fullAndCompactSurfacesReuseCompletedTranslationWithoutSharingTimings() = runTest {
        val compact = listOf(LyricsEntry(1000L, "A shared translation document fixture"))
        val full = listOf(LyricsEntry(7000L, "A shared translation document fixture"))
        var calls = 0
        val first = prepareRussianTranslationForDisplay(compact, 1000L) {
            calls++
            "Общий перевод документа"
        }
        val second = prepareRussianTranslationForDisplay(full, 7000L) {
            calls++
            error("The completed document should be reused")
        }
        assertEquals(RussianTranslationStatus.READY, first)
        assertEquals(RussianTranslationStatus.READY, second)
        assertEquals(1, calls)
        assertEquals("Общий перевод документа", full.single().russianTranslationFlow.value)
        assertEquals(7000L, full.single().time)
        assertEquals(1000L, compact.single().time)
    }

    @Test fun partialDisplayResultIsNotTreatedAsCompletedDocument() = runTest {
        val first = listOf(LyricsEntry(0L, "An unavailable display document fixture"))
        val second = listOf(LyricsEntry(0L, "An unavailable display document fixture"))
        val unavailable = prepareRussianTranslationForDisplay(first, null) { error("Unavailable") }
        val retry = prepareRussianTranslationForDisplay(second, null) { "Теперь доступно" }
        assertEquals(RussianTranslationStatus.UNAVAILABLE, unavailable)
        assertEquals(RussianTranslationStatus.READY, retry)
        assertEquals("Теперь доступно", second.single().russianTranslationFlow.value)
    }

    @Test fun localProviderCacheCannotReuseOnlineTranslation() = runTest {
        val original = "I know you are here for the cache fixture"
        val online = listOf(LyricsEntry(10L, original))
        val local = listOf(LyricsEntry(20L, original))
        assertEquals(RussianTranslationStatus.READY,
            prepareRussianTranslationForDisplay(online, null, cacheNamespace = "test-online") { "Сетевой перевод" })
        assertEquals(RussianTranslationStatus.READY,
            prepareRussianTranslationForDisplay(local, null, cacheNamespace = "test-local") { "Локальный перевод" })
        assertEquals("Локальный перевод", local.single().russianTranslationFlow.value)
        assertEquals(20L, local.single().time)
    }

    @Test fun localEnglishDetectionRejectsNonEnglishScripts() {
        assertTrue(likelyEnglishLyrics(listOf(LyricsEntry(0L, "I know you are here"))))
        assertFalse(likelyEnglishLyrics(listOf(LyricsEntry(0L, "世界你好"))))
        assertFalse(likelyEnglishLyrics(listOf(LyricsEntry(0L, "Je suis très heureux"))))
    }
}
