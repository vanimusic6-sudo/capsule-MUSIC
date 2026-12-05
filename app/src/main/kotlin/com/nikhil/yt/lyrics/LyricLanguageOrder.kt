package com.nikhil.yt.lyrics

/** The saved preference is stable across versions; missing auxiliary text always falls back to the original. */
enum class LyricLanguageOrder {
    ORIGINAL, TRANSLATION, PRONUNCIATION;
}

internal fun primaryLyricAuxiliary(
    order: LyricLanguageOrder,
    translation: String?,
    pronunciation: String?,
): String? = when (order) {
    LyricLanguageOrder.ORIGINAL -> null
    LyricLanguageOrder.TRANSLATION -> translation
    LyricLanguageOrder.PRONUNCIATION -> pronunciation
}?.takeIf { it.isNotBlank() }


/**
 * A presentation-only word envelope over the real line interval. Translation
 * changes word order, so these are NOT source-word timestamps. The original
 * entry and its real timings remain untouched.
 */
internal fun auxiliaryLyricDisplayEntry(
    original: LyricsEntry,
    text: String,
    nextLineMs: Long?,
    synced: Boolean,
): LyricsEntry {
    if (!synced) return original.copy(text = text, words = null)
    val start = original.time.coerceAtLeast(0L)
    val next = nextLineMs?.takeIf { it > start }
    val sourceEnd = original.words.orEmpty().maxOfOrNull { it.endTime }
        ?.takeIf { it.isFinite() && it > start / 1000.0 }
        ?.times(1000.0)?.toLong()
    val preferredEnd = sourceEnd ?: original.durationMs.takeIf { it > 0 }
        ?.let { start + it.coerceAtMost(60_000L) } ?: next ?: (start + 4_000L)
    val end = minOf(preferredEnd, next ?: Long.MAX_VALUE).coerceIn(start + 1L, start + 60_000L)
    val parts = text.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
    if (parts.isEmpty()) return original.copy(text = text, words = null)
    val weights = parts.map { it.length.coerceAtLeast(1) }
    val total = weights.sum().coerceAtLeast(1)
    var consumed = 0
    val words = parts.mapIndexed { i, part ->
        val from = start + (end - start) * consumed / total.toDouble()
        consumed += weights[i]
        val to = start + (end - start) * consumed / total.toDouble()
        WordTimestamp(part, from / 1000.0, to / 1000.0)
    }
    return original.copy(text = text, words = words, durationMs = end - start)
}
