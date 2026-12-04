package com.aistudio.rafeeq.app.quiz

import org.junit.Assert.assertEquals
import org.junit.Test

class EloTest {

    @Test
    fun equalRatings_winGainsSixteen() {
        assertEquals(1216, Elo.newRating(1200, 1200, 1.0))
    }

    @Test
    fun equalRatings_lossLosesSixteen() {
        assertEquals(1184, Elo.newRating(1200, 1200, 0.0))
    }

    @Test
    fun equalRatings_drawIsNeutral() {
        assertEquals(1200, Elo.newRating(1200, 1200, 0.5))
    }

    @Test
    fun underdogWin_gainsMoreThanFavouriteWin() {
        // 1200 beats 1400: E = 1/(1+10^0.5) ≈ 0.240 → +24.
        assertEquals(1224, Elo.newRating(1200, 1400, 1.0))
        // 1400 beats 1200: E ≈ 0.760 → +8.
        assertEquals(1408, Elo.newRating(1400, 1200, 1.0))
    }

    @Test
    fun expectedScore_isSymmetric() {
        val a = Elo.expectedScore(1200, 1400)
        val b = Elo.expectedScore(1400, 1200)
        assertEquals(1.0, a + b, 0.0001)
    }

    @Test
    fun ratingChange_matchesNewRating() {
        assertEquals(16, Elo.ratingChange(1200, 1200, 1.0))
        assertEquals(-16, Elo.ratingChange(1200, 1200, 0.0))
    }

    @Test
    fun baseRating_is1200() {
        assertEquals(1200, Elo.BASE_RATING)
        assertEquals(32.0, Elo.K_FACTOR, 0.0)
    }
}
