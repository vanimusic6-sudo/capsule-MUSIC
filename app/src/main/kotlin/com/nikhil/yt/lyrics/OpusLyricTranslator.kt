/*
 * Capsule MUSIC — independent CPU inference for Helsinki-NLP OPUS-MT Tiny.
 * GPL-3.0. Model and LiteRT runtime retain Apache-2.0 licensing.
 */
package com.nikhil.yt.lyrics

import android.content.Context
import android.os.Process
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.tensorflow.lite.DataType
import org.tensorflow.lite.Interpreter

private val opusWorker by lazy {
    Executors.newSingleThreadExecutor { command ->
        Thread({
            try { Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND) }
            catch (_: Exception) { }
            command.run()
        }, "CapsuleOpus").apply { isDaemon = true }
    }.asCoroutineDispatcher()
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
    private val tokenizer: OpusEnglishTokenizer,
) : AutoCloseable {
    companion object {
        fun open(directory: File): OpusInference {
            val tokenizer = OpusEnglishTokenizer.load(
                File(directory, "source.spm"), File(directory, "vocab.json"),
            )
            val interpreter = Interpreter(File(directory, "model.tflite"),
                Interpreter.Options().setNumThreads(1).setUseXNNPACK(true))
            try {
                return OpusInference(interpreter, tokenizer)
            } catch (failure: Throwable) {
                interpreter.close()
                throw failure
            }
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
    private val logits = buffer(OpusEnglishTokenizer.VOCAB_SIZE * 4)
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
        for (i in 0 until OpusEnglishTokenizer.VOCAB_SIZE) {
            if (i == OpusEnglishTokenizer.PAD) continue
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
        val ids = tokenizer.encode(normalizeLyricTranslationSource(source))
        if (ids.size <= 1 || ids.size > InputLength) return null
        for (i in 0 until InputLength) {
            inputTokens.putInt(i * 4, ids.getOrElse(i) { OpusEnglishTokenizer.PAD })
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
        var previous = OpusEnglishTokenizer.PAD
        val limit = minOf(decodeLimit, maxOf(16, ids.size * 3 + 12))
        for (step in 0 until limit) {
            currentCoroutineContext().ensureActive()
            val next = decodeToken(if (step == 0) "prefill" else "decode",
                previous, step, incoming, outgoing)
            if (next == OpusEnglishTokenizer.EOS) {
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

    override fun close() = runtime.close()
}

internal fun opusLatinLine(source: String): Boolean {
    val letters = source.filter(Char::isLetter)
    return letters.isNotEmpty() && letters.all {
        Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN
    }
}

private val englishEvidence = Regex(
    """\b(?:the|you|your|i|me|my|we|our|they|their|it|this|that|what|when|with|have|had|was|were|am|are|not|don't|can't|will|would|should|could|know|love|feel|from|and|but)\b""",
    RegexOption.IGNORE_CASE,
)

/** Explicit English-only engine; avoid guessing a non-English lyric language. */
internal fun opusLikelyEnglish(lines: List<LyricsEntry>): Boolean {
    val sample = lines.asSequence().filter { !it.isInstrumental && opusLatinLine(it.text) }
        .take(80).joinToString(" ") { it.text }.take(12_000)
    return englishEvidence.findAll(sample).map { it.value.lowercase() }.distinct().take(2).count() >= 2
}

private val localDocumentLock = Mutex()
private val localTranslations = object : LinkedHashMap<String, String>(96, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 256
}

internal suspend fun prepareOpusLyrics(
    context: Context,
    lines: List<LyricsEntry>,
    preferredLineMs: Long?,
): RussianTranslationStatus? = withTimeoutOrNull(24_000L) {
    withContext(opusWorker) {
        localDocumentLock.withLock {
            val requested = lines.filter(::needsRussianTranslation)
            if (requested.isEmpty()) return@withLock RussianTranslationStatus.NOT_NEEDED
            if (!opusLikelyEnglish(requested)) return@withLock RussianTranslationStatus.UNAVAILABLE
            val eligible = requested.filter { opusLatinLine(it.text) }
                .sortedBy { if (preferredLineMs == null) 0L else kotlin.math.abs(it.time - preferredLineMs) }
                .take(400)
            var inference: OpusInference? = null
            try {
                // Cached verses do not cause the native runtime to be loaded.
                for (entry in eligible) {
                    localTranslations[entry.text]?.let { entry.russianTranslationFlow.value = it }
                }
                if (eligible.any { it.russianTranslationFlow.value == null }) {
                    OpusLyricModelPack.withInstalledModel(context.applicationContext) { directory ->
                        for (entry in eligible) {
                            currentCoroutineContext().ensureActive()
                            if (entry.russianTranslationFlow.value != null) continue
                            val cached = localTranslations[entry.text]
                            val result = cached ?: run {
                                val active = inference ?: OpusInference.open(directory).also { inference = it }
                                active.translate(entry.text)?.let { refineRussianLyricTranslation(entry.text, it) }
                            }
                            currentCoroutineContext().ensureActive()
                            if (!result.isNullOrBlank() && result.length <= 2000 && result.any {
                                    it in 'а'..'я' || it in 'А'..'Я' || it == 'ё' || it == 'Ё'
                                }) {
                                localTranslations[entry.text] = result
                                entry.russianTranslationFlow.value = result
                            }
                        }
                    }
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: LinkageError) {
                // Unsupported native ABI: leave original lyrics available.
            } catch (_: Exception) {
                // Do not log lyric contents or model outputs.
            } finally {
                inference?.close()
            }
            val done = requested.count { it.russianTranslationFlow.value != null }
            when {
                done == requested.size -> RussianTranslationStatus.READY
                done > 0 -> RussianTranslationStatus.PARTIAL
                else -> RussianTranslationStatus.UNAVAILABLE
            }
        }
    }
}
