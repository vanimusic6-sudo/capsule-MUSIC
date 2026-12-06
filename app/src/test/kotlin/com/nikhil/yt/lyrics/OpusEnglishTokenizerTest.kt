package com.nikhil.yt.lyrics

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class OpusEnglishTokenizerTest {
    @get:Rule val folder = TemporaryFolder()

    private fun varint(out: ByteArrayOutputStream, value: Int) {
        var remaining = value
        while (remaining >= 128) {
            out.write((remaining and 127) or 128)
            remaining = remaining ushr 7
        }
        out.write(remaining)
    }

    private fun bytes(out: ByteArrayOutputStream, field: Int, data: ByteArray) {
        varint(out, field * 8 + 2)
        varint(out, data.size)
        out.write(data)
    }

    private fun fixture(modelType: Int): OpusEnglishTokenizer {
        val model = ByteArrayOutputStream()
        val pieces = listOf("▁" to -3f, "h" to -4f, "i" to -4f,
            "▁h" to -1f, "▁hi" to -0.5f)
        for ((text, score) in pieces) {
            val piece = ByteArrayOutputStream()
            bytes(piece, 1, text.toByteArray(Charsets.UTF_8))
            piece.write(21)
            piece.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(score).array())
            bytes(model, 1, piece.toByteArray())
        }
        bytes(model, 2, byteArrayOf(24, modelType.toByte()))
        val modelFile = folder.newFile()
        modelFile.writeBytes(model.toByteArray())
        val vocabFile = folder.newFile()
        vocabFile.writeText(buildString {
            append("{\"</s>\":0,\"<unk>\":1,\"▁\":2,\"h\":3,\"i\":4,\"▁h\":5,\"▁hi\":6,\"▁привет\":7")
            for (i in 8 until 32000) append(",\"fixture").append(i).append("\":").append(i)
            append(",\"<pad>\":32000}")
        })
        return OpusEnglishTokenizer.load(modelFile, vocabFile)
    }

    @Test fun unigramSelectsBestSegmentationAndPreservesMarianIds() {
        val tokenizer = fixture(1)
        assertEquals(listOf(6, 0), tokenizer.encode(" hi "))
        assertEquals("привет", tokenizer.decode(listOf(7, 0)))
        assertEquals("", tokenizer.decode(listOf(1, 0)))
    }

    @Test fun bpeMergesUsingSentencePieceScores() {
        val tokenizer = fixture(2)
        assertEquals(listOf(6, 0), tokenizer.encode("hi"))
    }

    @Test fun experimentalEnglishGateAvoidsNonLatinLyrics() {
        assertTrue(opusLatinLine("I'm here for you"))
        assertFalse(opusLatinLine("Привет"))
        assertFalse(opusLatinLine("世界"))
        assertTrue(opusLikelyEnglish(listOf(LyricsEntry(0, "I know you are here"))))
        assertFalse(opusLikelyEnglish(listOf(LyricsEntry(0, "Je suis très heureux"))))
    }
}
