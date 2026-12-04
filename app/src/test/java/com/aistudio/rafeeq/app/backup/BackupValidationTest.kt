package com.aistudio.rafeeq.app.backup

import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Fix round (QA F8): a backup file is a Rafeeq backup ONLY if it
 * carries the format magic (app="rafeeq", format="rafeeq-backup",
 * version=1). Anything else is rejected — never "imported empty".
 * Import must restore dailyChallengeScores (export writes it).
 */
class BackupValidationTest {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    private fun validBackup() = RafeeqBackup(
        app = BackupValidation.MAGIC_APP,
        format = BackupValidation.MAGIC_FORMAT,
        version = 1,
        exportedAtMillis = 1_700_000_000_000L,
        khatmaCompletedPages = listOf(1, 2, 3),
        khatmaLastReadPage = 3,
        khatmaPlanDays = 30,
        pageLog = listOf(PageLogBackup(1, "2026-12-04")),
        bookmarks = listOf(1, 2),
        campaignStars = mapOf(1 to 3, 2 to 2),
        dailyChallengeScores = mapOf("2026-12-03" to 80, "2026-12-04" to 90),
    )

    @Test
    fun validBackupPasses() {
        assertTrue(BackupValidation.validate(validBackup()).isEmpty())
    }

    @Test
    fun wrongAppRejected() {
        val problems = BackupValidation.validate(validBackup().copy(app = "muslim-assistant"))
        assertTrue(problems.any { it.contains("not a Rafeeq backup") })
    }

    @Test
    fun wrongFormatRejected() {
        val problems = BackupValidation.validate(validBackup().copy(format = "other-backup"))
        assertTrue(problems.any { it.contains("unknown backup format") })
    }

    @Test
    fun wrongVersionRejected() {
        val problems = BackupValidation.validate(validBackup().copy(version = 2))
        assertTrue(problems.any { it.contains("unsupported backup version") })
    }

    @Test
    fun pageOutOfRangeRejected() {
        val problems = BackupValidation.validate(validBackup().copy(khatmaLastReadPage = 605))
        assertTrue(problems.any { it.contains("out of range") })
    }

    @Test
    fun negativeDailyScoreRejected() {
        val problems = BackupValidation.validate(
            validBackup().copy(dailyChallengeScores = mapOf("2026-12-04" to -5)),
        )
        assertTrue(problems.any { it.contains("daily-challenge") })
    }

    @Test
    fun badDailyDateRejected() {
        val problems = BackupValidation.validate(
            validBackup().copy(dailyChallengeScores = mapOf("not-a-date" to 50)),
        )
        assertTrue(problems.any { it.contains("daily-challenge") })
    }

    @Test
    fun starsOutOfRangeRejected() {
        val problems = BackupValidation.validate(validBackup().copy(campaignStars = mapOf(1 to 4)))
        assertTrue(problems.any { it.contains("out of range") })
    }

    @Test
    fun unknownPlanRejected() {
        val problems = BackupValidation.validate(validBackup().copy(khatmaPlanDays = 45))
        assertTrue(problems.any { it.contains("unknown khatma plan") })
    }

    @Test
    fun roundTripPreservesDailyScores() {
        val original = validBackup()
        val encoded = json.encodeToString(original)
        val decoded = json.decodeFromString<RafeeqBackup>(encoded)
        assertEquals(original.dailyChallengeScores, decoded.dailyChallengeScores)
        assertEquals(original.campaignStars, decoded.campaignStars)
        assertEquals(original.app, decoded.app)
        assertEquals(original.format, decoded.format)
    }

    @Test
    fun magicLessJsonFailsToDecode() {
        // An old-style backup (or another app's export) without the
        // required magic fields cannot even be decoded — the fields
        // have no defaults, so decode throws instead of silently
        // producing an empty backup.
        val legacy = """{"version":1,"exportedAtMillis":1700000000000}"""
        var failed = false
        try {
            json.decodeFromString<RafeeqBackup>(legacy)
        } catch (e: Exception) {
            failed = true
        }
        assertTrue(failed)
    }
}
