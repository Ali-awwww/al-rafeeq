package com.aistudio.rafeeq.app.quiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fix round (reviewer F12): the tiebreak must never repeat a question
 * that was already asked in this match — the old version drew from the
 * same RNG stream as the question order and could repeat.
 */
class TiebreakAskedTest {

    @Test
    fun neverReturnsAnAskedQuestion() {
        for (round in 0..20) {
            for (total in 5..15) {
                val asked = (0 until total - 1).shuffled().take(total - 1)
                val picked = RoomSeed.tiebreakIndex("ABCDEF", round, total, asked)
                assertTrue("tiebreak returned asked $picked (round $round, total $total)", picked !in asked)
            }
        }
    }

    @Test
    fun deterministicForSameInputs() {
        val a = RoomSeed.tiebreakIndex("ABCDEF", 3, 10, listOf(1, 2, 3))
        val b = RoomSeed.tiebreakIndex("ABCDEF", 3, 10, listOf(1, 2, 3))
        assertEquals(a, b)
    }

    @Test
    fun differentRoundsCanDiffer() {
        val picks = (0..9).map { RoomSeed.tiebreakIndex("ABCDEF", it, 10, listOf(0)) }
        assertTrue(picks.toSet().size > 1)
    }

    @Test
    fun allAskedReturnsLastAsked() {
        val asked = listOf(0, 1, 2, 3, 4)
        assertEquals(4, RoomSeed.tiebreakIndex("ABCDEF", 0, 5, asked))
    }

    @Test
    fun inRange() {
        for (round in 0..10) {
            val picked = RoomSeed.tiebreakIndex("XYZ123", round, 12, listOf(5, 6))
            assertTrue(picked in 0 until 12)
        }
    }

    @Test
    fun threeArgCallStillWorks() {
        val picked = RoomSeed.tiebreakIndex("ABCDEF", 0, 10)
        assertTrue(picked in 0 until 10)
        assertNotEquals(picked, -1)
    }
}
