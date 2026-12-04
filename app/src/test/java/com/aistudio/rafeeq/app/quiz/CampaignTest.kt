package com.aistudio.rafeeq.app.quiz

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CampaignTest {

    @Test
    fun fiftyLevelsExist() {
        assertEquals(50, Campaign.TOTAL_LEVELS)
        assertEquals(50, Campaign.allLevels().size)
    }

    @Test
    fun difficulties_progressEasyToHard() {
        assertEquals(QuizDifficulty.EASY, Campaign.level(1).difficulty)
        assertEquals(QuizDifficulty.EASY, Campaign.level(15).difficulty)
        assertEquals(QuizDifficulty.MEDIUM, Campaign.level(16).difficulty)
        assertEquals(QuizDifficulty.MEDIUM, Campaign.level(35).difficulty)
        assertEquals(QuizDifficulty.HARD, Campaign.level(36).difficulty)
        assertEquals(QuizDifficulty.HARD, Campaign.level(50).difficulty)
    }

    @Test
    fun botAccuracy_matchesKnownValues() {
        assertEquals(0.85, QuizDifficulty.EASY.botAccuracy, 0.0)
        assertEquals(0.65, QuizDifficulty.MEDIUM.botAccuracy, 0.0)
        assertEquals(0.45, QuizDifficulty.HARD.botAccuracy, 0.0)
    }

    @Test
    fun freshProgress_unlocksOnlyLevelOne() {
        val fresh = CampaignProgress.FRESH
        assertTrue(fresh.isUnlocked(1))
        assertFalse(fresh.isUnlocked(2))
        assertEquals(0, fresh.totalStars())
    }

    @Test
    fun completingLevelOne_unlocksLevelTwo() {
        val after = CampaignProgress.FRESH.withResult(1, 2)
        assertTrue(after.isUnlocked(2))
        assertFalse(after.isUnlocked(3))
        assertEquals(2, after.starsFor(1))
    }

    @Test
    fun zeroStars_doNotUnlockNextLevel() {
        val after = CampaignProgress.FRESH.withResult(1, 0)
        assertFalse(after.isUnlocked(2))
    }

    @Test
    fun bestStarsAreKept() {
        val after = CampaignProgress.FRESH.withResult(1, 1).withResult(1, 3)
        assertEquals(3, after.starsFor(1))
    }

    @Test
    fun starsThresholds() {
        assertEquals(3, Campaign.starsForResult(10, 10))
        assertEquals(2, Campaign.starsForResult(8, 10))
        assertEquals(1, Campaign.starsForResult(6, 10))
        assertEquals(0, Campaign.starsForResult(5, 10))
        assertEquals(0, Campaign.starsForResult(0, 10))
    }

    @Test
    fun levelFiftyCompletion_doesNotUnlockBeyond() {
        var progress = CampaignProgress.FRESH
        for (level in 1..50) {
            progress = progress.copy(unlockedLevel = level).withResult(level, 3)
        }
        assertEquals(50, progress.unlockedLevel)
        assertEquals(150, progress.totalStars())
    }
}
