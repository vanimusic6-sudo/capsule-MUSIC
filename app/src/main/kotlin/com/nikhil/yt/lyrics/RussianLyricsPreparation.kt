/*
 * Capsule MUSIC — contextual Russian lyric translation and local readings.
 * GPL-3.0. Uses the existing MIT-licensed therealbush/translator dependency.
 */
package com.nikhil.yt.lyrics

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import me.bush.translator.Language
import me.bush.translator.Translator
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private val lyricTranslator by lazy { Translator() }
private val translationCache = object : LinkedHashMap<String, List<String>>(24, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<String>>?) = size > 48
}

internal suspend fun prepareRussianReadings(lines: List<LyricsEntry>) {
    val japanese = lines.any { readingScript(it.text) == ReadingScript.JAPANESE }
    val cache = HashMap<String, String?>()
    for (line in lines) {
        currentCoroutineContext().ensureActive()
        if (line.isInstrumental || line.text.isBlank() || line.russianReadingFlow.value != null) continue
        val source = line.text
        val reading = if (cache.containsKey(source)) cache[source] else try {
            russianLyricReading(source, readingScript(source, japanese)).also { cache[source] = it }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { null }
        currentCoroutineContext().ensureActive()
        if (reading != null) line.russianReadingFlow.value = reading
    }
}

/** Reject an unalignable response rather than assigning translations to wrong times. */
internal fun alignRussianTranslation(response: String, count: Int): List<String>? {
    val lines = response.trim().lines().map { it.trim() }.filter { it.isNotEmpty() }
    if (lines.size != count || lines.any { it.length > 2000 }) return null
    return lines
}

private fun isRussianText(text: String): Boolean {
    val letters = text.filter(Char::isLetter)
    return letters.isNotEmpty() && letters.all { it in 'а'..'я' || it in 'А'..'Я' || it == 'ё' || it == 'Ё' }
}

/**
 * Only invoked after the user enables online translation. Keep requests
 * sequential and bounded; transmit lyric text only, never media/user IDs.
 * Translate neighboring lines together to retain their semantic context.
 */
internal suspend fun prepareRussianTranslation(
    lines: List<LyricsEntry>,
    translate: suspend (String) -> String = { source ->
        val result = lyricTranslator.translate(source, Language.RUSSIAN, Language.AUTO)
        // Decode JSON strings properly: the dependency's translatedText
        // accessor only unescapes newline, not quotes and Unicode escapes.
        (result.jsonData.firstOrNull() as? JsonArray).orEmpty()
            .mapNotNull { row ->
                ((row as? JsonArray)?.firstOrNull() as? JsonPrimitive)?.contentOrNull
            }.joinToString("").ifBlank { result.translatedText }
    },
) = withContext(Dispatchers.IO) {
    val eligible = lines.filter { !it.isInstrumental && it.text.isNotBlank() && it.text.length <= 500 }
    var requests = 0
    var unavailable = false
    suspend fun translateGroup(group: List<LyricsEntry>) {
        currentCoroutineContext().ensureActive()
        if (unavailable || requests >= 70 || group.all { it.russianTranslationFlow.value != null || isRussianText(it.text) }) return
        val source = group.joinToString("\n") { it.text.replace('\n', ' ') }
        val cached = synchronized(translationCache) { translationCache[source] }
        val translated = cached ?: run {
            requests++
            val result = try {
                withTimeoutOrNull(12_000L) { translate(source) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                unavailable = true
                return
            }
            if (result == null) {
                unavailable = true
                return
            }
            alignRussianTranslation(result, group.size)
                ?.also { aligned -> synchronized(translationCache) { translationCache[source] = aligned } }
        }
        currentCoroutineContext().ensureActive()
        if (translated == null) {
            // A translator may join neighboring verses. Retry smaller blocks,
            // not arbitrary reassignment of the output to lyric timestamps.
            if (group.size > 1) {
                val middle = group.size / 2
                translateGroup(group.take(middle))
                translateGroup(group.drop(middle))
            }
            return
        }
        group.zip(translated).forEach { (entry, value) ->
            if (!isRussianText(entry.text) && value != entry.text &&
                value.any { it in 'а'..'я' || it in 'А'..'Я' || it == 'ё' || it == 'Ё' })
                entry.russianTranslationFlow.value = value
        }
    }
    for (group in eligible.take(400).chunked(6)) {
        if (unavailable || requests >= 70) break
        translateGroup(group)
    }
}
