package com.aistudio.rafeeq.app.quiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fix round: the G1 global-matching rating filter must be a REAL
 * filter — no silent fallback to any candidate. When nobody is
 * in-window, the caller waits and widens the window instead.
 */
class G1FilterTest {

    private fun room(hostId: String) = RoomRow(
        id = "room-$hostId",
        code = "ABCDEF",
        host_id = hostId,
        status = "waiting",
        mode = "random",
        created_at = "2026-12-04T00:00:00Z",
        question_count = 10,
        question_seconds = 15,
        match_seconds = null,
        claimed_by = null,
    )

    private fun profile(rating: Int) = ProfileRow(
        id = "p",
        username = "u",
        rating = rating,
    )

    @Test
    fun inWindow_oldestCandidateReturned() {
        val rooms = listOf(room("a"), room("b"))
        val ratings = mapOf("a" to profile(1500), "b" to profile(1600))
        val picked = GlobalMatching.selectInWindow(rooms, ratings, myRating = 1500, window = 200)
        assertEquals("a", picked?.host_id)
    }

    @Test
    fun outOfWindow_returnsNull_noSilentFallback() {
        val rooms = listOf(room("a"), room("b"))
        val ratings = mapOf("a" to profile(2500), "b" to profile(500))
        val picked = GlobalMatching.selectInWindow(rooms, ratings, myRating = 1500, window = 200)
        assertNull(picked)
    }

    @Test
    fun noCandidates_returnsNull() {
        assertNull(GlobalMatching.selectInWindow(emptyList(), emptyMap(), 1500, 200))
    }

    @Test
    fun missingRating_usesBaseRating() {
        val rooms = listOf(room("a"))
        val picked = GlobalMatching.selectInWindow(rooms, emptyMap(), myRating = Elo.BASE_RATING, window = 200)
        assertEquals("a", picked?.host_id)
    }

    @Test
    fun ratingWindow_widensEveryFifteenSeconds() {
        assertEquals(200, GlobalMatching.ratingWindow(0))
        assertEquals(200, GlobalMatching.ratingWindow(14))
        assertEquals(300, GlobalMatching.ratingWindow(15))
        assertEquals(400, GlobalMatching.ratingWindow(30))
        assertEquals(1000, GlobalMatching.ratingWindow(120))
    }
}
