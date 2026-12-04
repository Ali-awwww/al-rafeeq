package com.aistudio.rafeeq.app.quiz

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.query.Count

/**
 * Launch check (R1) — runs once at app start when the quiz is configured.
 *
 * The live questions count (502 / 965 / 865) and the live `matches`
 * UPDATE policy text are DISPUTED and UNVERIFIED because the connector
 * has no database privileges on the project. This check NEVER hardcodes
 * either value: it reads the live count from the server and verifies
 * the tables/views the quiz needs are readable. The policy text itself
 * can only be read from pg_catalog via the SQL Editor — the exact
 * queries are in supabase/LAUNCH-SEQUENCE.md step 2, to be run at
 * LAUNCH after privileges are fixed. The check reports what it found
 * and what is still unknown, honestly.
 */
data class QuizLaunchReport(
    val questionsCount: Long?,
    val questionsReadable: Boolean,
    val roomsReadable: Boolean,
    val leaderboardReadable: Boolean,
    /** Policies are NOT readable from the app — captured manually. */
    val policiesVerified: Boolean = false,
    val error: String? = null,
) {
    val ready: Boolean get() = questionsReadable && roomsReadable && leaderboardReadable && (questionsCount ?: 0) > 0
}

object QuizLaunchCheck {

    suspend fun run(client: SupabaseClient): QuizLaunchReport {
        var questionsCount: Long? = null
        var questionsReadable = false
        var roomsReadable = false
        var leaderboardReadable = false
        var error: String? = null
        try {
            val countResult = client.from("questions").select {
                count(Count.EXACT)
                filter { eq("is_active", true) }
                limit(1)
            }
            questionsCount = countResult.countOrNull()
            questionsReadable = questionsCount != null
        } catch (e: Exception) {
            error = e.message
        }
        try {
            client.from("rooms").select { limit(1) }
            roomsReadable = true
        } catch (e: Exception) {
            error = error ?: e.message
        }
        try {
            client.from("leaderboard").select { limit(1) }
            leaderboardReadable = true
        } catch (e: Exception) {
            error = error ?: e.message
        }
        return QuizLaunchReport(
            questionsCount = questionsCount,
            questionsReadable = questionsReadable,
            roomsReadable = roomsReadable,
            leaderboardReadable = leaderboardReadable,
            error = error,
        )
    }
}
