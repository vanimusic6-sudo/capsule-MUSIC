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

internal fun searchSubjectMatches(subject: String, text: String): Boolean {
    val original = searchWords(text).toSet()
    val latin = searchWords(searchLatin(text)).toSet()
    fun stem(word: String) = word.trimEnd('а','я','ы','и','е','у','ю','о','й')
    return searchWords(subject).all { word ->
        word in original || searchLatin(word) in latin ||
            (word.length >= 6 && word.all { it in 'а'..'я' } && stem(word).length >= 5 &&
                original.any { candidate -> candidate.all { it in 'а'..'я' } && stem(word) == stem(candidate) })
    }
}

/** Suggestions are provider-ranked. Never fabricate a genre or require title equality. */
internal fun providerSearchAlternative(query: String, suggestions: List<String>): String? =
    suggestions.asSequence().map { it.trim() }
        .firstOrNull { it.isNotBlank() && it.length <= 256 && searchFold(it) != searchFold(query) }
