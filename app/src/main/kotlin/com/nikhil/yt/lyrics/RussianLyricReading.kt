/*
 * Capsule MUSIC — approximate Cyrillic lyric pronunciation. GPL-3.0.
 */
package com.nikhil.yt.lyrics

import android.icu.text.Transliterator
import android.os.Build
import androidx.annotation.RequiresApi
import java.text.Normalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal enum class ReadingScript { JAPANESE, KOREAN, MANDARIN, OTHER, NONE }

private fun Char.isKana() = this in '\u3040'..'\u30ff'
private fun Char.isHan() = this in '\u3400'..'\u9fff'
private fun Char.isHangul() = this in '\uac00'..'\ud7a3'
internal fun readingScript(text: String, documentHasKana: Boolean = false): ReadingScript = when {
    text.any { it.isHangul() } -> ReadingScript.KOREAN
    text.any { it.isKana() } -> ReadingScript.JAPANESE
    text.any { it.isHan() } -> if (documentHasKana) ReadingScript.JAPANESE else ReadingScript.MANDARIN
    text.any { it.isLetter() && Character.UnicodeScript.of(it.code) in setOf(
        Character.UnicodeScript.ARABIC, Character.UnicodeScript.HEBREW,
        Character.UnicodeScript.DEVANAGARI, Character.UnicodeScript.THAI,
        Character.UnicodeScript.GREEK, Character.UnicodeScript.ARMENIAN,
        Character.UnicodeScript.GEORGIAN, Character.UnicodeScript.BENGALI,
        Character.UnicodeScript.TAMIL, Character.UnicodeScript.TELUGU,
    ) } -> ReadingScript.OTHER
    else -> ReadingScript.NONE
}

private val japaneseMora = mapOf(
    "kya" to "кя", "kyu" to "кю", "kyo" to "кё",
    "gya" to "гя", "gyu" to "гю", "gyo" to "гё",
    "sha" to "ся", "shu" to "сю", "sho" to "сё",
    "cha" to "тя", "chu" to "тю", "cho" to "тё",
    "nya" to "ня", "nyu" to "ню", "nyo" to "нё",
    "hya" to "хя", "hyu" to "хю", "hyo" to "хё",
    "mya" to "мя", "myu" to "мю", "myo" to "мё",
    "rya" to "ря", "ryu" to "рю", "ryo" to "рё",
    "bya" to "бя", "byu" to "бю", "byo" to "бё",
    "pya" to "пя", "pyu" to "пю", "pyo" to "пё",
    "ja" to "дзя", "ju" to "дзю", "jo" to "дзё",
    "shi" to "си", "chi" to "ти", "tsu" to "цу", "ji" to "дзи",
    "fu" to "фу", "ya" to "я", "yu" to "ю", "yo" to "ё",
    "wa" to "ва", "wo" to "о",
)
private val latinCyrillic = mapOf(
    'a' to "а", 'b' to "б", 'c' to "к", 'd' to "д", 'e' to "э",
    'f' to "ф", 'g' to "г", 'h' to "х", 'i' to "и", 'j' to "дж",
    'k' to "к", 'l' to "л", 'm' to "м", 'n' to "н", 'o' to "о",
    'p' to "п", 'q' to "к", 'r' to "р", 's' to "с", 't' to "т",
    'u' to "у", 'v' to "в", 'w' to "в", 'x' to "кс", 'y' to "й", 'z' to "з",
)
internal fun japaneseRomajiToCyrillic(reading: String): String = buildString {
    var i = 0
    while (i < reading.length) {
        val key = (3 downTo 2).firstNotNullOfOrNull { n ->
            reading.substring(i, (i + n).coerceAtMost(reading.length))
                .takeIf { it.length == n && it in japaneseMora }
        }
        if (key != null) {
            append(japaneseMora.getValue(key)); i += key.length
        } else {
            val c = reading[i++]
            append(latinCyrillic[c.lowercaseChar()] ?: c.toString())
        }
    }
}

private val koInitial = listOf("к","кк","н","т","тт","р","м","п","пп","с","сс","","ч","чч","чх","кх","тх","пх","х")
private val koVowel = listOf("а","э","я","е","о","э","ё","е","о","ва","вэ","ве","ё","у","во","вэ","ви","ю","ы","ый","и")
private val koFinal = listOf("","к","к","к","н","н","н","т","ль","к","м","ль","ль","ль","п","ль","м","п","п","т","т","н","т","т","к","т","п","т")
private val koMoved = mapOf(1 to 0, 2 to 1, 3 to 9, 4 to 2, 5 to 12, 7 to 3, 8 to 5, 9 to 0, 10 to 6, 11 to 7, 12 to 9, 13 to 16, 14 to 17, 16 to 6, 17 to 7, 18 to 9, 19 to 9, 20 to 10, 22 to 12, 23 to 14, 24 to 15, 25 to 16, 26 to 17)
private val koClusterRemainder = mapOf(3 to "к", 5 to "н", 9 to "ль", 10 to "ль", 11 to "ль", 12 to "ль", 13 to "ль", 14 to "ль", 18 to "п")
private data class Hangul(val initial: Int, val vowel: Int, val final: Int)
private fun Char.hangul(): Hangul? = if (isHangul()) {
    val offset = code - 0xac00
    Hangul(offset / 588, offset % 588 / 28, offset % 28)
} else null

/** Common batchim liaison and nasal assimilation; not a full Korean G2P dictionary. */
internal fun koreanToCyrillic(text: String): String = buildString {
    var transferred: Int? = null
    for (i in text.indices) {
        val syllable = text[i].hangul()
        if (syllable == null) { append(text[i]); transferred = null; continue }
        val liaison = transferred != null
        val initial = transferred ?: syllable.initial
        transferred = null
        val next = text.getOrNull(i + 1)?.hangul()
        val previous = text.getOrNull(i - 1)?.hangul()
        val onset = when {
            initial == 0 && (liaison || (previous?.final ?: -1) in listOf(0, 4, 8, 16, 21)) -> "г"
            initial == 3 && (liaison || previous?.final in listOf(0, 4, 8, 16, 21)) -> "д"
            initial == 7 && (liaison || previous?.final in listOf(0, 4, 8, 16, 21)) -> "б"
            initial == 9 && syllable.vowel in listOf(2,3,6,7,12,17,20) -> "щ"
            else -> koInitial[initial]
        }
        append(onset)
        append(koVowel[syllable.vowel])
        val f = syllable.final
        if (f == 0) continue
        val ending = when {
            next?.initial == 11 && f in koMoved -> {
                // Palatalization before 이 (e.g. 같이, 굳이).
                transferred = if (next.vowel == 20 && f == 25) 14
                    else if (next.vowel == 20 && f == 7) 12
                    else koMoved[f]
                koClusterRemainder[f].orEmpty()
            }
            next?.initial == 11 && f == 27 -> ""
            next?.initial in listOf(2,6) && koFinal[f] == "к" -> "н"
            next?.initial in listOf(2,6) && koFinal[f] == "т" -> "н"
            next?.initial in listOf(2,6) && koFinal[f] == "п" -> "м"
            else -> koFinal[f]
        }
        append(ending)
    }
}

private val mandarinInitials = linkedMapOf(
    "zh" to "чж", "ch" to "ч", "sh" to "ш", "r" to "ж",
    "b" to "б", "p" to "п", "m" to "м", "f" to "ф", "d" to "д", "t" to "т",
    "n" to "н", "l" to "л", "g" to "г", "k" to "к", "h" to "х",
    "j" to "цз", "q" to "ц", "x" to "с", "z" to "цз", "c" to "ц", "s" to "с",
)
private val mandarinFinals = mapOf(
    "a" to "а", "o" to "о", "e" to "э", "ai" to "ай", "ei" to "эй", "ao" to "ао",
    "ou" to "оу", "an" to "ань", "en" to "энь", "ang" to "ан", "eng" to "эн", "ong" to "ун",
    "i" to "и", "ia" to "я", "ie" to "е", "iao" to "яо", "iu" to "ю", "ian" to "янь",
    "in" to "инь", "iang" to "ян", "ing" to "ин", "iong" to "юн",
    "u" to "у", "ua" to "уа", "uo" to "о", "uai" to "уай", "ui" to "уй", "uan" to "уань",
    "un" to "унь", "uang" to "уан", "ueng" to "уэн", "ü" to "юй", "üe" to "юэ", "üan" to "юань", "ün" to "юнь",
    "er" to "эр",
)
private val pinyinZero = mapOf(
    "yi" to "и", "ya" to "я", "ye" to "е", "yao" to "яо", "you" to "ю",
    "yan" to "янь", "yin" to "инь", "yang" to "ян", "ying" to "ин", "yong" to "юн",
    "yu" to "юй", "yue" to "юэ", "yuan" to "юань", "yun" to "юнь",
    "wu" to "у", "wa" to "ва", "wo" to "во", "wai" to "вай", "wei" to "вэй",
    "wan" to "вань", "wen" to "вэнь", "wang" to "ван", "weng" to "вэн",
)
internal fun pinyinSyllableToCyrillic(value: String): String {
    val syllable = Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD)
        .replace("u\u0308", "ü").replace(Regex("\\p{M}"), "").trimEnd { it in '1'..'5' }
    pinyinZero[syllable]?.let { return it }
    val initial = mandarinInitials.keys.firstOrNull { syllable.startsWith(it) }.orEmpty()
    var final = syllable.removePrefix(initial)
    if (initial in listOf("j", "q", "x") && final.startsWith("u")) final = "ü" + final.drop(1)
    val ending = if (final == "i" && initial in listOf("zh","ch","sh","r","z","c","s")) "ы"
        else mandarinFinals[final] ?: return value
    return mandarinInitials[initial].orEmpty() + ending
}

// Common polyphonic lyric words that a character-by-character Han-Latin
// transform can misread. Keep the dictionary small, deterministic and local.
private val mandarinPhraseReadings = linkedMapOf(
    "音乐" to "yīn yuè", "音樂" to "yīn yuè",
    "快乐" to "kuài lè", "快樂" to "kuài lè",
    "长大" to "zhǎng dà", "長大" to "zhǎng dà",
    "重新" to "chóng xīn", "重复" to "chóng fù", "重複" to "chóng fù",
    "银行" to "yín háng", "銀行" to "yín háng",
    "行走" to "xíng zǒu", "还给" to "huán gěi", "還給" to "huán gěi",
    "了解" to "liǎo jiě", "觉得" to "jué de", "覺得" to "jué de",
    "睡觉" to "shuì jiào", "睡覺" to "shuì jiào",
    "什么" to "shén me", "什麼" to "shén me",
    "谁" to "shéi", "誰" to "shéi",
)

@RequiresApi(29)
private fun mandarinReading(text: String): String {
    val converter = Transliterator.getInstance("Han-Latin")
    // Never interpret English words mixed into a Chinese chorus as pinyin.
    return Regex("[\\u3400-\\u9fff]+").replace(text) { match ->
        val han = match.value
        val pinyin = buildString {
            var start = 0
            var index = 0
            while (index < han.length) {
                val phrase = mandarinPhraseReadings.keys.firstOrNull { han.startsWith(it, index) }
                if (phrase == null) { index++; continue }
                if (index > start) append(converter.transliterate(han.substring(start, index))).append(' ')
                append(mandarinPhraseReadings.getValue(phrase)).append(' ')
                index += phrase.length
                start = index
            }
            if (start < han.length) append(converter.transliterate(han.substring(start)))
        }.trim()
        Regex("[\\p{IsLatin}\\p{M}]+[1-5]?").replace(pinyin) { pinyinSyllableToCyrillic(it.value) }
    }
}

internal suspend fun russianLyricReading(text: String, script: ReadingScript): String? = withContext(Dispatchers.Default) {
    val result = when (script) {
        ReadingScript.JAPANESE -> LyricsUtils.romanizeJapaneseForRussian(text)
        ReadingScript.KOREAN -> koreanToCyrillic(text)
        ReadingScript.MANDARIN -> if (Build.VERSION.SDK_INT >= 29) mandarinReading(text) else null
        // Other scripts need language-specific pronunciation rules. Do not
        // pretend a generic letter substitution is correct pronunciation.
        else -> null
    }
    result?.takeIf { it.isNotBlank() && it != text && it.any { ch -> ch in 'а'..'я' || ch == 'ё' } }
}
