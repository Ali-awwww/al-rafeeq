package com.aistudio.rafeeq.app.khatma

import java.time.LocalDate
import kotlin.math.ceil

/**
 * Khatma (Quran completion) planning and streak logic.
 *
 * Knowledge values: plans of 30 / 60 / 90 / 180 / 365 days map to
 * 21 / 11 / 7 / 4 / 2 pages per day (604 ÷ days, rounded up). Juz
 * boundaries follow the Madinah mushaf (page where each juz starts).
 * Written fresh for Al-Rafiq; the app starts with empty data — no
 * imported khatma, no imported streak (Ali's rule §0b.2).
 */
object KhatmaLogic {

    const val TOTAL_PAGES = 604
    const val TOTAL_JUZ = 30

    val PLAN_DAYS = listOf(30, 60, 90, 180, 365)

    /** Pages per day for a plan length (ceil of 604 ÷ days). */
    fun pagesPerDay(planDays: Int): Int {
        require(planDays in PLAN_DAYS) { "unsupported plan length: $planDays" }
        return ceil(TOTAL_PAGES.toDouble() / planDays).toInt()
    }

    /** First page of each juz (index 0 = juz 1). */
    val JUZ_START_PAGES = listOf(
        1, 22, 42, 62, 82, 102, 121, 142, 162, 182,
        201, 222, 242, 262, 282, 302, 322, 342, 362, 382,
        402, 422, 442, 462, 482, 502, 522, 542, 562, 582,
    )

    fun juzForPage(page: Int): Int {
        require(page in 1..TOTAL_PAGES) { "page out of range" }
        var juz = 1
        for (i in JUZ_START_PAGES.indices) {
            if (page >= JUZ_START_PAGES[i]) juz = i + 1 else break
        }
        return juz
    }

    /** Pages in a juz that have been read, given the set of completed pages. */
    fun juzProgress(juz: Int, completedPages: Set<Int>): Pair<Int, Int> {
        require(juz in 1..TOTAL_JUZ) { "juz out of range" }
        val start = JUZ_START_PAGES[juz - 1]
        val end = if (juz < TOTAL_JUZ) JUZ_START_PAGES[juz] - 1 else TOTAL_PAGES
        val done = (start..end).count { it in completedPages }
        return done to (end - start + 1)
    }

    /**
     * Current reading streak in days. [readDates] are the dates with at
     * least one page read. The streak counts back from today; if nothing
     * was read today yet, it counts back from yesterday (the streak is
     * still alive until the day ends).
     */
    fun currentStreak(readDates: Set<LocalDate>, today: LocalDate = LocalDate.now()): Int {
        if (readDates.isEmpty()) return 0
        var cursor = if (today in readDates) today else today.minusDays(1)
        if (cursor !in readDates) return 0
        var streak = 0
        while (cursor in readDates) {
            streak++
            cursor = cursor.minusDays(1)
        }
        return streak
    }

    /** Pages still to read today to meet the daily goal. */
    fun pagesRemainingToday(dailyGoalPages: Int, pagesReadToday: Int): Int {
        return maxOf(0, dailyGoalPages - pagesReadToday)
    }
}
