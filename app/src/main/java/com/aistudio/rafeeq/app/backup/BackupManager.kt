package com.aistudio.rafeeq.app.backup

import android.content.Context
import com.aistudio.rafeeq.app.data.local.RafeeqDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File

/**
 * Backup: JSON export/import of RAFEEQ'S OWN data only (khatma progress,
 * page log, bookmarks, campaign progress, daily-challenge history).
 * There is deliberately NO import from the old apps (rule: no user-data
 * migration — Rafeeq starts clean). The file is written to the app's
 * private files dir; sharing it is the user's choice.
 */
object BackupManager {

    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    const val FILE_NAME = "rafeeq-backup.json"

    suspend fun export(context: Context, db: RafeeqDatabase): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val khatmaDao = db.khatmaDao()
            val progress = khatmaDao.getProgress()
            val completed = progress?.completedPagesJson
                ?.removeSurrounding("[", "]")
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?: emptyList()
            val dates = khatmaDao.readDates()
            val logs = dates.flatMap { date -> khatmaDao.logForDate(date) }
                .map { PageLogBackup(it.page, it.date) }
            val bookmarks = db.bookmarkDao().all().map { it.page }
            val campaign = db.campaignDao().all().associate { it.level to it.stars }
            val daily = db.dailyChallengeDao().all().associate { it.date to it.score }
            val backup = RafeeqBackup(
                app = BackupValidation.MAGIC_APP,
                format = BackupValidation.MAGIC_FORMAT,
                version = BackupValidation.CURRENT_VERSION,
                exportedAtMillis = System.currentTimeMillis(),
                khatmaCompletedPages = completed,
                khatmaLastReadPage = progress?.lastReadPage ?: 1,
                khatmaPlanDays = progress?.planDays,
                pageLog = logs,
                bookmarks = bookmarks,
                campaignStars = campaign,
                dailyChallengeScores = daily,
            )
            val file = File(context.filesDir, FILE_NAME)
            file.writeText(json.encodeToString(RafeeqBackup.serializer(), backup))
            file
        }
    }

    suspend fun import(context: Context, db: RafeeqDatabase, file: File): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val backup = json.decodeFromString<RafeeqBackup>(file.readText())
            // Magic + version + ranges: anything that is not a Rafeeq
            // backup, or that carries out-of-range values, is rejected
            // with a real error — never "imported empty" (QA F8).
            val problems = BackupValidation.validate(backup)
            require(problems.isEmpty()) { "invalid backup: ${problems.joinToString("; ")}" }
            val khatmaDao = db.khatmaDao()
            val current = khatmaDao.getProgress()
            val merged = (current?.completedPagesJson
                ?.removeSurrounding("[", "]")
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?: emptyList()) + backup.khatmaCompletedPages
            val distinct = merged.distinct().sorted()
            khatmaDao.saveProgress(
                (current ?: com.aistudio.rafeeq.app.data.local.KhatmaProgressEntity()).copy(
                    completedPagesJson = distinct.joinToString(",", "[", "]"),
                    lastReadPage = maxOf(current?.lastReadPage ?: 1, backup.khatmaLastReadPage),
                    planDays = backup.khatmaPlanDays ?: current?.planDays,
                ),
            )
            for (log in backup.pageLog) {
                // No duplicate page-log rows on repeated import (F11):
                // the same page on the same date is stored once.
                val existing = khatmaDao.logForDate(log.date)
                if (existing.any { it.page == log.page }) continue
                khatmaDao.logPage(
                    com.aistudio.rafeeq.app.data.local.PageLogEntity(
                        page = log.page,
                        date = log.date,
                        readAtMillis = System.currentTimeMillis(),
                    ),
                )
            }
            for (page in backup.bookmarks) {
                if (db.bookmarkDao().forPage(page) == null) {
                    db.bookmarkDao().add(
                        com.aistudio.rafeeq.app.data.local.BookmarkEntity(
                            page = page,
                            createdAtMillis = System.currentTimeMillis(),
                        ),
                    )
                }
            }
            for ((level, stars) in backup.campaignStars) {
                db.campaignDao().save(
                    com.aistudio.rafeeq.app.data.local.CampaignProgressEntity(
                        level = level,
                        stars = stars,
                        completedAtMillis = System.currentTimeMillis(),
                    ),
                )
            }
            // Daily-challenge history IS restored (QA F8: export wrote it,
            // import used to drop it silently).
            for ((date, score) in backup.dailyChallengeScores) {
                db.dailyChallengeDao().save(
                    com.aistudio.rafeeq.app.data.local.DailyChallengeLocalEntity(
                        date = date,
                        score = score,
                        completedAtMillis = System.currentTimeMillis(),
                    ),
                )
            }
            Unit
        }
    }
}
