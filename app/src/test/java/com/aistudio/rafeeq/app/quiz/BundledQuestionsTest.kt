package com.aistudio.rafeeq.app.quiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fix round: the bundled offline question set (QA F2 — campaign +
 * local daily must work without the server). Every question must be
 * well-formed and sourced; a question without a source is a bug.
 */
class BundledQuestionsTest {

    @Test
    fun sixtyQuestions() {
        assertEquals(60, BundledQuestions.ALL.size)
    }

    @Test
    fun uniqueIds() {
        val ids = BundledQuestions.ALL.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all { it.startsWith("bundled-") })
    }

    @Test
    fun fourOptionsAndCorrectInRange() {
        for (q in BundledQuestions.ALL) {
            assertEquals("question ${q.id} must have 4 options", 4, q.options.size)
            assertTrue("question ${q.id} correct_option out of range", q.correct_option in 0..3)
            assertTrue("question ${q.id} has a blank option", q.options.all { it.isNotBlank() })
            assertTrue("question ${q.id} has duplicate options", q.options.toSet().size == 4)
        }
    }

    @Test
    fun everyQuestionHasASource() {
        for (q in BundledQuestions.ALL) {
            assertTrue("question ${q.id} has no source", !q.source.isNullOrBlank())
        }
    }

    @Test
    fun difficultySplit() {
        // Real split (2026-12-04): 27 easy / 18 medium / 15 hard.
        // Every pool covers the largest campaign level (14 questions).
        val byDifficulty = BundledQuestions.ALL.groupBy { it.difficulty }
        assertEquals(27, byDifficulty["easy"]?.size)
        assertEquals(18, byDifficulty["medium"]?.size)
        assertEquals(15, byDifficulty["hard"]?.size)
    }

    @Test
    fun noDuplicateQuestionText() {
        val texts = BundledQuestions.ALL.map { it.question_text }
        assertEquals(texts.size, texts.toSet().size)
    }

    @Test
    fun questionsPerDifficultyFilter() {
        // The ViewModel filters BundledQuestions.ALL by difficulty
        // string; the pool must contain the real split (27/18/15).
        val easy = BundledQuestions.ALL.filter { it.difficulty == "easy" }
        val medium = BundledQuestions.ALL.filter { it.difficulty == "medium" }
        val hard = BundledQuestions.ALL.filter { it.difficulty == "hard" }
        assertEquals(27, easy.size)
        assertEquals(18, medium.size)
        assertEquals(15, hard.size)
    }
}
