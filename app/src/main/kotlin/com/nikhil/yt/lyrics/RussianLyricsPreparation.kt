/*
 * Capsule MUSIC — contextual Russian lyric translation and local readings.
 * GPL-3.0. Uses the existing Ktor HTTP transport.
 */
package com.nikhil.yt.lyrics

import android.content.Context
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.client.statement.bodyAsText
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import timber.log.Timber
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

private val lyricTranslationClient by lazy {
    HttpClient(OkHttp) {
        followRedirects = false
        install(HttpTimeout) {
            connectTimeoutMillis = 5_000
            requestTimeoutMillis = 10_000
            socketTimeoutMillis = 8_000
        }
    }
}

/** Parse only the translated sentence fragments. Optional pronunciation and
 * dictionary fields may be missing; they must never invalidate a translation. */
internal fun parseRussianTranslationResponse(body: String): String? {
    if (body.length > 128_000) return null
    return try {
        val root = Json.parseToJsonElement(body) as? JsonArray ?: return null
        val sentences = root.firstOrNull() as? JsonArray ?: return null
        sentences.mapNotNull { row ->
            ((row as? JsonArray)?.firstOrNull() as? JsonPrimitive)?.contentOrNull
        }.joinToString("").takeIf { it.isNotBlank() }
    } catch (_: IllegalArgumentException) {
        null
    }
}

private suspend fun requestRussianTranslation(source: String): String {
    val response = lyricTranslationClient.get("https://translate.googleapis.com/translate_a/single") {
        parameter("client", "gtx")
        parameter("sl", "auto")
        parameter("tl", "ru")
        parameter("dt", "t")
        parameter("q", source)
    }
    check(response.status.isSuccess()) { "Translation HTTP ${response.status.value}" }
    return requireNotNull(parseRussianTranslationResponse(response.bodyAsText())) {
        "Invalid translation response"
    }
}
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

internal fun needsRussianTranslation(line: LyricsEntry): Boolean =
    !line.isInstrumental && line.text.length <= 500 && line.text.any(Char::isLetter) && !isRussianText(line.text)

internal fun isRussianText(text: String): Boolean {
    val letters = text.filter(Char::isLetter)
    return letters.isNotEmpty() && letters.all { it in 'а'..'я' || it in 'А'..'Я' || it == 'ё' || it == 'Ё' }
}

/**
 * Only invoked after the user enables online translation. Keep requests
 * sequential and bounded; transmit lyric text only, never media/user IDs.
 * Translate neighboring lines together to retain their semantic context.
 */
/** Bounded contextual windows, with neighbor verses included in the request
 * but never published over the owning block. Prefer punctuation or a real
 * stanza break instead of cutting every sixth line regardless of meaning.
 */
internal data class LyricTranslationBlock(
    val core: List<LyricsEntry>,
    val before: List<LyricsEntry>,
    val after: List<LyricsEntry>,
)

private const val ContextBytes = 2_400
private const val ContextLines = 18

internal fun lyricTranslationBlocks(lines: List<LyricsEntry>): List<LyricTranslationBlock> {
    val blocks = mutableListOf<LyricTranslationBlock>()
    val stanza = mutableListOf<LyricsEntry>()
    fun bytes(line: LyricsEntry) = line.text.toByteArray(Charsets.UTF_8).size + 1
    fun flush() {
        var start = 0
        while (start < stanza.size) {
            var end = start
            var size = 0
            // Reserve some room for context at the two boundaries.
            while (end < stanza.size && end - start < ContextLines &&
                (end == start || size + bytes(stanza[end]) <= ContextBytes - 300)) {
                size += bytes(stanza[end++])
            }
            if (end < stanza.size && end - start >= 8) {
                val boundary = (end - 1 downTo maxOf(start + 5, end - 4)).firstOrNull { i ->
                    stanza[i].text.trimEnd().lastOrNull() in listOf('.', '!', '?', '。', '！', '？', '…')
                }
                if (boundary != null) end = boundary + 1
            }
            val core = stanza.subList(start, end).toList()
            var remaining = ContextBytes - core.sumOf(::bytes)
            val before = mutableListOf<LyricsEntry>()
            val after = mutableListOf<LyricsEntry>()
            for (offset in 1..2) {
                stanza.getOrNull(start - offset)?.let { line ->
                    if (bytes(line) <= remaining) { before.add(0, line); remaining -= bytes(line) }
                }
                stanza.getOrNull(end + offset - 1)?.let { line ->
                    if (bytes(line) <= remaining) { after.add(line); remaining -= bytes(line) }
                }
            }
            blocks += LyricTranslationBlock(core, before, after)
            start = end
        }
        stanza.clear()
    }
    var count = 0
    for (line in lines) {
        if (line.isInstrumental || line.text.isBlank() || line.text.length > 500) {
            flush()
            continue
        }
        if (count >= 400) break
        stanza += line
        count++
    }
    flush()
    return blocks
}

internal enum class RussianTranslationStatus { NOT_NEEDED, READY, PARTIAL, UNAVAILABLE }

internal suspend fun prepareRussianTranslation(
    lines: List<LyricsEntry>,
    preferredLineMs: Long? = null,
    cacheNamespace: String = "google-v1",
    translate: suspend (String) -> String = ::requestRussianTranslation,
) = withContext(Dispatchers.IO) {
    val eligible = lines.filter { !it.isInstrumental && it.text.isNotBlank() && it.text.length <= 500 }
    var requests = 0
    var unavailable = false
    suspend fun translateGroup(
        group: List<LyricsEntry>,
        before: List<LyricsEntry> = emptyList(),
        after: List<LyricsEntry> = emptyList(),
    ) {
        currentCoroutineContext().ensureActive()
        if (unavailable || requests >= 70 || group.all { it.russianTranslationFlow.value != null || !needsRussianTranslation(it) }) return
        val window = before + group + after
        val source = window.joinToString("\n") { it.text.replace('\n', ' ') }
        val cacheKey = "$cacheNamespace\u0000$source"
        val cached = synchronized(translationCache) { translationCache[cacheKey] }
        val translated = cached ?: run {
            requests++
            val result = try {
                withTimeoutOrNull(12_000L) { translate(source) }
            } catch (cancelled: CancellationException) { throw cancelled }
            catch (_: Exception) {
                // Do not log the exception message or URL: they may contain lyrics.
                Timber.tag("LyricsTranslation").w("Translation request failed")
                unavailable = true
                return
            }
            if (result == null) {
                Timber.tag("LyricsTranslation").w("Translation request timed out")
                unavailable = true
                return
            }
            alignRussianTranslation(result, window.size)
                ?.also { aligned -> synchronized(translationCache) { translationCache[cacheKey] = aligned } }
        }
        currentCoroutineContext().ensureActive()
        if (translated == null) {
            // If the service merges verses, remove overlap first, then retry
            // smaller groups. Never guess which translated line belongs where.
            if (before.isNotEmpty() || after.isNotEmpty()) {
                translateGroup(group)
            } else if (group.size > 1) {
                val middle = group.size / 2
                translateGroup(group.take(middle))
                translateGroup(group.drop(middle))
            }
            return
        }
        group.zip(translated.subList(before.size, before.size + group.size)).forEach { (entry, value) ->
            if (needsRussianTranslation(entry) && value != entry.text &&
                value.any { it in 'а'..'я' || it in 'А'..'Я' || it == 'ё' || it == 'Ё' }) {
                // Edit on publication, including cache hits. Cache the provider's
                // raw aligned result rather than a version-specific correction.
                entry.russianTranslationFlow.value = refineRussianLyricTranslation(entry.text, value)
            }
        }
    }
    val blocks = lyricTranslationBlocks(lines).let { all ->
        if (preferredLineMs == null) all else all.sortedBy { block ->
            val first = block.core.first().time
            val last = block.core.last().time
            when {
                preferredLineMs < first -> first - preferredLineMs
                preferredLineMs > last -> preferredLineMs - last
                else -> 0L
            }
        }
    }
    for (block in blocks) {
        if (unavailable || requests >= 70) break
        translateGroup(block.core, block.before, block.after)
    }
    val foreign = eligible.filter(::needsRussianTranslation)
    val done = foreign.count { it.russianTranslationFlow.value != null }
    when {
        foreign.isEmpty() -> RussianTranslationStatus.NOT_NEEDED
        done == foreign.size -> RussianTranslationStatus.READY
        done > 0 -> RussianTranslationStatus.PARTIAL
        else -> RussianTranslationStatus.UNAVAILABLE
    }
}


/**
 * Compact and full-screen lyric hosts own separate parsed entries. Share the
 * completed document (not its mutable timing entries) and serialize preparation
 * so opening the fullscreen page cannot double the translation workload.
 * The cache is memory-only, bounded, and never stores media identifiers.
 */
private val displayTranslationMutex = Mutex()
private data class TranslationDocumentLine(val text: String, val instrumental: Boolean)
private data class TranslationDocumentKey(val engine: String, val lines: List<TranslationDocumentLine>)
private val displayTranslationCache =
    object : LinkedHashMap<TranslationDocumentKey, List<String?>>(8, 0.75f, true) {
        override fun removeEldestEntry(
            eldest: MutableMap.MutableEntry<TranslationDocumentKey, List<String?>>?,
        ) = size > 8
    }

internal suspend fun prepareRussianTranslationForDisplay(
    lines: List<LyricsEntry>,
    preferredLineMs: Long?,
    timeoutMs: Long = 18_000L,
    cacheNamespace: String = "google-v1",
    translate: suspend (String) -> String = ::requestRussianTranslation,
): RussianTranslationStatus? = withContext(Dispatchers.IO) {
    val key = if (lines.size <= 400 && lines.sumOf { it.text.length.toLong() } <= 32_000L) {
        TranslationDocumentKey(cacheNamespace, lines.map { TranslationDocumentLine(it.text, it.isInstrumental) })
    } else null
    withTimeoutOrNull(timeoutMs) {
        displayTranslationMutex.withLock {
            val cached = key?.let { displayTranslationCache[it] }
            if (cached != null) {
                currentCoroutineContext().ensureActive()
                lines.zip(cached).forEach { (line, value) ->
                    line.russianTranslationFlow.value = value
                }
                RussianTranslationStatus.READY
            } else {
                val status = prepareRussianTranslation(lines, preferredLineMs, cacheNamespace, translate)
                if (status == RussianTranslationStatus.READY && key != null) {
                    displayTranslationCache[key] = lines.map { it.russianTranslationFlow.value }
                }
                status
            }
        }
    }
}


/** Explicit engine selection: offline mode never sends text over the network.
 * Hybrid may use Google only because the user chose that mode.
 */
internal suspend fun prepareRussianTranslationForEngine(
    context: Context,
    lines: List<LyricsEntry>,
    preferredLineMs: Long?,
    engine: LyricTranslationEngine,
): RussianTranslationStatus? {
    if (engine == LyricTranslationEngine.GOOGLE) {
        return prepareRussianTranslationForDisplay(lines, preferredLineMs)
    }
    val session = BergamotLyricSession(context.applicationContext)
    var localAvailable: Boolean? = null
    val document = lines.asSequence().filter(::needsRussianTranslation)
        .take(80).joinToString("\n") { it.text }.take(12_000)
    val namespace = if (engine == LyricTranslationEngine.BERGAMOT) "bergamot-enru-2.1" else "bergamot-enru-2.1-hybrid"
    try {
        return prepareRussianTranslationForDisplay(lines, preferredLineMs, cacheNamespace = namespace) { source ->
            if (localAvailable != false) {
                try {
                    if (localAvailable == null) localAvailable = session.initialize(document)
                    if (localAvailable == true) return@prepareRussianTranslationForDisplay session.translate(source)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: LinkageError) {
                    localAvailable = false
                } catch (_: Exception) {
                    localAvailable = false
                }
            }
            check(engine == LyricTranslationEngine.HYBRID) { "Offline translation unavailable for this language or device" }
            requestRussianTranslation(source)
        }
    } finally {
        // Native handles must not leak on closing the sheet or changing song.
        withContext(NonCancellable) {
            try { session.close() } catch (_: LinkageError) { } catch (_: Exception) { }
        }
    }
}
