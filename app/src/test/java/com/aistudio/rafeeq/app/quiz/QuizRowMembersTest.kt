package com.aistudio.rafeeq.app.quiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Fix round 2 (reviewer N1): the 7 snake_case sites in QuizRepository.
 * RoomRow/MatchRow declare snake_case properties (claimed_by,
 * started_at, winner_id, finished_at) — the fix round used camelCase
 * references that do not exist, which broke the whole app build. These
 * tests are a COMPILE-level proof: `RoomRow::claimed_by`,
 * `room.copy(claimed_by = ...)` and friends only compile when the
 * names are exactly the declared ones, and the assertions prove the
 * copy carries the claim through (join-by-code / claim-random /
 * finish-match).
 */
class QuizRowMembersTest {

    private fun room() = RoomRow(
        id = "r1",
        code = "ABCDEF",
        host_id = "host1",
        status = "waiting",
        mode = "friend",
        created_at = "2026-12-04T00:00:00Z",
    )

    private fun match() = MatchRow(
        id = "m1",
        room_id = "r1",
        player1_id = "host1",
        status = "playing",
        match_type = "friend",
        created_at = "2026-12-04T00:00:00Z",
    )

    @Test
    fun roomRowSnakeCasePropertyRefsExist() {
        // The exact references QuizRepository uses (joinRoomByCode,
        // claimRandomRoom) — a camelCase name here would not compile.
        assertEquals("claimed_by", RoomRow::claimed_by.name)
        assertEquals("started_at", RoomRow::started_at.name)
        assertEquals("status", RoomRow::status.name)
    }

    @Test
    fun matchRowSnakeCasePropertyRefsExist() {
        // The exact references finishMatch uses.
        assertEquals("winner_id", MatchRow::winner_id.name)
        assertEquals("finished_at", MatchRow::finished_at.name)
        assertEquals("status", MatchRow::status.name)
    }

    @Test
    fun roomCopyCarriesClaim() {
        // joinRoomByCode / claimRandomRoom: room.copy(status =
        // "playing", claimed_by = uid) — claimed_by is the declared
        // name; claimedBy would not compile.
        val claimed = room().copy(status = "playing", claimed_by = "joiner1")
        assertEquals("playing", claimed.status)
        assertEquals("joiner1", claimed.claimed_by)
        assertNull(room().claimed_by)
    }

    @Test
    fun matchCopyCarriesWinnerAndFinish() {
        // finishMatch: copy(winner_id = ..., finished_at = ...).
        val finished = match().copy(winner_id = "host1", finished_at = "2026-12-04T01:00:00Z")
        assertEquals("host1", finished.winner_id)
        assertEquals("2026-12-04T01:00:00Z", finished.finished_at)
        assertNull(match().winner_id)
    }
}
