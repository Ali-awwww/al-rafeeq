package com.aistudio.rafeeq.app.quiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class QuizBotTest {

    @Test
    fun `accuracy 1 always picks the correct answer`() {
        val rng = Random(42)
        repeat(50) {
            assertEquals(2, QuizBot.pickAnswer(correctIndex = 2, optionCount = 4, accuracy = 1.0, random = rng))
        }
    }

    @Test
    fun `accuracy 0 never picks the correct answer`() {
        val rng = Random(42)
        repeat(50) {
            val picked = QuizBot.pickAnswer(correctIndex = 2, optionCount = 4, accuracy = 0.0, random = rng)
            assertTrue(picked in 0..3 && picked != 2)
        }
    }

    @Test
    fun `same seed gives same picks`() {
        val a = (1..20).map { QuizBot.pickAnswer(1, 4, 0.65, Random(7)) }
        val b = (1..20).map { QuizBot.pickAnswer(1, 4, 0.65, Random(7)) }
        assertEquals(a, b)
    }

    @Test
    fun `delay is within 2200 to 6100 ms`() {
        val rng = Random(123)
        repeat(100) {
            val d = QuizBot.answerDelayMillis(rng)
            assertTrue(d in 2200..6100)
        }
    }

    @Test
    fun `bot accuracy matches difficulty values`() {
        // Knowledge values from Sibaq: easy 0.85 / medium 0.65 / hard 0.45.
        assertEquals(0.85, QuizDifficulty.EASY.botAccuracy, 0.0)
        assertEquals(0.65, QuizDifficulty.MEDIUM.botAccuracy, 0.0)
        assertEquals(0.45, QuizDifficulty.HARD.botAccuracy, 0.0)
    }
}
