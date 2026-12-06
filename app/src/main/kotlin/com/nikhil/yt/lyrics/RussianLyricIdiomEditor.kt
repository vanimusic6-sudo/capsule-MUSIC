/*
 * Capsule MUSIC — conservative, source-aware lyric idiom editing.
 * Original Capsule code, GPL-3.0.
 *
 * Do not replace individual English words or blindly "improve" Russian
 * translations. A rule must recognize the English expression in context
 * AND a literal Russian rendering. No extra network requests are needed.
 */
package com.nikhil.yt.lyrics

private class LyricIdiomRule(
    val source: Regex,
    val literal: Regex,
    val natural: (MatchResult) -> String,
)

// Explicit Unicode boundaries keep Cyrillic matching identical on Android
// and JDK versions where \b defaults to ASCII word characters.
private const val UnicodeBoundary = """(?:(?<![\p{L}\p{N}_])(?=[\p{L}\p{N}_])|(?<=[\p{L}\p{N}_])(?![\p{L}\p{N}_]))"""
private fun insensitive(pattern: String) =
    Regex(pattern.replace("""\b""", UnicodeBoundary), RegexOption.IGNORE_CASE)

private fun preserveCase(match: MatchResult, replacement: String): String =
    if (match.value.firstOrNull()?.isUpperCase() == true) {
        replacement.replaceFirstChar { it.uppercaseChar() }
    } else replacement

private fun idiom(source: String, literal: String, natural: String) =
    LyricIdiomRule(insensitive(source), insensitive(literal)) { preserveCase(it, natural) }

// A human subject or object must be immediately tied to the expression.
// "I think this room is a waste of space" must remain a literal statement.
private val humanWasteOfSpace = insensitive(
    """\b(?:you|i|he|she|they|we)\s+(?:are|am|is|were|was)\s+(?:(?:just|only|really|such)\s+)*a\s+waste\s+of\s+space\b|\b(?:you're|i'm|he's|she's|they're|we're)\s+(?:(?:just|only|really|such)\s+)*a\s+waste\s+of\s+space\b|\b(?:call|calls|called|consider|considers|considered)\s+(?:me|you|him|her|us|them)\s+(?:(?:good[- ]for[- ]nothing|worthless|useless)\s*,?\s*)?a\s+waste\s+of\s+space\b"""
)
private val humanGoodForNothing = insensitive(
    """\b(?:call|calls|called|consider|considers|considered)\s+(?:me|you|him|her|us|them)\s+(?:a\s+)?good[- ]for[- ]nothing\b|\b(?:you|i|he|she|they|we)\s+(?:are|am|is|were|was)\s+(?:just\s+)?good[- ]for[- ]nothing\b|\b(?:you're|i'm|he's|she's|they're|we're)\s+(?:just\s+)?good[- ]for[- ]nothing\b"""
)
private val literalGoodForNothing = insensitive(
    """\bни\s+на\s+что\s+не\s+годн(?:ым|ой|ыми|ый|ая|ые|ое)\b"""
)
private val goodForNothingEndings = mapOf(
    "ым" to "ым", "ой" to "ой", "ыми" to "ыми", "ый" to "ый", "ая" to "ая", "ые" to "ые", "ое" to "ое",
)

// Keep the case already selected by the translator when it is unambiguous.
// The second alternative repairs the common nominative apposition after
// "называешь меня ...", rather than introducing a new agreement error.
private val wasteOfSpace = insensitive("""\b(?:пустая\s+трата\s+(?:места|пространства)|пустой\s+тратой\s+(?:места|пространства)|бесполезная\s+трата\s+(?:места|пространства)|бесполезной\s+тратой\s+(?:места|пространства))\b""")
private val predicativeInstrumental = insensitive(
    """\b(?:называ(?:ешь|ет|ют|ю|ем|ете|л[аи]?|ли)|счита(?:ешь|ет|ют|ю|ем|ете|л[аи]?|ли)|назва(?:л[аи]?|ли)|счёл|сочла)\s+(?:меня|тебя|его|её|ее|нас|вас|их)\b"""
)
private val rules = listOf(
    idiom("""\bi\s*(?:am|['’]m)?\s*fall(?:ing)?\s+for\s+you\b""",
        """\bпадаю\s+(?:ради|для)\s+тебя\b""", "влюбляюсь в тебя"),
    idiom("""\byou\s*(?:are|['’]re)?\s*fall(?:ing)?\s+for\s+me\b""",
        """\bпадаешь\s+(?:ради|для)\s+меня\b""", "влюбляешься в меня"),
    idiom("""\bi\s+(?:can't|cannot|couldn't)\s+get\s+you\s+out\s+of\s+my\s+head\b""",
        """\bвытащить\s+тебя\s+из\s+моей\s+головы\b""", "выбросить тебя из головы"),
    idiom("""\bwe\s+(?:can't|cannot|couldn't)\s+get\s+you\s+out\s+of\s+our\s+heads?\b""",
        """\bвытащить\s+тебя\s+из\s+нашей\s+головы\b""", "выбросить тебя из нашей головы"),
    idiom("""\bonce\s+in\s+a\s+blue\s+moon\b""",
        """\b(?:один\s+раз|раз)\s+в\s+голубую\s+луну\b""", "крайне редко"),
    idiom("""\bout\s+of\s+the\s+blue\s*(?:[,.!?;:]|$)""",
        """\bиз\s+синевы\b""", "совершенно неожиданно"),
    idiom("""\b(?:that's|that\s+is|this\s+is|it\s+is|it's)\s+the\s+last\s+straw\b""",
        """\bпоследняя\s+соломинка\b""", "последняя капля"),
    idiom("""\b(?:a|the)\s+blessing\s+in\s+disguise\b""",
        """\bблагословение\s+под\s+маской\b""", "скрытое благо"),
    idiom("""\b(?:can't|cannot|couldn't)\s+keep\s+(?:my|your|his|her|our|their)\s+eyes\s+off\s+you\b""",
        """\bне\s+могу\s+держать\s+глаза\s+вдали\s+от\s+тебя\b""", "не могу отвести от тебя глаз"),
)

// Expand informal contractions and disambiguate complete idiomatic phrases
// before machine translation. Preserve the original lyrics and line boundaries.
// Narrow whole-line rules avoid confusing literal "back" and "fuck" with idioms.
private val informalContractions = listOf(
    insensitive("""\bshoulda\b""") to "should have",
    insensitive("""\bcoulda\b""") to "could have",
    insensitive("""\bwoulda\b""") to "would have",
    insensitive("""\bgonna\b""") to "going to",
    insensitive("""\bwanna\b""") to "want to",
)
private val supportLine = insensitive(
    """^\s*(somebody|someone|nobody|no one|i|you|he|she|we|they)\s+(should|could|would)\s+have\s+had\s+(your|my|his|her|our|their)\s+back([.!?]?)\s*$"""
)
private val failureLine = insensitive(
    """^\s*(maybe\s+)?it\s+was\s+me\s+who\s+was\s+fucking\s+up([.!?]?)\s*$"""
)

// Complete clauses with unambiguous idiomatic meanings, not a general word dictionary.
private val disappointedWhenNeeded = insensitive(
    """^\s*you\s+let\s+me\s+down\s+when\s+i\s+needed\s+you\s+(?:the\s+)?most([.!?]?)\s*$"""
)
private val stayHopefulDespiteAdversity = insensitive(
    """^\s*i\s+keep\s+my\s+head\s+up\s+even\s+when\s+the\s+world\s+falls\s+apart([.!?]?)\s*$"""
)

private fun normalizeLyricContractionsOnly(source: String): String {
    var result = source.replace('’', '\'').replace('‘', '\'')
    for ((pattern, replacement) in informalContractions) {
        result = pattern.replace(result) { preserveCase(it, replacement) }
    }
    return result
}

internal fun normalizeLyricTranslationSource(source: String): String {
    val result = normalizeLyricContractionsOnly(source)
    disappointedWhenNeeded.matchEntire(result)?.let { return "You disappointed me when I needed your help the most" + it.groupValues[1] }
    stayHopefulDespiteAdversity.matchEntire(result)?.let { return "I stay hopeful even when the world falls apart" + it.groupValues[1] }
    supportLine.matchEntire(result)?.let { match ->
        val objectPronoun = when (match.groupValues[3].lowercase()) {
            "your" -> "you"
            "my" -> "me"
            "his" -> "him"
            "her" -> "her"
            "our" -> "us"
            "their" -> "them"
            else -> return result
        }
        return "${match.groupValues[1]} ${match.groupValues[2]} have supported $objectPronoun${match.groupValues[4]}"
    }
    // The phrasal verb denotes failure, not sex. Preserve its intensity in
    // Russian post-editing when the provider renders the original literally.
    if (failureLine.matches(result)) {
        return result.replace(insensitive("""\bfucking\s+up\b"""), "messing everything up")
    }
    return result
}

/** Edit only the translation paired with this exact source line. */
internal fun refineRussianLyricTranslation(source: String, translated: String): String {
    val normalized = source.replace('’', '\'').replace('‘', '\'')
    var result = translated
    // Repair the reported literal outcomes even if a provider ignores the
    // source normalization. Only complete source phrases qualify.
    if (supportLine.matches(normalizeLyricContractionsOnly(normalized)) &&
        insensitive("""\b(?:спин[а-яё]*|прикры[а-яё]*)\b""").containsMatchIn(translated)) {
        val match = supportLine.matchEntire(normalizeLyricContractionsOnly(normalized))!!
        if (match.groupValues[1].lowercase() in setOf("somebody", "someone") &&
            match.groupValues[2].equals("should", true) &&
            match.groupValues[3].equals("your", true)) {
            return "Кто-то должен был тебя поддержать" + match.groupValues[4]
        }
    }
    if (failureLine.matches(normalized) &&
        insensitive("""\b(?:трах[а-яё]*|еб[а-яё]*|ёб[а-яё]*)\b""").containsMatchIn(translated)) {
        return (if (normalized.trimStart().startsWith("maybe", true)) "Может, это я всё портил" else "Это я всё портил") +
            failureLine.matchEntire(normalized)!!.groupValues[2]
    }
    if (humanWasteOfSpace.containsMatchIn(normalized)) {
        result = wasteOfSpace.replace(result) { match ->
            val instrumental = match.value.contains("тратой", ignoreCase = true) ||
                predicativeInstrumental.containsMatchIn(result.substring(0, match.range.first))
            preserveCase(match, if (instrumental) "пустым местом" else "пустое место")
        }
    }
    if (humanGoodForNothing.containsMatchIn(normalized)) {
        result = literalGoodForNothing.replace(result) { match ->
            val ending = goodForNothingEndings.keys.sortedByDescending { it.length }
                .firstOrNull { match.value.endsWith(it, ignoreCase = true) }
            if (ending == null) match.value
            else preserveCase(match, "никчёмн" + goodForNothingEndings.getValue(ending))
        }
    }
    for (rule in rules) {
        if (rule.source.containsMatchIn(normalized)) {
            result = rule.literal.replace(result, rule.natural)
        }
    }
    return result
}
