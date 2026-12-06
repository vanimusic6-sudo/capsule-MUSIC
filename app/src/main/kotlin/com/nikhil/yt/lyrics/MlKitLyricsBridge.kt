/*
 * Capsule MUSIC — local translation client; no Google SDK linked into Capsule.
 * GPL-3.0. Generic, signature-checked Android IPC.
 */
package com.nikhil.yt.lyrics

import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.util.AtomicFile
import com.nikhil.yt.BuildConfig
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

internal enum class MlKitPackState { NOT_INSTALLED, MISSING, DOWNLOADING, READY, FAILED }

internal object MlKitLyricsBridge {
    val supportedBuild: Boolean
        get() = BuildConfig.BUILD_TYPE == "devRelease" || BuildConfig.BUILD_TYPE == "debug"
    private val companionPackage: String
        get() = BuildConfig.CAPSULE_RELEASE_PACKAGE + ".translator" +
            if (BuildConfig.BUILD_TYPE == "devRelease") ".dev" else ".debug"

    private val _state = MutableStateFlow(MlKitPackState.NOT_INSTALLED)
    val state = _state.asStateFlow()
    private val _modelRevision = MutableStateFlow(0L)
    val modelRevision = _modelRevision.asStateFlow()
    private val session = Mutex()

    private fun trusted(context: Context): Boolean {
        if (!supportedBuild) return false
        val pm = context.packageManager
        val provider = pm.resolveContentProvider(companionPackage + ".translation", 0)
        return provider?.packageName == companionPackage &&
            pm.checkSignatures(context.packageName, companionPackage) == PackageManager.SIGNATURE_MATCH
    }

    private fun request(context: Context, operation: String, text: String? = null): android.os.Bundle? {
        if (!trusted(context)) return null
        return context.contentResolver.call(
            Uri.parse("content://" + companionPackage + ".translation"), operation, text, null,
        )
    }

    private fun stateFrom(value: String?): MlKitPackState = when (value) {
        "READY" -> MlKitPackState.READY
        "MISSING" -> MlKitPackState.MISSING
        "BUSY" -> MlKitPackState.DOWNLOADING
        null -> MlKitPackState.NOT_INSTALLED
        else -> MlKitPackState.FAILED
    }

    private suspend fun updateState(context: Context, operation: String) = withContext(Dispatchers.IO) {
        val previous = _state.value
        _state.value = try {
            stateFrom(request(context, operation)?.getString("status"))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            MlKitPackState.FAILED
        }
        if (_state.value == MlKitPackState.READY && previous != MlKitPackState.READY) _modelRevision.value++
    }

    suspend fun refresh(context: Context) = updateState(context, "status")
    suspend fun install(context: Context) = updateState(context, "download")
    suspend fun remove(context: Context) = withContext(Dispatchers.IO) {
        session.withLock {
            updateState(context, "remove")
            if (_state.value == MlKitPackState.MISSING) {
                cacheDirectory(context).listFiles()?.filter { it.isFile }?.forEach { it.delete() }
                clearRussianTranslationCache("mlkit-en-ru-v1")
                _modelRevision.value++
            }
        }
    }

    // A hash of source and line boundaries, never a media ID. Cache only complete
    // documents, bounded to 32 files, private and excluded from backup.
    private fun cacheDirectory(context: Context) = File(context.noBackupFilesDir, "mlkit-lyrics-v1")
    private fun cacheFile(context: Context, lines: List<LyricsEntry>): File? {
        if (lines.size > 400 || lines.sumOf { it.text.length.toLong() } > 32_000) return null
        val input = JsonArray(lines.map { JsonArray(listOf(JsonPrimitive(it.text), JsonPrimitive(it.isInstrumental))) })
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toString().toByteArray(Charsets.UTF_8))
        val key = digest.joinToString("") { "%02x".format(it.toInt() and 255) }
        return File(cacheDirectory(context), "$key.json")
    }

    private fun restore(file: File, lines: List<LyricsEntry>): Boolean {
        if (!file.isFile || file.length() !in 1..128_000L) return false
        val values = runCatching {
            val data = Json.parseToJsonElement(file.readText()) as JsonArray
            require(data.size == lines.size)
            data.map { node ->
                if (node == JsonNull) null else (node as JsonPrimitive).contentOrNull
                    ?.also { require(it.length in 1..2000) }
            }
        }.getOrNull() ?: return false
        if (lines.indices.any { needsRussianTranslation(lines[it]) && values[it].isNullOrBlank() }) return false
        lines.zip(values).forEach { (entry, value) -> entry.russianTranslationFlow.value = value }
        file.setLastModified(System.currentTimeMillis())
        return true
    }

    private fun save(file: File, lines: List<LyricsEntry>) {
        val data = JsonArray(lines.map { entry ->
            entry.russianTranslationFlow.value?.let { JsonPrimitive(it) } ?: JsonNull
        }).toString().toByteArray(Charsets.UTF_8)
        if (data.size > 128_000) return
        file.parentFile?.mkdirs()
        val atomic = AtomicFile(file)
        val stream = atomic.startWrite()
        try {
            stream.write(data)
            atomic.finishWrite(stream)
        } catch (failure: Exception) {
            atomic.failWrite(stream)
            throw failure
        }
        file.parentFile?.listFiles()?.filter { it.isFile && it.name.endsWith(".json") }
            ?.sortedByDescending { it.lastModified() }?.drop(32)?.forEach { it.delete() }
    }

    suspend fun prepare(context: Context, lines: List<LyricsEntry>, preferredLineMs: Long?): RussianTranslationStatus? =
        withContext(Dispatchers.IO) {
            session.withLock {
                if (!lines.any(::needsRussianTranslation)) return@withLock RussianTranslationStatus.NOT_NEEDED
                if (!supportedBuild || !likelyEnglishLyrics(lines)) return@withLock RussianTranslationStatus.UNAVAILABLE
                val file = cacheFile(context, lines)
                if (file != null && restore(file, lines)) return@withLock RussianTranslationStatus.READY
                if (!trusted(context)) return@withLock RussianTranslationStatus.UNAVAILABLE
                val status = prepareRussianTranslationForDisplay(
                    lines, preferredLineMs, timeoutMs = 20_000L, cacheNamespace = "mlkit-en-ru-v1",
                ) { source ->
                    currentCoroutineContext().ensureActive()
                    val normalized = source.lines().joinToString("\n", transform = ::normalizeLyricTranslationSource)
                    if (normalized.toByteArray(Charsets.UTF_8).size > 2400) return@prepareRussianTranslationForDisplay ""
                    val result = request(context, "translate", normalized)
                    currentCoroutineContext().ensureActive()
                    check(result?.getString("status") == "READY") { "Local translation unavailable or paused" }
                    requireNotNull(result?.getString("text"))
                }
                if (status == RussianTranslationStatus.READY && file != null) runCatching { save(file, lines) }
                status
            }
        }
}

// Conservative initial English → Russian experiment. Do not feed arbitrary
// scripts into an English-source model. No language guesses are sent online.
internal fun likelyEnglishLyrics(lines: List<LyricsEntry>): Boolean {
    val texts = lines.filter(::needsRussianTranslation).map { it.text }
    if (texts.isEmpty() || texts.any { line ->
        line.any { it.isLetter() && Character.UnicodeScript.of(it.code) != Character.UnicodeScript.LATIN }
    }) return false
    val words = Regex("""\b(?:the|you|your|i|me|my|we|our|they|their|it|this|that|what|when|with|have|had|was|were|am|are|not|don't|can't|will|would|should|could|know|love|feel|from|and|but)\b""", RegexOption.IGNORE_CASE)
    val sample = texts.take(80).joinToString(" ").take(12_000)
    return words.findAll(sample).map { it.value.lowercase() }.distinct().take(2).count() >= 2
}
