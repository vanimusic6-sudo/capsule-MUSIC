// SPDX-License-Identifier: GPL-3.0-only
package com.nikhil.yt.lyrics

internal const val TinyContextSeparator = " / "

internal fun validTinyTranslation(value: String): Boolean =
    value.isNotBlank() && value.length <= 2000 && value.any {
        it in 'а'..'я' || it in 'А'..'Я' || it == 'ё' || it == 'Ё'
    }

/** Do not infer a missing line boundary or shift a translation to another timestamp. */
internal fun alignTinyContext(response: String, count: Int): List<String>? {
    if (count !in 2..3 || response.length > 6000) return null
    val parts = response.split('/').map { it.trim().replace('\n', ' ') }
    if (parts.size != count || !parts.all(::validTinyTranslation)) return null
    return parts
}

/** Short continuation groups only; avoid crossing a speaker or stanza boundary. */
internal fun tinyContextGroups(lines: List<LyricsEntry>): List<List<LyricsEntry>> {
    val result = mutableListOf<List<LyricsEntry>>()
    val pending = mutableListOf<LyricsEntry>()
    fun flush() {
        if (pending.isNotEmpty()) result.add(pending.toList())
        pending.clear()
    }
    var count = 0
    for (line in lines) {
        if (!needsRussianTranslation(line)) {
            flush()
            continue
        }
        if (count >= 400) break
        count++
        val previous = pending.lastOrNull()
        if (previous != null) {
            val gap = line.time - previous.time
            val boundary = previous.text.trimEnd().lastOrNull() in listOf('.', '!', '?', '…', ';', ':')
            val tooLong = pending.sumOf { it.text.length } + line.text.length > 220
            if (pending.size >= 3 || gap <= 0 || gap > 8000 || previous.agent != line.agent ||
                boundary || tooLong || '/' in previous.text || '/' in line.text) flush()
        }
        pending.add(line)
        if ('/' in line.text || line.text.length > 220) flush()
    }
    flush()
    return result
}
