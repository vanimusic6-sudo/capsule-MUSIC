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
        lyricTranslator.translate(source, Language.RUSSIAN, Language.AUTO).translatedText
    },
) = withContext(Dispatchers.IO) {
    val eligible = lines.filter { !it.isInstrumental && it.text.isNotBlank() && it.text.length <= 500 }
    var requests = 0
    for (group in eligible.take(400).chunked(6)) {
        currentCoroutineContext().ensureActive()
        if (group.all { it.russianTranslationFlow.value != null || isRussianText(it.text) }) continue
        val source = group.joinToString("\n") { it.text.replace('\n', ' ') }
        val cached = synchronized(translationCache) { translationCache[source] }
        val translated = cached ?: run {
            if (requests >= 70) return@withContext
            requests++
            val result = try {
                withTimeoutOrNull(12_000L) { translate(source) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) { return@withContext }
            result?.let { alignRussianTranslation(it, group.size) }
                ?.also { aligned -> synchronized(translationCache) { translationCache[source] = aligned } }
        }
        currentCoroutineContext().ensureActive()
        if (translated != null) {
            group.zip(translated).forEach { (entry, value) ->
                if (!isRussianText(entry.text) && value != entry.text && value.any { it in 'а'..'я' || it in 'А'..'Я' || it == 'ё' || it == 'Ё' })
                    entry.russianTranslationFlow.value = value
            }
        }
    }
}
