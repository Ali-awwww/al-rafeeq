package com.aistudio.rafeeq.app.quiz

import kotlinx.serialization.Serializable

/**
 * Quiz data models. Column names follow the live Supabase schema
 * (rooms / matches / results / profiles / questions) as recorded in
 * RESEARCH-1.0.0.md §3.1 — the adapted schema lives in supabase/
 * (001-rafeeq-v1-schema.sql, applied at launch only).
 *
 * The live questions count is DISPUTED (502 / 965 / 865) and UNVERIFIED
 * (R1 blocked). No count is ever hardcoded: [QuizLaunchCheck] reads it
 * live at launch, and the repository fetches questions with limit(1000)
 * and works with whatever the server returns.
 */
@Serializable
data class QuizQuestion(
    val id: String,
    val question_text: String,
    val options: List<String>,
    val correct_option: Int,
    val difficulty: String, // easy / medium / hard
    val category: String? = null,
    val explanation: String? = null,
    val is_active: Boolean = true,
    /** Source of the question (Quran verse, hadith collection + number,
     *  or seerah/fiqh reference). NEVER empty: a bundled question without
     *  a source is a bug — see BundledQuestionsTest. */
    val source: String? = null,
)

@Serializable
data class RoomRow(
    val id: String,
    val code: String,
    val host_id: String,
    val status: String, // waiting / playing / finished
    val mode: String, // random / friend / async / daily
    val max_players: Int = 2,
    val created_at: String,
    val finished_at: String? = null,
    val question_count: Int = 10,
    val question_seconds: Int = 15,
    val match_seconds: Int? = null,
    val question_lang: String? = null,
    val daily_challenge_date: String? = null,
    val started_at: String? = null,
    val claimed_by: String? = null,
)

@Serializable
data class MatchRow(
    val id: String,
    val room_id: String,
    val player1_id: String,
    val player2_id: String? = null,
    val status: String, // playing / finished / expired
    val match_type: String, // random / friend / async / daily
    val player1_question_index: Int = 0,
    val player2_question_index: Int = 0,
    val player1_score: Int = 0,
    val player2_score: Int = 0,
    val winner_id: String? = null,
    val challenge_date: String? = null,
    /** Legacy per-player progress column present in the live `matches`
     *  table (19th column). Kept so decoding never fails on its
     *  presence; the app itself tracks progress per-player (S7). */
    val current_question_index: Int? = null,
    val created_at: String,
    val expires_at: String? = null,
    val started_at: String? = null,
    val finished_at: String? = null,
    val updated_at: String? = null,
    val question_ids: List<String>? = null,
)

@Serializable
data class ProfileRow(
    val id: String,
    val username: String? = null,
    val display_name: String? = null,
    val avatar_url: String? = null,
    val total_score: Int = 0,
    val games_played: Int = 0,
    val games_won: Int = 0,
    val best_streak: Int = 0,
    val rating: Int = 1200,
    val created_at: String? = null,
)

@Serializable
data class LeaderboardRow(
    val player_id: String,
    val username: String? = null,
    val display_name: String? = null,
    val avatar_url: String? = null,
    val total_score: Int,
    val games_played: Int,
    val games_won: Int,
    val best_streak: Int,
    val rank_position: Long,
    val rating: Int,
)

/** Room creation options (knowledge values from Sibaq). */
data class RoomOptions(
    val questionCount: Int = 10, // 5/10/15/20/30/50/100/200/500/all (-1)
    val questionSeconds: Int = 15, // 10/15/20/30
    val matchSeconds: Int? = null, // 60/120/180/300 or null
    val maxPlayers: Int = 2,
) {
    companion object {
        /** -1 means "all questions in the pool" (§7(a) — الكل). */
        const val QUESTION_COUNT_ALL = -1
        val QUESTION_COUNTS = listOf(5, 10, 15, 20, 30, 50, 100, 200, 500, QUESTION_COUNT_ALL)
        val QUESTION_SECONDS = listOf(10, 15, 20, 30)
        val MATCH_SECONDS = listOf(60, 120, 180, 300)

        /** Resolves a requested count against the real pool size. */
        fun resolveCount(requested: Int, poolSize: Int): Int = when {
            requested == QUESTION_COUNT_ALL -> poolSize
            requested <= 0 -> 10
            else -> requested.coerceAtMost(poolSize)
        }
    }
}

enum class QuizMode(val mode: String) {
    FRIEND("friend"),
    RANDOM("random"),
    ASYNC("async"),
    DAILY("daily"),
    CAMPAIGN("campaign"),
}
