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

    @Test fun rareLikesCarryMoreEvidenceAndAbsenceIsNeutral() {
        assertTrue(CapsuleFlowModel.rareLikeWeight(3, 300) > CapsuleFlowModel.rareLikeWeight(200, 300))
        val like = CapsuleFlowModel.Like("fav", listOf("A"))
        val once = CapsuleFlowModel.train(emptyList(), now, listOf(like))
        val duplicate = CapsuleFlowModel.train(emptyList(), now, listOf(like, like))
        assertTrue(once.seedAffinity("fav", listOf("A"), 21) > 0.5)
        assertEquals(once.seedAffinity("fav", listOf("A"), 21), duplicate.seedAffinity("fav", listOf("A"), 21), 0.0)
        assertEquals(0.5, once.seedAffinity("x", listOf("Unknown"), 21), 0.0)
    }

    @Test fun activeSessionAndDurationUseObservedCompletion() {
        val history = List(6) { obs("short$it", "A", duration = 100, ms = 100000, time = now.minusMinutes(2L * it + 1)) } +
            List(6) { obs("long$it", "B", duration = 500, ms = 35000, time = now.minusDays(1).minusMinutes(it.toLong())) }
        val model = CapsuleFlowModel.train(history, now)
        assertTrue(model.sessionMinutes >= 10)
        assertTrue(model.durationAffinity(100) > model.durationAffinity(500))
        assertEquals(0.5, model.durationAffinity(null), 0.0)
        val expired = CapsuleFlowModel.train(history, now.plusHours(1))
        assertEquals(0L, expired.sessionMinutes)
        assertTrue(model.seedAffinity("x", listOf("A"), 21) > expired.seedAffinity("x", listOf("A"), 21))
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
