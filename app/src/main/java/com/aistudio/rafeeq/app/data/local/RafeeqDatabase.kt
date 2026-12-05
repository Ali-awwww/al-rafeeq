package com.aistudio.rafeeq.app.data.local

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters

/**
 * Rafeeq local database — Room v1, fresh schema, empty on first install
 * (Ali's rule §0b.2: no user-data migration from the old apps; the user
 * starts from zero). The generated schema JSON (app/schemas/) is the
 * reference checked before tagging (rule A6).
 */
@Entity(tableName = "khatma_progress")
data class KhatmaProgressEntity(
    @PrimaryKey val id: Int = 1, // single row: one active khatma
    val dailyGoalPages: Int = 2,
    val completedPagesJson: String = "[]", // JSON array of page numbers 1..604
    val planDays: Int? = null, // 30/60/90/180/365 or null (no plan)
    val planStartedOn: String? = null, // ISO date
    val planStartCompleted: Int = 0,
    val lastReadPage: Int = 1,
    val lastReadDate: String? = null, // ISO date
    val reminderEnabled: Boolean = false,
    val reminderTime: String = "21:00",
)

@Entity(tableName = "page_log", indices = [Index("date")])
data class PageLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val page: Int,
    val date: String, // ISO date (yyyy-MM-dd)
    val readAtMillis: Long,
)

@Entity(tableName = "bookmarks", indices = [Index("page")])
data class BookmarkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val page: Int,
    // A bookmark is fundamentally a PAGE bookmark; surah/ayah are
    // optional annotations, unknown in the general case (a backup
    // stores page ints only; a page holds many ayahs, so no single
    // ayah is derivable from it). Nothing reads these two fields yet.
    val surahNumber: Int? = null,
    val ayahNumber: Int? = null,
    val note: String = "",
    val createdAtMillis: Long,
)

@Entity(tableName = "month_schedules")
data class MonthScheduleEntity(
    @PrimaryKey val id: String, // yyyy-MM
    val hijriMonthLabel: String,
    val createdAtMillis: Long,
    val status: String, // DRAFT / APPROVED / ARCHIVED
    val sourceImagePath: String? = null,
)

@Entity(
    tableName = "prayer_days",
    foreignKeys = [ForeignKey(
        entity = MonthScheduleEntity::class,
        parentColumns = ["id"],
        childColumns = ["scheduleId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("scheduleId"), Index("gregorianDate", unique = true)],
)
data class PrayerDayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scheduleId: String,
    val gregorianDate: String, // yyyy-MM-dd
    val hijriDay: Int?,
    val fajr: String,
    val dhuhr: String,
    val asr: String,
    val maghrib: String,
    val isha: String,
    val reviewFlagsJson: String = "[]",
)

@Entity(
    tableName = "scheduled_alarms",
    indices = [Index(value = ["scheduleId", "requestCode"], unique = true)],
)
data class ScheduledAlarmEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scheduleId: String,
    val prayerKey: String, // FAJR / DHUHR / ASR / MAGHRIB / ISHA / QIYAM
    val gregorianDate: String,
    val triggerAtMillis: Long,
    val requestCode: Int,
    val fired: Boolean = false,
)

@Entity(tableName = "alarm_log", indices = [Index("recordedAtMillis")])
data class AlarmLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val prayerKey: String,
    val gregorianDate: String,
    val triggerAtMillis: Long,
    val requestCode: Int,
    val outcome: String, // FIRED / MISSED / NOTIFICATION_BLOCKED / ATTEMPTED
    val recordedAtMillis: Long,
)

@Entity(tableName = "campaign_progress")
data class CampaignProgressEntity(
    @PrimaryKey val level: Int,
    val stars: Int,
    val completedAtMillis: Long,
)

@Entity(tableName = "daily_challenge_local", indices = [Index("date", unique = true)])
data class DailyChallengeLocalEntity(
    @PrimaryKey val date: String, // yyyy-MM-dd
    val score: Int,
    val completedAtMillis: Long,
)

class Converters {
    @TypeConverter
    fun fromStringList(value: List<Int>): String = value.joinToString(",")
    @TypeConverter
    fun toStringList(value: String): List<Int> =
        if (value.isBlank()) emptyList() else value.split(",").mapNotNull { it.toIntOrNull() }
}

@Dao
interface KhatmaDao {
    @Query("SELECT * FROM khatma_progress WHERE id = 1")
    suspend fun getProgress(): KhatmaProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveProgress(progress: KhatmaProgressEntity)

    @Insert
    suspend fun logPage(entry: PageLogEntity)

    @Query("SELECT DISTINCT date FROM page_log ORDER BY date DESC")
    suspend fun readDates(): List<String>

    @Query("SELECT COUNT(*) FROM page_log WHERE date = :date")
    suspend fun pagesReadOn(date: String): Int

    @Query("SELECT * FROM page_log WHERE date = :date ORDER BY readAtMillis DESC")
    suspend fun logForDate(date: String): List<PageLogEntity>
}

@Dao
interface BookmarkDao {
    @Query("SELECT * FROM bookmarks ORDER BY createdAtMillis DESC")
    suspend fun all(): List<BookmarkEntity>

    @Insert
    suspend fun add(bookmark: BookmarkEntity): Long

    @Query("DELETE FROM bookmarks WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT * FROM bookmarks WHERE page = :page LIMIT 1")
    suspend fun forPage(page: Int): BookmarkEntity?
}

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM month_schedules WHERE status = 'APPROVED' ORDER BY id DESC LIMIT 1")
    suspend fun approvedSchedule(): MonthScheduleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveSchedule(schedule: MonthScheduleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveDays(days: List<PrayerDayEntity>)

    @Query("SELECT * FROM prayer_days WHERE gregorianDate = :date LIMIT 1")
    suspend fun dayForDate(date: String): PrayerDayEntity?

    @Query("SELECT * FROM prayer_days WHERE scheduleId = :scheduleId ORDER BY gregorianDate")
    suspend fun daysForSchedule(scheduleId: String): List<PrayerDayEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveAlarm(alarm: ScheduledAlarmEntity)

    @Query("DELETE FROM scheduled_alarms WHERE triggerAtMillis < :beforeMillis")
    suspend fun deleteOldAlarms(beforeMillis: Long)

    @Insert
    suspend fun logAlarm(entry: AlarmLogEntity)

    @Query("SELECT * FROM alarm_log ORDER BY recordedAtMillis DESC LIMIT 100")
    suspend fun recentAlarmLog(): List<AlarmLogEntity>

    @Query("DELETE FROM alarm_log WHERE recordedAtMillis < :beforeMillis")
    suspend fun pruneAlarmLog(beforeMillis: Long)
}

@Dao
interface CampaignDao {
    @Query("SELECT * FROM campaign_progress ORDER BY level")
    suspend fun all(): List<CampaignProgressEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(entry: CampaignProgressEntity)
}

@Dao
interface DailyChallengeDao {
    @Query("SELECT * FROM daily_challenge_local WHERE date = :date LIMIT 1")
    suspend fun forDate(date: String): DailyChallengeLocalEntity?

    @Query("SELECT * FROM daily_challenge_local ORDER BY date")
    suspend fun all(): List<DailyChallengeLocalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(entry: DailyChallengeLocalEntity)
}

@Database(
    entities = [
        KhatmaProgressEntity::class,
        PageLogEntity::class,
        BookmarkEntity::class,
        MonthScheduleEntity::class,
        PrayerDayEntity::class,
        ScheduledAlarmEntity::class,
        AlarmLogEntity::class,
        CampaignProgressEntity::class,
        DailyChallengeLocalEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class RafeeqDatabase : RoomDatabase() {
    abstract fun khatmaDao(): KhatmaDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun scheduleDao(): ScheduleDao
    abstract fun campaignDao(): CampaignDao
    abstract fun dailyChallengeDao(): DailyChallengeDao
}
