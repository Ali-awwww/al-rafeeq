package com.aistudio.rafeeq.app.quiz

import kotlin.math.abs

/**
 * Pure G1 global matching (no Android, no Supabase — unit-tested
 * locally in G1FilterTest). Kept OUT of QuizRepository on purpose:
 * the repository needs the Supabase client, which cannot be compiled
 * locally; the selection rule itself is pure and must stay testable.
 */
object GlobalMatching {

    /**
     * The OLDEST candidate whose host is inside the rating window, or
     * null. There is deliberately NO fallback to an out-of-window
     * candidate — a 1200 player is never silently matched with a 2000
     * host; the caller waits and the window widens instead (see
     * [ratingWindow]).
     */
    fun selectInWindow(
        candidates: List<RoomRow>,
        ratings: Map<String, ProfileRow>,
        myRating: Int,
        window: Int,
    ): RoomRow? {
        return candidates.firstOrNull { room ->
            val hostRating = ratings[room.host_id]?.rating ?: Elo.BASE_RATING
            abs(hostRating - myRating) <= window
        }
    }

    /** Rating window: ±200, widening by 100 every 15 s of waiting. */
    fun ratingWindow(waitedSeconds: Int): Int = 200 + (waitedSeconds / 15) * 100
}
