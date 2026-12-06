/*
 * Capsule MUSIC — local English/Russian lyrics with OPUS-MT Tiny with LiteRT.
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
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.intOrNull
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
        runCatching { System.loadLibrary("capsulespm") }
            .onFailure { timber.log.Timber.w("CT2 native load failed: %s", it.javaClass.simpleName) }
            .isSuccess
    }
    fun available(): Boolean = loaded
    external fun nativeOpen(directory: String): Long
    external fun nativeEncode(handle: Long, text: ByteArray): ByteArray
    external fun nativeDecode(handle: Long, pieces: ByteArray): ByteArray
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

// Model-specific Marian vocabulary mapping; segmentation and detokenization
// are performed by the upstream SentencePiece library, not by Capsule.
private class TinyTokenizer(
    private val handle: Long,
    private val vocabulary: Map<String, Int>,
    private val inverse: Array<String>,
) : AutoCloseable {
    val unknown = requireNotNull(vocabulary["<unk>"])
    companion object {
        const val EOS = 0
        const val PAD = 32000
        const val VOCAB_SIZE = 32001
        fun load(spm: File, vocab: File): TinyTokenizer {
            require(spm.length() in 1..2_000_000L && vocab.length() in 1..3_000_000L)
            val parsed = Json.parseToJsonElement(vocab.readText()) as JsonObject
            require(parsed.size == VOCAB_SIZE)
            val map = HashMap<String, Int>(VOCAB_SIZE)
            val inverse = Array(VOCAB_SIZE) { "" }
            for ((piece, value) in parsed) {
                val id = requireNotNull(value.jsonPrimitive.intOrNull)
                require(id in inverse.indices && inverse[id].isEmpty() && piece.isNotEmpty() && '\u0000' !in piece)
                inverse[id] = piece
                map[piece] = id
            }
            require(map["</s>"] == EOS && map["<pad>"] == PAD && map["<unk>"] != null)
            val handle = Ct2Native.nativeOpen(spm.absolutePath)
            check(handle != 0L)
            return TinyTokenizer(handle, map, inverse)
        }
    }
    fun encode(text: String): List<Int> {
        if (text.isBlank() || text.toByteArray(Charsets.UTF_8).size > 2400 || '\u0000' in text) return emptyList()
        val pieces = Ct2Native.nativeEncode(handle, text.toByteArray(Charsets.UTF_8))
            .toString(Charsets.UTF_8).split('\u0000').filter { it.isNotEmpty() }
        return pieces.map { vocabulary[it] ?: unknown } + EOS
    }
    fun decode(ids: List<Int>): String {
        val pieces = ids.joinToString("\u0000") { inverse[it] }
        return Ct2Native.nativeDecode(handle, pieces.toByteArray(Charsets.UTF_8)).toString(Charsets.UTF_8)
    }
    override fun close() = Ct2Native.nativeClose(handle)
}

private const val InputLength = 256
private const val HiddenSize = 256
private const val MaximumOutputTokens = 96
private const val MaskValue = -1e9f

private fun buffer(bytes: Int): ByteBuffer =
    ByteBuffer.allocateDirect(bytes).order(ByteOrder.nativeOrder())

/**
 * Static three-signature model contract (encode, prefill, decode).
 * Buffers are owned by one session, reused for every row, and never shared
 * with another interpreter or the playback thread.
 */
private class OpusInference private constructor(
    private val runtime: Interpreter,
    private val tokenizer: TinyTokenizer,
) : AutoCloseable {
    companion object {
        fun open(directory: File): OpusInference {
            val tokenizer = TinyTokenizer.load(
                File(directory, "source.spm"), File(directory, "vocab.json"),
            )
            try {
                val interpreter = Interpreter(File(directory, "model.tflite"),
                    Interpreter.Options().setNumThreads(1).setUseXNNPACK(true))
                try { return OpusInference(interpreter, tokenizer) }
                catch (failure: Throwable) { interpreter.close(); throw failure }
            } catch (failure: Throwable) { tokenizer.close(); throw failure }
        }
    }

    private val caches = runtime.getSignatureInputs("prefill").filter {
        it.contains("self_attn_kv_cache") || it.contains("cross_attn_kv_cache")
    }.sorted()
    private val inputTokens = buffer(InputLength * 4)
    private val positions = buffer(InputLength * 4).apply {
        for (i in 0 until InputLength) putInt(i * 4, i)
    }
    private val mask = buffer(InputLength * 4)
    private val encoded = buffer(InputLength * HiddenSize * 4)
    private val token = buffer(4)
    private val position = buffer(4)
    private val logits = buffer(TinyTokenizer.VOCAB_SIZE * 4)
    private val cacheA: Map<String, ByteBuffer>
    private val cacheB: Map<String, ByteBuffer>
    private val decodeLimit: Int

    init {
        require(runtime.signatureKeys.toSet().containsAll(setOf("encode", "prefill", "decode")))
        require(runtime.getSignatureInputs("encode").toSet() == setOf("input_ids", "input_pos", "pad_mask"))
        require(runtime.getSignatureOutputs("encode").toSet() == setOf("output_0"))
        val decoderInputs = setOf("decoder_input_ids", "decoder_input_pos", "encoder_hidden_states", "pad_mask")
        require(caches.isNotEmpty() && caches.size <= 16)
        for (signature in listOf("prefill", "decode")) {
            require(runtime.getSignatureInputs(signature).toSet() == decoderInputs + caches)
            require(runtime.getSignatureOutputs(signature).toSet() == setOf("logits") + caches)
        }
        val bytes = caches.associateWith { name ->
            val prefill = runtime.getInputTensorFromSignature(name, "prefill")
            val decode = runtime.getInputTensorFromSignature(name, "decode")
            require(prefill.dataType() == DataType.FLOAT32 && decode.dataType() == DataType.FLOAT32)
            require(prefill.shape().contentEquals(decode.shape()))
            require(prefill.numBytes() in 4..8_388_608)
            prefill.numBytes()
        }
        require(bytes.values.sumOf { it.toLong() } <= 16_777_216L)
        cacheA = bytes.mapValues { buffer(it.value) }
        cacheB = bytes.mapValues { buffer(it.value) }
        // The public model uses a fixed decoder cache. Cap generation well
        // below its published 256-token position limit.
        decodeLimit = MaximumOutputTokens
    }

    private fun zero(value: ByteBuffer) {
        value.clear()
        while (value.remaining() >= 8) value.putLong(0L)
        while (value.hasRemaining()) value.put(0.toByte())
        value.clear()
    }

    private fun decodeToken(
        signature: String,
        id: Int,
        step: Int,
        incoming: Map<String, ByteBuffer>,
        outgoing: Map<String, ByteBuffer>,
    ): Int {
        token.putInt(0, id)
        position.putInt(0, step)
        val input = linkedMapOf<String, Any>(
            "decoder_input_ids" to token,
            "decoder_input_pos" to position,
            "encoder_hidden_states" to encoded,
            "pad_mask" to mask,
        )
        input.putAll(incoming)
        val output = linkedMapOf<String, Any>("logits" to logits)
        output.putAll(outgoing)
        input.values.forEach { (it as ByteBuffer).clear() }
        output.values.forEach { (it as ByteBuffer).clear() }
        runtime.runSignature(input, output, signature)
        var winner = -1
        var best = Float.NEGATIVE_INFINITY
        for (i in 0 until TinyTokenizer.VOCAB_SIZE) {
            if (i == TinyTokenizer.PAD || i == tokenizer.unknown) continue
            val value = logits.getFloat(i * 4)
            if (value.isFinite() && value > best) {
                best = value
                winner = i
            }
        }
        check(winner >= 0) { "No valid model logits" }
        return winner
    }

    suspend fun translate(source: String): String? {
        currentCoroutineContext().ensureActive()
        val ids = tokenizer.encode(source)
        if (ids.size <= 1 || ids.size > InputLength) return null
        for (i in 0 until InputLength) {
            inputTokens.putInt(i * 4, ids.getOrElse(i) { TinyTokenizer.PAD })
            mask.putFloat(i * 4, if (i < ids.size) 0f else MaskValue)
        }
        inputTokens.clear()
        positions.clear()
        mask.clear()
        encoded.clear()
        runtime.runSignature(
            mapOf("input_ids" to inputTokens, "input_pos" to positions, "pad_mask" to mask),
            mapOf("output_0" to encoded),
            "encode",
        )
        currentCoroutineContext().ensureActive()
        cacheA.values.forEach(::zero)
        var incoming = cacheA
        var outgoing = cacheB
        val result = ArrayList<Int>()
        var previous = TinyTokenizer.PAD
        val limit = minOf(decodeLimit, maxOf(16, ids.size * 3 + 12))
        for (step in 0 until limit) {
            currentCoroutineContext().ensureActive()
            val next = decodeToken(if (step == 0) "prefill" else "decode",
                previous, step, incoming, outgoing)
            if (next == TinyTokenizer.EOS) {
                return tokenizer.decode(result).takeIf { it.isNotBlank() }
            }
            result.add(next)
            // Repeating loops are not trustworthy translations.
            if (result.size >= 12 && result.takeLast(6) == result.dropLast(6).takeLast(6)) return null
            previous = next
            val swap = incoming
            incoming = outgoing
            outgoing = swap
        }
        // Never publish a truncated sentence as if it were complete.
        return null
    }

    override fun close() { try { runtime.close() } finally { tokenizer.close() } }
}


internal object Ct2LyricTranslator {
    private fun cacheDirectory(context: Context) = File(context.noBackupFilesDir, "opus-tiny-lyrics-v3")

    // Called only under the same model-pack lock as translation and cache writes.
    fun clearDiskCache(context: Context) {
        cacheDirectory(context).listFiles()?.filter { it.isFile }?.forEach { it.delete() }
        File(context.noBackupFilesDir, "opus-tiny-lyrics-v2").deleteRecursively()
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
                    File(context.noBackupFilesDir, "opus-tiny-lyrics-v2").deleteRecursively()
                    if (file != null && restore(file, lines)) return@withModel RussianTranslationStatus.READY
                    if (!canCompute(context) || !Ct2Native.available()) return@withModel RussianTranslationStatus.UNAVAILABLE
                    var inference: OpusInference? = null
                    val cached = HashMap<String, String>()
                    try {
                        val active = OpusInference.open(dir)
                        inference = active
                        val groups = tinyContextGroups(lines)
                        val ordered = if (currentLine == null) groups else groups.sortedBy { group ->
                            group.minOf { kotlin.math.abs(it.time - currentLine) }
                        }
                        suspend fun pace() {
                            currentCoroutineContext().ensureActive()
                            val pm = context.getSystemService(PowerManager::class.java)
                            val warm = Build.VERSION.SDK_INT >= 29 &&
                                (pm?.currentThermalStatus ?: 0) >= PowerManager.THERMAL_STATUS_MODERATE
                            kotlinx.coroutines.delay(if (warm || pm?.isPowerSaveMode == true) 200L else 20L)
                        }
                        suspend fun infer(source: String): String? {
                            return try { active.translate(source)?.trim() }
                            catch (_: IllegalStateException) { null }
                        }
                        for (group in ordered) {
                            currentCoroutineContext().ensureActive()
                            if (!canCompute(context)) break
                            if (group.all { it.russianTranslationFlow.value != null }) continue
                            // Keep the source order; never sort a sentence by playback position.
                            if (group.size > 1) {
                                pace()
                                if (!canCompute(context)) break
                                val source = group.joinToString(TinyContextSeparator) {
                                    normalizeLyricTranslationSource(it.text).trim()
                                }
                                val aligned = infer(source)?.let { alignTinyContext(it, group.size) }
                                currentCoroutineContext().ensureActive()
                                if (aligned != null) {
                                    group.zip(aligned).forEach { (entry, value) ->
                                        if (entry.russianTranslationFlow.value == null) {
                                            entry.russianTranslationFlow.value =
                                                refineRussianLyricTranslation(entry.text, value)
                                        }
                                    }
                                    continue
                                }
                            }
                            // A missing or extra delimiter is not safe to align with timestamps.
                            for (entry in group) {
                                currentCoroutineContext().ensureActive()
                                if (!canCompute(context)) break
                                if (entry.russianTranslationFlow.value != null) continue
                                val translated = cached[entry.text] ?: run {
                                    val normalized = normalizeLyricTranslationSource(entry.text).trim()
                                    if (normalized.isEmpty()) return@run ""
                                    pace()
                                    if (!canCompute(context)) return@run ""
                                    val result = infer(normalized).orEmpty().replace('\n', ' ')
                                    if (!validTinyTranslation(result)) "" else refineRussianLyricTranslation(entry.text, result)
                                }
                                currentCoroutineContext().ensureActive()
                                if (translated.isNotEmpty()) {
                                    cached[entry.text] = translated
                                    entry.russianTranslationFlow.value = translated
                                }
                            }
                        }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: LinkageError) {
                        timber.log.Timber.w("CT2 linkage failed: %s", failure.javaClass.simpleName)
                    } catch (failure: Exception) {
                        timber.log.Timber.w("CT2 inference failed: %s", failure.javaClass.simpleName)
                    } finally {
                        runCatching { inference?.close() }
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
