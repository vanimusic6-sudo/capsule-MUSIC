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

private fun insensitive(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

private fun preserveCase(match: MatchResult, replacement: String): String =
    if (match.value.firstOrNull()?.isUpperCase() == true) {
        replacement.replaceFirstChar { it.uppercaseChar() }
    } else replacement

private fun idiom(source: String, literal: String, natural: String) =
    LyricIdiomRule(insensitive(source), insensitive(literal)) { preserveCase(it, natural) }

private val humanWasteOfSpace = insensitive(
    """\b(?:you|i|he|she|they|we)\s+(?:(?:are|am|is|were|was|call|calls|called|think|thinks|thought|say|says|said)\b[^.!?\n]{0,90}|\b(?:really|just)\b[^.!?\n]{0,40})\ba\s+waste\s+of\s+space\b|\b(?:you're|i'm|he's|she's|they're|we're)\s+(?:just\s+|such\s+)?a\s+waste\s+of\s+space\b"""
)

// Keep the case already selected by the translator when it is unambiguous.
// The second alternative repairs the common nominative apposition after
// "называешь меня ...", rather than introducing a new agreement error.
private val wasteOfSpace = insensitive("""\b(?:пустая\s+трата\s+(?:места|пространства)|пустой\s+тратой\s+(?:места|пространства)|бесполезная\s+трата\s+(?:места|пространства)|бесполезной\s+тратой\s+(?:места|пространства))\b""")
private val predicativeInstrumental = insensitive(
    """\b(?:называ(?:ешь|ет|ют|ю|ем|ете|л[аи]?|ли)|счита(?:ешь|ет|ют|ю|ем|ете|л[аи]?|ли)|назва(?:л[аи]?|ли)|счёл|сочла)\s+(?:меня|тебя|его|её|ее|нас|вас|их)\b"""
)
private val rules = listOf(
    idiom("""\bfall(?:ing|s)?\s+for\s+(?:you|him|her|me|each other)\b""",
        """\bпадаю\s+(?:ради|для)\s+тебя\b""", "влюбляюсь в тебя"),
    idiom("""\bfall(?:ing|s)?\s+for\s+me\b""",
        """\bпадаешь\s+(?:ради|для)\s+меня\b""", "влюбляешься в меня"),
    idiom("""\b(?:i|we)\s+(?:can't|cannot|couldn't)\s+get\s+you\s+out\s+of\s+(?:my|our)\s+head\b""",
        """\bвытащить\s+тебя\s+из\s+(?:моей|нашей)\s+головы\b""", "выбросить тебя из головы"),
    idiom("""\b(?:once\s+in\s+a\s+blue\s+moon)\b""",
        """\b(?:один\s+раз|раз)\s+в\s+голубую\s+луну\b""", "крайне редко"),
    idiom("""\b(?:out\s+of\s+the\s+blue)\b""",
        """\bиз\s+синевы\b""", "совершенно неожиданно"),
    idiom("""\b(?:the\s+last\s+straw)\b""",
        """\bпоследняя\s+соломинка\b""", "последняя капля"),
    idiom("""\b(?:a\s+blessing\s+in\s+disguise)\b""",
        """\bблагословение\s+под\s+маской\b""", "скрытое благо"),
    idiom("""\b(?:walking|walk|walks|walked)\s+on\s+eggshells\b""",
        """\bпо\s+яичной\s+скорлупе\b""", "с крайней осторожностью"),
    idiom("""\b(?:spill|spills|spilled|spilling)\s+the\s+beans\b""",
        """\b(?:рассыпать|высыпать)\s+бобы\b""", "выдать секрет"),
    idiom("""\b(?:hit|hits|hitting)\s+the\s+road\b""",
        """\b(?:ударить|бить)\s+по\s+дороге\b""", "отправиться в путь"),
    idiom("""\b(?:let|lets|letting)\s+the\s+cat\s+out\s+of\s+the\s+bag\b""",
        """\bвыпустить\s+кот[а-я]*\s+из\s+мешка\b""", "выдать секрет"),
)

/** Edit only the translation paired with this exact source line. */
internal fun refineRussianLyricTranslation(source: String, translated: String): String {
    val normalized = source.replace('’', '\'').replace('‘', '\'')
    var result = translated
    if (humanWasteOfSpace.containsMatchIn(normalized)) {
        result = wasteOfSpace.replace(result) { match ->
            val instrumental = match.value.contains("тратой", ignoreCase = true) ||
                predicativeInstrumental.containsMatchIn(result.substring(0, match.range.first))
            preserveCase(match, if (instrumental) "пустым местом" else "пустое место")
        }
    }
    for (rule in rules) {
        if (rule.source.containsMatchIn(normalized)) {
            result = rule.literal.replace(result, rule.natural)
        }
    }
    return result
}
