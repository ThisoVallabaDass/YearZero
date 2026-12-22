package com.yearzero.app.feature.nila.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

/** One finished Wake-to-Wake day across every module (Architecture.md 4.8). Null = not measured. */
@Entity(tableName = "daily_life_summaries")
data class DailyLifeSummaryEntity(
    @PrimaryKey @ColumnInfo(name = "logical_date") val logicalDate: LocalDate,
    @ColumnInfo(name = "slept_minutes") val sleptMinutes: Int? = null,
    @ColumnInfo(name = "unlocks") val unlocks: Int? = null,
    @ColumnInfo(name = "screen_minutes") val screenMinutes: Int? = null,
    /** Screen time after your bedtime. */
    @ColumnInfo(name = "late_minutes") val lateMinutes: Int? = null,
    /** Time in apps you put a limit on. */
    @ColumnInfo(name = "limited_app_minutes") val limitedAppMinutes: Int? = null,
    @ColumnInfo(name = "top_app") val topApp: String? = null,
    @ColumnInfo(name = "top_app_minutes") val topAppMinutes: Int? = null,
    @ColumnInfo(name = "shield_hits") val shieldHits: Int = 0,
    @ColumnInfo(name = "impulse_events") val impulseEvents: Int = 0,
    @ColumnInfo(name = "impulse_lapses") val impulseLapses: Int = 0,
    @ColumnInfo(name = "water_ml") val waterMl: Int = 0,
    @ColumnInfo(name = "water_goal_ml") val waterGoalMl: Int = 2000,
    @ColumnInfo(name = "topics_done") val topicsDone: Int = 0,
    @ColumnInfo(name = "topics_overdue") val topicsOverdue: Int = 0,
    @ColumnInfo(name = "berries") val berries: Int = 0,
    @ColumnInfo(name = "workout_minutes") val workoutMinutes: Int? = null,
    /** Meal counts are null when no meal was logged. */
    @ColumnInfo(name = "clean_meals") val cleanMeals: Int? = null,
    @ColumnInfo(name = "junk_meals") val junkMeals: Int? = null,
    @ColumnInfo(name = "steps") val steps: Int? = null,
    /** Meals bought out, from the Vault's Food category; null while the Vault is empty. */
    @ColumnInfo(name = "meals_bought") val mealsBought: Int? = null
)

enum class BountySource { TOPIC, REVIEW, WATER, SLEEP, CLEAN_DAY, WORKOUT, MEAL }

/** Berries (XP). [dedupeKey] makes sure one achievement pays only once. */
@Entity(tableName = "bounty_events", indices = [Index(value = ["dedupe_key"], unique = true), Index("logical_date")])
data class BountyEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "source") val source: BountySource,
    @ColumnInfo(name = "berries") val berries: Int,
    @ColumnInfo(name = "logical_date") val logicalDate: LocalDate,
    @ColumnInfo(name = "occurred_at_millis") val occurredAtMillis: Long,
    @ColumnInfo(name = "dedupe_key") val dedupeKey: String
)

/** Captain's Log: a Markdown note. */
@Entity(tableName = "captain_notes")
data class CaptainNoteEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "body") val body: String,
    @ColumnInfo(name = "created_at_millis") val createdAtMillis: Long,
    @ColumnInfo(name = "updated_at_millis") val updatedAtMillis: Long
)

@Entity(tableName = "nila_threads")
data class NilaThreadEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "updated_at_millis") val updatedAtMillis: Long
)

@Entity(
    tableName = "nila_messages",
    foreignKeys = [ForeignKey(NilaThreadEntity::class, ["id"], ["thread_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("thread_id")]
)
data class NilaMessageEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "thread_id") val threadId: Long,
    @ColumnInfo(name = "from_user") val fromUser: Boolean,
    @ColumnInfo(name = "text") val text: String,
    /** Which AI answered, plus its sources; blank for the user's own messages. */
    @ColumnInfo(name = "footer") val footer: String = "",
    @ColumnInfo(name = "sent_at_millis") val sentAtMillis: Long
)

data class DayBerries(
    @ColumnInfo(name = "logical_date") val date: LocalDate,
    @ColumnInfo(name = "berries") val berries: Int
)

@Dao
interface NilaDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSummary(summary: DailyLifeSummaryEntity)

    @Query("SELECT * FROM daily_life_summaries WHERE logical_date = :date")
    suspend fun summary(date: LocalDate): DailyLifeSummaryEntity?

    @Query("SELECT * FROM daily_life_summaries ORDER BY logical_date DESC LIMIT :limit")
    suspend fun recentSummaries(limit: Int): List<DailyLifeSummaryEntity>

    @Query("SELECT * FROM daily_life_summaries ORDER BY logical_date DESC LIMIT :limit")
    fun observeSummaries(limit: Int): Flow<List<DailyLifeSummaryEntity>>

    // Berries
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun award(event: BountyEventEntity): Long

    @Query("SELECT COALESCE(SUM(berries), 0) FROM bounty_events")
    fun observeBounty(): Flow<Int>

    @Query("SELECT COALESCE(SUM(berries), 0) FROM bounty_events WHERE logical_date = :date")
    suspend fun berriesOn(date: LocalDate): Int

    @Query("SELECT logical_date, SUM(berries) AS berries FROM bounty_events WHERE logical_date >= :from GROUP BY logical_date ORDER BY logical_date")
    fun observeBerriesSince(from: LocalDate): Flow<List<DayBerries>>

    @Query("SELECT DISTINCT logical_date FROM bounty_events WHERE source IN ('TOPIC', 'REVIEW') ORDER BY logical_date DESC LIMIT 400")
    fun observeStudyDays(): Flow<List<LocalDate>>

    // Captain's Log
    @Query("SELECT * FROM captain_notes ORDER BY updated_at_millis DESC")
    fun observeNotes(): Flow<List<CaptainNoteEntity>>

    @Query("SELECT * FROM captain_notes WHERE id = :id")
    suspend fun note(id: Long): CaptainNoteEntity?

    @Insert
    suspend fun insertNote(note: CaptainNoteEntity): Long

    @Update
    suspend fun updateNote(note: CaptainNoteEntity)

    @Query("DELETE FROM captain_notes WHERE id = :id")
    suspend fun deleteNote(id: Long)

    // Den Den Mushi
    @Query("SELECT * FROM nila_threads ORDER BY updated_at_millis DESC")
    fun observeThreads(): Flow<List<NilaThreadEntity>>

    @Insert
    suspend fun insertThread(thread: NilaThreadEntity): Long

    @Query("UPDATE nila_threads SET updated_at_millis = :at WHERE id = :id")
    suspend fun touchThread(id: Long, at: Long)

    @Query("DELETE FROM nila_threads WHERE id = :id")
    suspend fun deleteThread(id: Long)

    @Query("SELECT * FROM nila_messages WHERE thread_id = :threadId ORDER BY id")
    fun observeMessages(threadId: Long): Flow<List<NilaMessageEntity>>

    @Query("SELECT * FROM (SELECT * FROM nila_messages WHERE thread_id = :threadId ORDER BY id DESC LIMIT :limit) ORDER BY id")
    suspend fun lastMessages(threadId: Long, limit: Int): List<NilaMessageEntity>

    @Insert
    suspend fun insertMessage(message: NilaMessageEntity): Long
}
