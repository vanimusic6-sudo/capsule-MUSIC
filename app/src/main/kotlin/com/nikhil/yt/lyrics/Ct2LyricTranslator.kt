/*
 * Capsule MUSIC — local English/Russian lyrics with native CTranslate2.
 * GPL-3.0.
 */
package com.nikhil.yt.lyrics

import android.content.Context
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.app.ActivityManager
import android.util.AtomicFile
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal object Ct2Native {
    private val loaded by lazy {
        runCatching { System.loadLibrary("capsulect2") }
            .onFailure { timber.log.Timber.w("CT2 native load failed: %s", it.javaClass.simpleName) }
            .isSuccess
    }
    fun available(): Boolean = loaded
    external fun nativeOpen(directory: String): Long
    external fun nativeTranslate(handle: Long, text: ByteArray): ByteArray
    external fun nativeClose(handle: Long)
}

private val worker by lazy {
    Executors.newSingleThreadExecutor { runnable ->
        Thread({
            runCatching { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
            runnable.run()
        }, "CapsuleLocalTranslate").apply { isDaemon = true }
    }.asCoroutineDispatcher()
}

internal object Ct2LyricTranslator {
    private fun cacheDirectory(context: Context) = File(context.noBackupFilesDir, "ct2-lyrics-v1")

    // Called only under the same model-pack lock as translation and cache writes.
    fun clearDiskCache(context: Context) {
        cacheDirectory(context).listFiles()?.filter { it.isFile }?.forEach { it.delete() }
    }

    private fun cacheFile(context: Context, lines: List<LyricsEntry>): File? {
        if (lines.size > 400 || lines.sumOf { it.text.length.toLong() } > 32_000) return null
        val input = JsonArray(lines.map {
            JsonArray(listOf(JsonPrimitive(it.text), JsonPrimitive(it.isInstrumental)))
        }).toString()
        val key = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 255) }
        return File(cacheDirectory(context), "$key.json")
    }

    private fun restore(file: File, lines: List<LyricsEntry>): Boolean {
        if (!file.isFile || file.length() !in 1..128_000L) return false
        val result = runCatching {
            val items = Json.parseToJsonElement(file.readText()) as JsonArray
            require(items.size == lines.size)
            items.map {
                if (it == JsonNull) null else (it as JsonPrimitive).contentOrNull
                    ?.also { text -> require(text.length in 1..2000) }
            }
        }.getOrNull() ?: return false
        if (lines.indices.any { needsRussianTranslation(lines[it]) && result[it].isNullOrBlank() }) return false
        lines.zip(result).forEach { (line, value) -> line.russianTranslationFlow.value = value }
        file.setLastModified(System.currentTimeMillis())
        return true
    }

    private fun save(file: File, lines: List<LyricsEntry>) {
        val encoded = JsonArray(lines.map { it.russianTranslationFlow.value?.let { text -> JsonPrimitive(text) } ?: JsonNull })
            .toString().toByteArray(Charsets.UTF_8)
        if (encoded.size > 128_000) return
        file.parentFile?.mkdirs()
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(encoded)
            atomic.finishWrite(stream)
        } catch (failure: Exception) {
            atomic.failWrite(stream)
            throw failure
        }
        file.parentFile?.listFiles()?.filter { it.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }?.drop(48)?.forEach { it.delete() }
    }

    private fun canCompute(context: Context): Boolean {
        val memory = ActivityManager.MemoryInfo()
        val am = context.getSystemService(ActivityManager::class.java) ?: return false
        am.getMemoryInfo(memory)
        if (memory.lowMemory || memory.availMem < 500_000_000L) return false
        if (Build.VERSION.SDK_INT >= 29) {
            val pm = context.getSystemService(PowerManager::class.java) ?: return false
            if (pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_SEVERE) return false
        }
        return true
    }

    suspend fun prepare(context: Context, lines: List<LyricsEntry>, currentLine: Long?): RussianTranslationStatus? =
        withTimeoutOrNull(60_000L) {
            withContext(worker) {
                val requested = lines.filter(::needsRussianTranslation)
                if (requested.isEmpty()) return@withContext RussianTranslationStatus.NOT_NEEDED
                if (!Ct2LyricPack.supported || !likelyEnglishForCt2(requested)) return@withContext RussianTranslationStatus.UNAVAILABLE
                val file = cacheFile(context, lines)
                val status = Ct2LyricPack.withModel(context) { dir ->
                    if (file != null && restore(file, lines)) return@withModel RussianTranslationStatus.READY
                    if (!canCompute(context) || !Ct2Native.available()) return@withModel RussianTranslationStatus.UNAVAILABLE
                    var handle = 0L
                    val cached = HashMap<String, String>()
                    try {
                        handle = Ct2Native.nativeOpen(dir.absolutePath)
                        check(handle != 0L)
                        val ordered = if (currentLine == null) requested else requested.sortedBy {
                            kotlin.math.abs(it.time - currentLine)
                        }
                        for (entry in ordered.take(400)) {
                            currentCoroutineContext().ensureActive()
                            if (!canCompute(context)) break
                            if (entry.russianTranslationFlow.value != null) continue
                            // Yield between lines, especially in battery saver or under thermal load.
                            val pm = context.getSystemService(PowerManager::class.java)
                            val warm = Build.VERSION.SDK_INT >= 29 &&
                                (pm?.currentThermalStatus ?: 0) >= PowerManager.THERMAL_STATUS_MODERATE
                            kotlinx.coroutines.delay(if (warm || pm?.isPowerSaveMode == true) 200L else 20L)
                            val translated = cached[entry.text] ?: run {
                                val normalized = normalizeLyricTranslationSource(entry.text).trim()
                                if (normalized.isEmpty()) return@run ""
                                val result = try {
                                    Ct2Native.nativeTranslate(handle, normalized.toByteArray(Charsets.UTF_8))
                                        .toString(Charsets.UTF_8).trim().replace('\n', ' ')
                                } catch (_: IllegalStateException) {
                                    ""
                                }
                                if (result.isBlank() || result.length > 2000 || !result.any {
                                        it in 'а'..'я' || it in 'А'..'Я' || it == 'ё' || it == 'Ё'
                                    }) "" else refineRussianLyricTranslation(entry.text, result)
                                // Empty / invalid hypotheses never go into a cache.
                            }
                            currentCoroutineContext().ensureActive()
                            if (translated.isNotEmpty()) {
                                cached[entry.text] = translated
                                entry.russianTranslationFlow.value = translated
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: LinkageError) {
                        timber.log.Timber.w("CT2 linkage failed: %s", failure.javaClass.simpleName)
                    } catch (failure: Exception) {
                        timber.log.Timber.w("CT2 inference failed: %s", failure.javaClass.simpleName)
                    } finally {
                        if (handle != 0L) runCatching { Ct2Native.nativeClose(handle) }
                    }
                    val done = requested.count { it.russianTranslationFlow.value != null }
                    when {
                        done == requested.size -> {
                            if (file != null) runCatching { save(file, lines) }
                            RussianTranslationStatus.READY
                        }
                        done > 0 -> RussianTranslationStatus.PARTIAL
                        else -> RussianTranslationStatus.UNAVAILABLE
                    }
                }
                status ?: RussianTranslationStatus.UNAVAILABLE
            }
        }
}

internal fun likelyEnglishForCt2(lines: List<LyricsEntry>): Boolean {
    val texts = lines.map { it.text }
    if (texts.isEmpty() || texts.any { line ->
        line.any { it.isLetter() && Character.UnicodeScript.of(it.code) != Character.UnicodeScript.LATIN }
    }) return false
    val words = Regex("""\b(?:the|you|your|i|me|my|we|our|they|their|it|this|that|what|when|with|have|had|was|were|am|are|not|don't|can't|will|would|should|could|know|love|feel|from|and|but)\b""", RegexOption.IGNORE_CASE)
    return words.findAll(texts.take(80).joinToString(" ").take(12_000))
        .map { it.value.lowercase() }.distinct().take(2).count() >= 2
}
