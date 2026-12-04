package com.aistudio.rafeeq.app.quiz

import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Elo rating for quiz matches. Knowledge values: base rating 1200, K=32,
 * E = 1 / (1 + 10^((R_opp − R_me) / 400)), draw counts 0.5.
 *
 * The server applies Elo through the `apply_match_elo` SECURITY DEFINER
 * function, guarded against double-application by the `elo_applied`
 * table (experience rule S8: at-least-once delivery with dedup). This
 * file is the client-side mirror used for instant UI feedback and for
 * unit tests — the server result is always authoritative.
 */
object Elo {

    const val BASE_RATING = 1200
    const val K_FACTOR = 32.0

    fun expectedScore(myRating: Int, opponentRating: Int): Double {
        return 1.0 / (1.0 + 10.0.pow((opponentRating - myRating) / 400.0))
    }

    /**
     * New rating after a match. [score] is 1.0 win, 0.5 draw, 0.0 loss.
     */
    fun newRating(myRating: Int, opponentRating: Int, score: Double): Int {
        require(score == 0.0 || score == 0.5 || score == 1.0) { "score must be 0, 0.5 or 1" }
        val expected = expectedScore(myRating, opponentRating)
        return (myRating + K_FACTOR * (score - expected)).roundToInt()
    }

    /** Rating change (can be negative) for display. */
    fun ratingChange(myRating: Int, opponentRating: Int, score: Double): Int {
        return newRating(myRating, opponentRating, score) - myRating
    }
}
