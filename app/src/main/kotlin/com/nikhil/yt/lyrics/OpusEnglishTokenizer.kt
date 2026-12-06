/*
 * Capsule MUSIC — bounded English tokenizer for the pinned OPUS-MT model.
 * Original Capsule implementation, GPL-3.0. Reads the public SentencePiece
 * ModelProto format (Apache-2.0); does not embed another application's code.
 */
package com.nikhil.yt.lyrics

import java.io.File
import java.text.Normalizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

private data class OpusPiece(val text: String, val score: Float, val type: Int)

/** Small strict protobuf reader for the three fields needed by this model. */
private class SpmReader(private val data: ByteArray, private var at: Int = 0, private val end: Int = data.size) {
    val hasNext get() = at < end
    fun varint(): Long {
        var value = 0L
        for (shift in 0..63 step 7) {
            require(at < end)
            val b = data[at++].toInt() and 255
            value = value or ((b and 127).toLong() shl shift)
            if (b and 128 == 0) return value
        }
        error("Invalid SentencePiece varint")
    }
    fun tag(): Int = varint().also { require(it in 1..Int.MAX_VALUE.toLong()) }.toInt()
    private fun advance(count: Int): Int {
        require(count >= 0 && count <= end - at)
        val start = at
        at += count
        return start
    }
    private fun length(): Int = varint().also { require(it in 0..(end - at).toLong()) }.toInt()
    fun message(): SpmReader {
        val count = length()
        val start = advance(count)
        return SpmReader(data, start, start + count)
    }
    fun string(): String {
        val count = length()
        return String(data, advance(count), count, Charsets.UTF_8)
    }
    fun float(): Float {
        val start = advance(4)
        var bits = 0
        for (i in 0..3) bits = bits or ((data[start + i].toInt() and 255) shl (8 * i))
        return Float.fromBits(bits)
    }
    fun skip(wire: Int) {
        when (wire) {
            0 -> varint()
            1 -> advance(8)
            2 -> advance(length())
            5 -> advance(4)
            else -> error("Unsupported SentencePiece protobuf field")
        }
    }
}

internal class OpusEnglishTokenizer private constructor(
    private val pieces: Map<String, OpusPiece>,
    private val vocabulary: Map<String, Int>,
    private val inverse: Array<String>,
    private val bpe: Boolean,
    private val normalization: String,
    private val dummyPrefix: Boolean,
    private val removeExtraWhitespace: Boolean,
    private val escapeWhitespace: Boolean,
) {
    private val unknown = requireNotNull(vocabulary["<unk>"])
    private val maxPiece = pieces.keys.maxOfOrNull { it.length }?.coerceAtMost(128) ?: 1
    private val unknownScore = (pieces.values.minOfOrNull { it.score } ?: -20f) - 10f

    companion object {
        const val EOS = 0
        const val PAD = 32000
        const val VOCAB_SIZE = 32001

        fun load(spm: File, vocab: File): OpusEnglishTokenizer {
            require(spm.length() in 1..2_000_000L && vocab.length() in 1..3_000_000L)
            val root = SpmReader(spm.readBytes())
            val pieces = HashMap<String, OpusPiece>(40_000)
            var modelType = 1
            var normalization = "nmt_nfkc"
            var dummyPrefix = true
            var removeExtraWhitespace = true
            var escapeWhitespace = true
            while (root.hasNext) {
                when (val tag = root.tag()) {
                    10 -> {
                        val p = root.message()
                        var text = ""
                        var score = 0f
                        var type = 1
                        while (p.hasNext) {
                            when (val field = p.tag()) {
                                10 -> text = p.string()
                                21 -> score = p.float()
                                24 -> type = p.varint().toInt()
                                else -> p.skip(field and 7)
                            }
                        }
                        require(text.isNotEmpty() && text.length <= 128 && score.isFinite())
                        // NORMAL and USER_DEFINED can be emitted from input.
                        if (type == 1 || type == 4) pieces[text] = OpusPiece(text, score, type)
                        require(pieces.size <= 40_000)
                    }
                    18 -> {
                        val trainer = root.message()
                        while (trainer.hasNext) {
                            val field = trainer.tag()
                            if (field == 24) modelType = trainer.varint().toInt()
                            else trainer.skip(field and 7)
                        }
                    }
                    26 -> {
                        val normalizer = root.message()
                        while (normalizer.hasNext) {
                            when (val field = normalizer.tag()) {
                                10 -> normalization = normalizer.string()
                                24 -> dummyPrefix = normalizer.varint() != 0L
                                32 -> removeExtraWhitespace = normalizer.varint() != 0L
                                40 -> escapeWhitespace = normalizer.varint() != 0L
                                else -> normalizer.skip(field and 7)
                            }
                        }
                    }
                    else -> root.skip(tag and 7)
                }
            }
            require(modelType == 1 || modelType == 2) { "Unsupported OPUS tokenization algorithm" }
            require(normalization in setOf("nmt_nfkc", "nfkc", "identity")) { "Unsupported OPUS normalization" }
            require(pieces.isNotEmpty())
            val parsed = Json.parseToJsonElement(vocab.readText()) as? JsonObject
                ?: error("Invalid Marian vocabulary")
            require(parsed.size == VOCAB_SIZE)
            val ids = HashMap<String, Int>(VOCAB_SIZE)
            val inverse = Array(VOCAB_SIZE) { "" }
            for ((token, value) in parsed) {
                val id = requireNotNull(value.jsonPrimitive.intOrNull)
                require(id in inverse.indices && inverse[id].isEmpty() && token.isNotEmpty())
                ids[token] = id
                inverse[id] = token
            }
            require(ids["</s>"] == EOS && ids["<pad>"] == PAD && ids["<unk>"] != null)
            return OpusEnglishTokenizer(pieces, ids, inverse, modelType == 2, normalization,
                dummyPrefix, removeExtraWhitespace, escapeWhitespace)
        }
    }

    // English-only experiment. NFKC is sufficient for ordinary English input;
    // arbitrary custom SentencePiece normalization maps are not implemented.
    private fun normalize(text: String): String {
        val normalized = if (normalization == "identity") text else Normalizer.normalize(text, Normalizer.Form.NFKC)
        val cleaned = normalized.map { c ->
            if (c.isWhitespace() || Character.isSpaceChar(c)) ' ' else c
        }.joinToString("")
        var result = if (removeExtraWhitespace) cleaned.trim().replace(Regex(" +"), " ") else cleaned
        if (result.isEmpty()) return result
        if (dummyPrefix && !result.startsWith(" ")) result = " " + result
        return if (escapeWhitespace) result.replace(' ', '▁') else result
    }

    private fun unigram(text: String): List<String> {
        val score = FloatArray(text.length + 1) { Float.NEGATIVE_INFINITY }
        val previous = IntArray(text.length + 1) { -1 }
        score[0] = 0f
        for (start in text.indices) {
            if (!score[start].isFinite()) continue
            val charCount = Character.charCount(text.codePointAt(start))
            val endChar = start + charCount
            var single = false
            for (end in (start + 1)..minOf(text.length, start + maxPiece)) {
                val piece = pieces[text.substring(start, end)] ?: continue
                if (end == endChar) single = true
                val candidate = score[start] + piece.score
                if (candidate > score[end]) {
                    score[end] = candidate
                    previous[end] = start
                }
            }
            if (!single && score[start] + unknownScore > score[endChar]) {
                score[endChar] = score[start] + unknownScore
                previous[endChar] = start
            }
        }
        val result = ArrayList<String>()
        var end = text.length
        while (end > 0) {
            val start = previous[end]
            check(start in 0 until end)
            result.add(text.substring(start, end))
            end = start
        }
        result.reverse()
        return result
    }

    private fun bpe(text: String): List<String> {
        val tokens = ArrayList<String>()
        var i = 0
        while (i < text.length) {
            val next = i + Character.charCount(text.codePointAt(i))
            tokens.add(text.substring(i, next))
            i = next
        }
        while (tokens.size > 1) {
            var best = -1
            var bestScore = Float.NEGATIVE_INFINITY
            for (index in 0 until tokens.lastIndex) {
                val merged = pieces[tokens[index] + tokens[index + 1]] ?: continue
                if (merged.score > bestScore) {
                    best = index
                    bestScore = merged.score
                }
            }
            if (best < 0) break
            tokens[best] = tokens[best] + tokens.removeAt(best + 1)
        }
        return tokens
    }

    fun encode(text: String): List<Int> {
        require(text.length <= 700)
        val normalized = normalize(text)
        if (normalized.isEmpty()) return listOf(EOS)
        val tokens = if (bpe) bpe(normalized) else unigram(normalized)
        val output = ArrayList<Int>(tokens.size + 1)
        for (token in tokens) {
            val id = vocabulary[token] ?: unknown
            if (id != unknown || output.lastOrNull() != unknown) output.add(id)
        }
        output.add(EOS)
        return output
    }

    fun decode(ids: List<Int>): String {
        val output = StringBuilder()
        for (id in ids) {
            require(id in inverse.indices)
            if (id == EOS || id == PAD) break
            if (id == unknown) return ""
            val piece = inverse[id]
            if (piece.startsWith("<") && piece.endsWith(">")) return ""
            output.append(piece)
        }
        return output.toString().replace('▁', ' ').trim()
    }
}
