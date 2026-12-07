package com.nikhil.yt.discovery

import java.time.LocalDateTime
import org.junit.Assert.*
import org.junit.Test

class CapsuleFlowModelTest {
    private val now = LocalDateTime.of(2026, 12, 7, 21, 0)
    private fun obs(id: String, artist: String, duration: Int = 180, ms: Long = 180000,
                    time: LocalDateTime = now.minusHours(1)) =
        CapsuleFlowModel.Observation(id, listOf(artist), duration, ms, time)

    @Test fun learnsFromListeningWithoutPenalizingUnknownArtists() {
        val history = List(12) { obs("a$it", "Favorite") } + List(12) { obs("b$it", "Other", ms = 35000) }
        val model = CapsuleFlowModel.train(history, now)
        val favorite = model.seedAffinity("new", listOf("favorite"), 21)
        val other = model.seedAffinity("new", listOf("Other"), 21)
        assertTrue(favorite > 0.7)
        assertTrue(other < 0.5)
        assertEquals(0.5, model.seedAffinity("new", listOf("Unknown"), 21), 0.0)
        assertTrue(model.candidateScore(listOf("Favorite"), 0.7, 1, 21) >
            model.candidateScore(listOf("Other"), 0.7, 1, 21))
    }

    @Test fun oldPreferencesFadeAndBadMetadataCannotTrainModel() {
        val model = CapsuleFlowModel.train(
            List(10) { obs("old$it", "Old", time = now.minusDays(80)) } +
            List(10) { obs("new$it", "New") } +
            listOf(obs("invalid", "Bad", duration = -1), obs("future", "Bad", time = now.plusDays(1))), now)
        assertTrue(model.seedAffinity("x", listOf("New"), 21) > model.seedAffinity("x", listOf("Old"), 21))
        assertEquals(0.5, model.seedAffinity("x", listOf("Bad"), 21), 0.0)
    }

    @Test fun contextIsLearnedButNeverOverridesLongTermTasteEntirely() {
        val morning = now.minusDays(1).withHour(8)
        val night = now.minusHours(1)
        val history = List(20) { obs("morning$it", "A", time = morning) } +
            List(20) { obs("night$it", "A", ms = 35000, time = night) }
        val model = CapsuleFlowModel.train(history, now)
        assertTrue(model.seedAffinity("x", listOf("A"), 8) > model.seedAffinity("x", listOf("A"), 20))
    }
}
