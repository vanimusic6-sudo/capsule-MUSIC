/* Capsule MUSIC — original search normalization, GPL-3.0. */
package com.nikhil.yt.viewmodels

import java.text.Normalizer
import java.util.Locale

internal fun searchFold(value: String): String =
    Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFKD)
        .replace(Regex("\\p{M}+"), "")
        .replace('ё', 'е')

private val wordPattern = Regex("[\\p{L}\\p{N}]+")
internal fun searchWords(value: String): List<String> =
    wordPattern.findAll(searchFold(value)).map { it.value }.toList()

private fun compact(value: String) = searchWords(value).joinToString("")

private val genreAliases = linkedMapOf(
    "deep house" to listOf("дип хаус", "дипхаус", "дип хауз", "дипхауз", "deep haus", "dip house", "dip haus", "deap house", "deep hous"),
    "tech house" to listOf("тек хаус", "тех хаус", "текхаус", "теххаус", "tek house"),
    "progressive house" to listOf("прогрессив хаус", "прогрессивный хаус", "прогресив хаус", "progressiv house"),
    "melodic house" to listOf("мелодик хаус", "мелодичный хаус", "melodik house"),
    "afro house" to listOf("афро хаус", "афрохаус"),
    "organic house" to listOf("органик хаус", "органический хаус"),
    "future house" to listOf("фьючер хаус", "футур хаус", "фьючерхаус"),
    "house" to listOf("хаус", "хауз", "haus"),
    "techno" to listOf("техно", "текно", "tekno"),
    "melodic techno" to listOf("мелодик техно", "мелодичное техно"),
    "drum and bass" to listOf("драм энд бейс", "драм энд бэйс", "драм н бейс", "драм н басс", "драм басс", "drum n bass", "drum bass", "dnb", "днб", "drum & bass"),
    "lo fi" to listOf("лоу фай", "ло фай", "лофай", "lofi", "low fi", "lowfi", "лоуфи"),
    "hip hop" to listOf("хип хоп", "хипхоп", "hiphop"),
    "rap" to listOf("рэп", "реп"),
    "phonk" to listOf("фонк", "фанк фонк", "fonk", "phonk"),
    "funk" to listOf("фанк", "funk"),
    "drift phonk" to listOf("дрифт фонк", "дрифтфонк"),
    "ambient" to listOf("эмбиент", "амбиент", "эмбиэнт", "ambient music"),
    "synthwave" to listOf("синтвейв", "синт вейв", "синтвейв", "synth wave", "синтвейв"),
    "retrowave" to listOf("ретровейв", "ретро вейв", "retro wave"),
    "vaporwave" to listOf("вейпорвейв", "вапорвейв", "vapor wave"),
    "downtempo" to listOf("даунтемпо", "даун темпо", "down tempo"),
    "chillout" to listOf("чиллаут", "чил аут", "чиллаут", "chill out"),
    "trance" to listOf("транс", "транc", "trans"),
    "psytrance" to listOf("пситранс", "пси транс", "psy trance"),
    "dubstep" to listOf("дабстеп", "даб степ", "dub step"),
    "hardstyle" to listOf("хардстайл", "хард стайл", "hard style"),
    "hardcore" to listOf("хардкор", "хард кор", "hard core"),
    "jazz" to listOf("джаз", "джасс", "джазз", "jaz"),
    "blues" to listOf("блюз", "блуз"),
    "rock" to listOf("рок", "рокк"),
    "metal" to listOf("метал", "металл", "метал музыка"),
    "indie rock" to listOf("инди рок", "индирок"),
    "indie pop" to listOf("инди поп", "индипоп"),
    "classical music" to listOf("классическая музыка", "классика"),
    "k pop" to listOf("кей поп", "кейпоп", "к поп", "кпоп", "kpop"),
    "j pop" to listOf("джей поп", "джейпоп", "jpop"),
    "r&b" to listOf("ар эн би", "арнби", "ритм энд блюз", "rnb", "rhythm and blues"),
    "reggae" to listOf("регги", "реггей", "регей"),
    "disco" to listOf("диско"),
    "electronic music" to listOf("электронная музыка", "электроника", "electronic"),
    "edm" to listOf("едм", "эдм"),
)

private val exactGenreAliases = buildMap<String, String> {
    genreAliases.forEach { (genre, aliases) ->
        (aliases + genre).forEach { put(compact(it), genre) }
    }
}

// One insertion, deletion, substitution or adjacent transposition; only
// unambiguous longer aliases are eligible, never arbitrary artist names.
internal fun oneSearchEdit(a: String, b: String): Boolean {
    if (a == b || kotlin.math.abs(a.length - b.length) > 1) return false
    if (a.length == b.length) {
        val diff = a.indices.filter { a[it] != b[it] }
        return diff.size == 1 || (diff.size == 2 && diff[1] == diff[0] + 1 &&
            a[diff[0]] == b[diff[1]] && a[diff[1]] == b[diff[0]])
    }
    val longer = if (a.length > b.length) a else b
    val shorter = if (a.length > b.length) b else a
    val index = shorter.indices.firstOrNull { longer[it] != shorter[it] } ?: shorter.length
    return longer.removeRange(index, index + 1) == shorter
}

internal fun knownSearchGenre(query: String): String? {
    val key = compact(query)
    exactGenreAliases[key]?.let { return it }
    if (key.length !in 7..32) return null
    return exactGenreAliases.entries.asSequence()
        .filter { (alias, _) -> alias.length >= 7 && oneSearchEdit(key, alias) }
        .map { it.value }.distinct().take(2).toList().singleOrNull()
}

private val transliteration = mapOf(
    'а' to "a", 'б' to "b", 'в' to "v", 'г' to "g", 'д' to "d", 'е' to "e",
    'ж' to "zh", 'з' to "z", 'и' to "i", 'й' to "y", 'к' to "k", 'л' to "l",
    'м' to "m", 'н' to "n", 'о' to "o", 'п' to "p", 'р' to "r", 'с' to "s",
    'т' to "t", 'у' to "u", 'ф' to "f", 'х' to "kh", 'ц' to "ts", 'ч' to "ch",
    'ш' to "sh", 'щ' to "shch", 'ъ' to "", 'ы' to "y", 'ь' to "", 'э' to "e",
    'ю' to "yu", 'я' to "ya",
)

internal fun searchLatin(value: String): String =
    searchFold(value).map { transliteration[it] ?: it.toString() }.joinToString("")

internal fun searchQueryVariants(query: String): List<String> {
    val original = correctedPodcastQuery(query.trim().replace(Regex("\\s+"), " "))
    if (original.isBlank()) return emptyList()
    val genre = knownSearchGenre(original)
    return listOfNotNull(genre, original, searchLatin(original))
        .filter { it.isNotBlank() }.distinctBy { searchFold(it) }.take(3)
}

/** Match known whole genre phrases within a title, not arbitrary substrings. */
internal fun titleMatchesGenre(title: String, genre: String): Boolean {
    val words = searchWords(title)
    return words.indices.any { start ->
        (1..minOf(5, words.size - start)).any { size ->
            exactGenreAliases[words.subList(start, start + size).joinToString("")] == genre
        }
    }
}

internal fun searchSubjectMatches(subject: String, text: String): Boolean {
    val words = searchWords(searchLatin(text)).toSet()
    return searchWords(searchLatin(subject)).all { it in words }
}
