package com.aistudio.rafeeq.app.quiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Friend-room seed determinism (experience rule S6): the same room code
 * and round must give both players the same questions, in the same order.
 */
class RoomSeedTest {

    @Test
    fun sameCodeAndRound_givesSameOrder() {
        val first = RoomSeed.questionOrder("K7M2QX", round = 1, totalQuestions = 500, count = 10)
        val second = RoomSeed.questionOrder("K7M2QX", round = 1, totalQuestions = 500, count = 10)
        assertEquals(first, second)
    }

    @Test
    fun order_isAValidPermutationSlice() {
        val order = RoomSeed.questionOrder("K7M2QX", round = 1, totalQuestions = 500, count = 10)
        assertEquals(10, order.size)
        assertEquals(10, order.toSet().size)
        assertTrue(order.all { it in 0 until 500 })
    }

    @Test
    fun differentRound_givesDifferentOrder() {
        val r1 = RoomSeed.questionOrder("K7M2QX", round = 1, totalQuestions = 500, count = 10)
        val r2 = RoomSeed.questionOrder("K7M2QX", round = 2, totalQuestions = 500, count = 10)
        assertNotEquals(r1, r2)
    }

    @Test
    fun differentCode_givesDifferentOrder() {
        val a = RoomSeed.questionOrder("K7M2QX", round = 1, totalQuestions = 500, count = 10)
        val b = RoomSeed.questionOrder("AAAAAA", round = 1, totalQuestions = 500, count = 10)
        assertNotEquals(a, b)
    }

    @Test
    fun tiebreak_isDeterministicAndInRange() {
        val first = RoomSeed.tiebreakIndex("K7M2QX", round = 3, totalQuestions = 500)
        val second = RoomSeed.tiebreakIndex("K7M2QX", round = 3, totalQuestions = 500)
        assertEquals(first, second)
        assertTrue(first in 0 until 500)
    }

    @Test
    fun roomSeed_isCaseInsensitive() {
        assertEquals(roomSeed("k7m2qx"), roomSeed("K7M2QX"))
    }

    @Test
    fun newRoomCode_hasSixAllowedChars() {
        val code = RoomSeed.newRoomCode()
        assertEquals(6, code.length)
        assertTrue(code.all { it in "ABCDEFGHJKMNPQRSTUVWXYZ23456789" })
    }

    @Test
    fun mulberry32_isDeterministic() {
        val a = Mulberry32(42)
        val b = Mulberry32(42)
        repeat(100) { assertEquals(a.nextUInt(), b.nextUInt()) }
    }
}
