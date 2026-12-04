package com.aistudio.rafeeq.app.backup

import kotlinx.serialization.Serializable

/**
 * The backup file format (pure — unit-tested locally in
 * BackupValidationTest). Lives here, not in BackupManager (which needs
 * Context + Room), so the format and its validation stay compilable
 * and testable without Android.
 */
@Serializable
data class RafeeqBackup(
    /** Format magic — REQUIRED (no default): a file without these exact
     *  values is not a Rafeeq backup and import rejects it (QA F8). */
    val app: String,
    val format: String,
    val version: Int = 1,
    val exportedAtMillis: Long,
    val khatmaCompletedPages: List<Int> = emptyList(),
    val khatmaLastReadPage: Int = 1,
    val khatmaPlanDays: Int? = null,
    val pageLog: List<PageLogBackup> = emptyList(),
    val bookmarks: List<Int> = emptyList(),
    val campaignStars: Map<Int, Int> = emptyMap(),
    val dailyChallengeScores: Map<String, Int> = emptyMap(),
)

@Serializable
data class PageLogBackup(val page: Int, val date: String)
object BackupValidation {

    const val MAGIC_APP = "rafeeq"
    const val MAGIC_FORMAT = "rafeeq-backup"
    const val CURRENT_VERSION = 1

    /** Returns the list of problems; empty means the backup is valid. */
    fun validate(backup: RafeeqBackup): List<String> {
        val problems = mutableListOf<String>()
        if (backup.app != MAGIC_APP) problems += "not a Rafeeq backup (app=${backup.app})"
        if (backup.format != MAGIC_FORMAT) problems += "unknown backup format (${backup.format})"
        if (backup.version != CURRENT_VERSION) problems += "unsupported backup version ${backup.version}"
        if (backup.exportedAtMillis <= 0) problems += "missing export time"
        if (backup.khatmaLastReadPage !in 1..604) problems += "last read page out of range: ${backup.khatmaLastReadPage}"
        if (backup.khatmaPlanDays != null && backup.khatmaPlanDays !in listOf(30, 60, 90, 180, 365)) {
            problems += "unknown khatma plan: ${backup.khatmaPlanDays}"
        }
        for (page in backup.khatmaCompletedPages) {
            if (page !in 1..604) { problems += "completed page out of range: $page"; break }
        }
        for (log in backup.pageLog) {
            if (log.page !in 1..604) { problems += "page-log page out of range: ${log.page}"; break }
        }
        for (page in backup.bookmarks) {
            if (page !in 1..604) { problems += "bookmark page out of range: $page"; break }
        }
        for ((level, stars) in backup.campaignStars) {
            if (level !in 1..50 || stars !in 0..3) { problems += "campaign entry out of range: level $level = $stars stars"; break }
        }
        for ((date, score) in backup.dailyChallengeScores) {
            if (score < 0 || runCatching { java.time.LocalDate.parse(date) }.isFailure) {
                problems += "daily-challenge entry invalid: $date = $score"; break
            }
        }
        return problems
    }
}
