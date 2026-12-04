package com.aistudio.rafeeq.app.quiz

/**
 * The AI campaign: 50 levels, stars, progressive unlock — LOCAL only in
 * v1.0.0 (experience decision C1: zero Supabase change for the campaign).
 * Campaign matches NEVER enter the `matches` table (C4: Elo protection).
 *
 * Knowledge values: 50 levels; bot accuracy by difficulty — easy 0.85,
 * medium 0.65, hard 0.45; bot delay 2.2–6.1 seconds; answer points 10/5.
 */
enum class QuizDifficulty(val arabicName: String, val botAccuracy: Double) {
    EASY("سهل", 0.85),
    MEDIUM("متوسط", 0.65),
    HARD("صعب", 0.45),
}

data class CampaignLevel(
    val number: Int,
    val questionCount: Int,
    val difficulty: QuizDifficulty,
    /** Stars needed to count the level as "passed with goal". */
    val starsGoal: Int,
) {
    init {
        require(number in 1..Campaign.TOTAL_LEVELS) { "level out of range" }
    }
}

data class CampaignProgress(
    val unlockedLevel: Int,
    val completed: Map<Int, Int>, // level -> best stars (0..3)
) {
    fun starsFor(level: Int): Int = completed[level] ?: 0
    fun isUnlocked(level: Int): Boolean = level <= unlockedLevel
    fun totalStars(): Int = completed.values.sum()

    fun withResult(level: Int, stars: Int): CampaignProgress {
        require(stars in 0..3) { "stars out of range" }
        val best = maxOf(starsFor(level), stars)
        val completedNow = completed + (level to best)
        val unlockedNow = if (best >= 1 && level == unlockedLevel && level < Campaign.TOTAL_LEVELS) {
            level + 1
        } else {
            unlockedLevel
        }
        return copy(unlockedLevel = unlockedNow, completed = completedNow)
    }

    companion object {
        val FRESH = CampaignProgress(unlockedLevel = 1, completed = emptyMap())
    }
}

object Campaign {

    const val TOTAL_LEVELS = 50

    /** Bot "thinking" delay range, milliseconds (2.2–6.1 s). */
    const val BOT_DELAY_MIN_MS = 2_200L
    const val BOT_DELAY_MAX_MS = 6_100L

    /** Answer points: first correct answer 10, otherwise 5, wrong 0. */
    const val POINTS_FIRST = 10
    const val POINTS_SECOND = 5

    fun level(number: Int): CampaignLevel {
        require(number in 1..TOTAL_LEVELS) { "level out of range" }
        val difficulty = when {
            number <= 15 -> QuizDifficulty.EASY
            number <= 35 -> QuizDifficulty.MEDIUM
            else -> QuizDifficulty.HARD
        }
        val questionCount = 5 + (number - 1) % 10 // 5..14 questions
        val starsGoal = when (difficulty) {
            QuizDifficulty.EASY -> 2
            QuizDifficulty.MEDIUM -> 2
            QuizDifficulty.HARD -> 3
        }
        return CampaignLevel(number, questionCount, difficulty, starsGoal)
    }

    fun allLevels(): List<CampaignLevel> = (1..TOTAL_LEVELS).map { level(it) }

    /**
     * Stars earned for a level result: 3 for a perfect run, 2 for ≥80%
     * correct, 1 for ≥60%, otherwise 0.
     */
    fun starsForResult(correct: Int, total: Int): Int {
        require(total > 0) { "no questions answered" }
        require(correct in 0..total) { "correct out of range" }
        if (correct == total) return 3
        val ratio = correct.toDouble() / total
        return when {
            ratio >= 0.8 -> 2
            ratio >= 0.6 -> 1
            else -> 0
        }
    }
}
