package com.aistudio.rafeeq.app.quiz

import kotlin.random.Random

/**
 * The quiz bot (vs-AI campaign opponent). Knowledge values from Sibaq:
 * delay 2200 + random×3900 ms; accuracy by difficulty — easy 0.85,
 * medium 0.65, hard 0.45 (Campaign.botAccuracy / botDelayMillis hold
 * the level-based versions; this object is the pure decision logic,
 * unit-tested with a seeded Random).
 */
object QuizBot {

    /** Picks an answer index: the correct one with [accuracy] probability,
     *  otherwise a random wrong one. */
    fun pickAnswer(
        correctIndex: Int,
        optionCount: Int,
        accuracy: Double,
        random: Random = Random.Default,
    ): Int {
        if (random.nextDouble() < accuracy) return correctIndex
        val wrong = (0 until optionCount).filter { it != correctIndex }
        if (wrong.isEmpty()) return correctIndex
        return wrong.random(random)
    }

    /** Delay before the bot answers: 2200 + random×3900 ms (Sibaq). */
    fun answerDelayMillis(random: Random = Random.Default): Long =
        2200L + (random.nextDouble() * 3900).toLong()
}
