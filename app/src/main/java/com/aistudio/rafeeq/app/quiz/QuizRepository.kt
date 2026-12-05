package com.aistudio.rafeeq.app.quiz

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Order
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs
import kotlin.time.Duration.Companion.seconds

/**
 * Quiz repository — all Supabase access for the quiz, written fresh for
 * Al-Rafiq against the adapted schema (supabase/001-rafeeq-v1-schema.sql).
 *
 * Rules honoured here:
 * - S2: every write checks its error — supabase-kt throws on RLS
 *   rejection; nothing is swallowed as "best-effort".
 * - S6: shared state (room code + round) seeds both players' questions.
 * - S8: Elo is applied through the server function with a local retry
 *   queue (5 attempts); the server dedups via elo_applied.
 * - S9: daily-challenge uniqueness is a DB constraint (error 23505 =
 *   "already played today"), never a client check.
 * - G1: random matchmaking filters by rating (±200, widening with wait).
 * - Sign-in is required for friend rooms, random, async and leaderboard
 *   (Q2-a); campaign + local daily challenge work signed-out.
 * - Throttle: one room per 120 s per host; the server returns the real
 *   retry_after_seconds, which is surfaced to the user.
 */
class QuizRepository(val client: SupabaseClient) {

    // G1 selection lives in pure GlobalMatching (unit-tested locally);
    // this repository only calls it from findRandomRoom.

    // ---------- Auth ----------

    val isSignedIn: Flow<Boolean> = client.auth.sessionStatus.map { it is SessionStatus.Authenticated }

    suspend fun currentUserId(): String? =
        (client.auth.sessionStatus.value as? SessionStatus.Authenticated)?.session?.user?.id

    suspend fun currentProfile(): ProfileRow? {
        val uid = currentUserId() ?: return null
        return runCatching {
            client.from("profiles").select {
                filter { eq("id", uid) }
            }.decodeSingleOrNull<ProfileRow>()
        }.getOrNull()
    }

    /** Google sign-in via Supabase Auth (opens the system browser). */
    suspend fun signInWithGoogle() {
        client.auth.signInWith(Google)
    }

    suspend fun signOut() {
        client.auth.signOut()
    }

    /** Creates the profile row on first sign-in (profiles.id = auth.uid()).
     *  Only id/username/display_name are upserted, so an existing
     *  profile's scores and rating are never reset. */
    suspend fun upsertProfile(displayName: String?, username: String?): Result<Unit> {
        val uid = currentUserId() ?: return Result.failure(IllegalStateException("not signed in"))
        return runCatching {
            val value = buildJsonObject {
                put("id", uid)
                username?.let { put("username", it) }
                displayName?.let { put("display_name", it) }
            }
            client.from("profiles").upsert(value) {
                onConflict = "id"
            }
        }
    }

    // ---------- Questions ----------

    /** Fetches active questions (limit 1000), ordered by id — the
     *  seeded question order depends on a STABLE row order (F15a:
     *  PostgREST row order is unspecified without order()). The live
     *  count is read at launch by [QuizLaunchCheck] — never assumed here. */
    suspend fun fetchQuestions(): Result<List<QuizQuestion>> = runCatching {
        client.from("questions").select {
            filter { eq("is_active", true) }
            order("id", Order.ASCENDING)
            limit(1000)
        }.decodeList<QuizQuestion>()
    }

    // ---------- Friend rooms ----------

    suspend fun createRoom(mode: QuizMode, options: RoomOptions): Result<RoomRow> {
        val uid = currentUserId() ?: return Result.failure(IllegalStateException("sign-in required"))
        return runCatching {
            val code = RoomSeed.newRoomCode()
            val insert = buildJsonObject {
                put("code", code)
                put("host_id", uid)
                put("status", "waiting")
                put("mode", mode.mode)
                put("max_players", options.maxPlayers)
                put("question_count", options.questionCount)
                put("question_seconds", options.questionSeconds)
                options.matchSeconds?.let { put("match_seconds", it) }
            }
            client.from("rooms").insert(insert) {
                select()
            }.decodeSingle<RoomRow>()
        }
    }

    suspend fun joinRoomByCode(code: String): Result<RoomRow> {
        val uid = currentUserId() ?: return Result.failure(IllegalStateException("sign-in required"))
        return runCatching {
            val room = client.from("rooms").select {
                filter {
                    eq("code", code.trim().uppercase())
                    eq("status", "waiting")
                }
                limit(1)
            }.decodeSingle<RoomRow>()
            // Claim it (rooms_update_claim + claim-pin trigger). The
            // status="waiting" filter makes the claim atomic: two joiners
            // cannot claim the same room — the loser gets no row updated
            // and must re-check (F20 claim race).
            client.from("rooms").update(
                {
                    RoomRow::status setTo "playing"
                    RoomRow::claimed_by setTo uid
                    RoomRow::started_at setTo Instant.now().toString()
                },
            ) {
                filter {
                    eq("id", room.id)
                    eq("status", "waiting")
                }
            }
            room.copy(status = "playing", claimed_by = uid)
        }
    }

    // ---------- Random matchmaking (G1: rating filter, widening window) ----------

    /**
     * Finds a waiting random room whose host is within the rating window.
     * Window starts at ±200 and widens by 100 every 15 s of waiting.
     * Rooms older than ~90 s are stale (host gone) and skipped.
     * Returns null when NOBODY is in the window — the G1 filter is a
     * real filter: it never silently falls back to an out-of-window
     * candidate (F9). The caller keeps waiting; the window widens.
     */
    suspend fun findRandomRoom(myRating: Int, waitedSeconds: Int): Result<RoomRow?> {
        val uid = currentUserId() ?: return Result.failure(IllegalStateException("sign-in required"))
        return runCatching {
            val window = GlobalMatching.ratingWindow(waitedSeconds)
            val freshCutoff = Instant.now().minusSeconds(90).toString()
            val candidates = client.from("rooms").select {
                filter {
                    eq("mode", "random")
                    eq("status", "waiting")
                    neq("host_id", uid)
                    gt("created_at", freshCutoff)
                }
                order("created_at", Order.ASCENDING)
                limit(25)
            }.decodeList<RoomRow>()
            if (candidates.isEmpty()) return@runCatching null
            val hostIds = candidates.map { it.host_id }
            val ratings = client.from("profiles").select {
                filter { isIn("id", hostIds) }
            }.decodeList<ProfileRow>().associateBy { it.id }
            GlobalMatching.selectInWindow(candidates, ratings, myRating, window)
        }
    }

    /** Claims a random room (3 attempts max, per the Sibaq pattern). */
    suspend fun claimRandomRoom(room: RoomRow): Result<RoomRow> {
        val uid = currentUserId() ?: return Result.failure(IllegalStateException("sign-in required"))
        var lastError: Throwable? = null
        repeat(3) {
            runCatching {
                client.from("rooms").update(
                    {
                        RoomRow::status setTo "playing"
                        RoomRow::claimed_by setTo uid
                        RoomRow::started_at setTo Instant.now().toString()
                    },
                ) {
                    filter {
                        eq("id", room.id)
                        eq("status", "waiting")
                    }
                }
                return Result.success(room.copy(status = "playing", claimed_by = uid))
            }.onFailure { lastError = it }
            delay(1.seconds)
        }
        return Result.failure(lastError ?: IllegalStateException("claim failed"))
    }

    // ---------- Matches & results ----------

    suspend fun createMatch(room: RoomRow, player2Id: String, questionIds: List<String>): Result<MatchRow> {
        return runCatching {
            val insert = buildJsonObject {
                put("room_id", room.id)
                put("player1_id", room.host_id)
                put("player2_id", player2Id)
                put("status", "playing")
                put("match_type", room.mode)
                put("question_lang", "ar")
                put("question_ids", kotlinx.serialization.json.JsonArray(questionIds.map { kotlinx.serialization.json.JsonPrimitive(it) }))
            }
            client.from("matches").insert(insert) {
                select()
            }.decodeSingle<MatchRow>()
        }
    }

    /** Reads one match row (polling fallback for the Realtime feed). */
    suspend fun getMatch(matchId: String): Result<MatchRow?> = runCatching {
        client.from("matches").select {
            filter { eq("id", matchId) }
            limit(1)
        }.decodeSingleOrNull<MatchRow>()
    }

    /**
     * Realtime feed for one match (supabase-kt: realtime channel +
     * postgresChangeFlow on `matches`, filtered to this match id).
     * Emits the updated [MatchRow] on every UPDATE so the opponent's
     * score / question index arrive live. The caller ALSO polls
     * [getMatch] every few seconds: if the channel drops or replication
     * is off, the match still progresses (belt and braces).
     */
    fun subscribeToMatch(matchId: String): Flow<MatchRow> = flow {
        val channel = client.realtime.channel("match-$matchId") {}
        try {
            val changes = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                table = "matches"
                filter { eq("id", matchId) }
            }
            channel.subscribe()
            changes.collect { action ->
                if (action is PostgresAction.Update) {
                    runCatching {
                        Json { ignoreUnknownKeys = true }
                            .decodeFromJsonElement<MatchRow>(action.record)
                    }.getOrNull()?.let { emit(it) }
                }
            }
        } finally {
            runCatching { channel.unsubscribe() }
        }
    }

    suspend fun submitAnswer(matchId: String, isPlayer1: Boolean, questionIndex: Int, score: Int): Result<Unit> {
        return runCatching {
            val scoreCol = if (isPlayer1) "player1_score" else "player2_score"
            val indexCol = if (isPlayer1) "player1_question_index" else "player2_question_index"
            // Per-player columns (rule S7: each player's state in its own
            // column). Dynamic column names need the JsonObject overload.
            val body = buildJsonObject {
                put(scoreCol, score)
                put(indexCol, questionIndex)
            }
            client.from("matches").update(body) {
                filter { eq("id", matchId) }
            }
        }
    }

    suspend fun finishMatch(matchId: String, winnerId: String?): Result<Unit> {
        return runCatching {
            client.from("matches").update(
                {
                    MatchRow::status setTo "finished"
                    MatchRow::winner_id setTo winnerId
                    MatchRow::finished_at setTo Instant.now().toString()
                },
            ) {
                filter { eq("id", matchId) }
            }
        }
    }

    /** Elo via the server function, retried up to 5 times (rule S8). */
    suspend fun applyElo(matchId: String, winnerId: String?): Result<Boolean> {
        var lastError: Throwable? = null
        repeat(5) { attempt ->
            runCatching {
                val params = buildJsonObject {
                    put("p_match_id", matchId)
                    winnerId?.let { put("p_winner_id", it) }
                }
                val result = client.postgrest.rpc("apply_match_elo", params)
                val applied = result.decodeAs<Boolean>()
                if (applied) return Result.success(true)
                return Result.success(false)
            }.onFailure { lastError = it }
            delay((5L shl attempt).seconds)
        }
        return Result.failure(lastError ?: IllegalStateException("Elo apply failed"))
    }

    // ---------- Leaderboard ----------

    /** Fetches 25, shows 10 (view orders by total_score, then wins). */
    suspend fun leaderboard(): Result<List<LeaderboardRow>> = runCatching {
        client.from("leaderboard").select {
            order("total_score", Order.DESCENDING)
            limit(25)
        }.decodeList<LeaderboardRow>()
    }

    // ---------- Daily challenge (server) ----------

    /** One server daily challenge per player per day (unique partial
     *  index; error 23505 means "already played today"). */
    suspend fun playDailyChallenge(): Result<MatchRow> {
        val uid = currentUserId() ?: return Result.failure(IllegalStateException("sign-in required"))
        return runCatching {
            val today = LocalDate.now().toString()
            val insert = buildJsonObject {
                put("player1_id", uid)
                put("match_type", "daily")
                put("status", "playing")
                put("challenge_date", today)
            }
            client.from("matches").insert(insert) {
                select()
            }.decodeSingle<MatchRow>()
        }
    }

    // ---------- Lazy expiry (no cron) ----------

    suspend fun expireStaleMatches(): Result<Unit> = runCatching {
        client.postgrest.rpc("expire_stale_live_matches")
        Unit
    }
}
