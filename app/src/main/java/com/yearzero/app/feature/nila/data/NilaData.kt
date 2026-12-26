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
import androidx.room.Transaction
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
    @ColumnInfo(name = "meals_bought") val mealsBought: Int? = null,
    /** From logged meals that have a calorie count; null when none has. */
    @ColumnInfo(name = "calories") val calories: Int? = null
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

/** Something you allow yourself once you have the berries for it. You name it and set its price. */
@Entity(tableName = "treats")
data class TreatEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "price") val price: Int,
    @ColumnInfo(name = "created_at_millis") val createdAtMillis: Long
)

/** A treat you have taken. It keeps its own name and price, so deleting or repricing a treat never changes the past. */
@Entity(tableName = "treats_taken")
data class TreatTakenEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "price") val price: Int,
    @ColumnInfo(name = "logical_date") val logicalDate: LocalDate,
    @ColumnInfo(name = "taken_at_millis") val takenAtMillis: Long
)

/** What one kind of effort has paid on one day. */
data class SourceBerries(
    @ColumnInfo(name = "source") val source: BountySource,
    @ColumnInfo(name = "berries") val berries: Int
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
    @ColumnInfo(name = "sent_at_millis") val sentAtMillis: Long,
    /** The interactive part (chips, quiz, flashcards), as JSON; see NilaExtras. */
    @ColumnInfo(name = "extras", defaultValue = "") val extras: String = ""
)

data class DayBerries(
    @ColumnInfo(name = "logical_date") val date: LocalDate,
    @ColumnInfo(name = "berries") val berries: Int
)

/** A chat in the list: its name, when you last wrote in it, and its latest message. */
data class ThreadPreview(
    @ColumnInfo(name = "id") val id: Long,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "updated_at_millis") val updatedAtMillis: Long,
    /** Null for a chat with no messages yet. */
    @ColumnInfo(name = "last_text") val lastText: String?,
    @ColumnInfo(name = "last_from_user") val lastFromUser: Boolean?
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

    /** Berries you can spend: all you have earned, less the treats you have taken. */
    @Query("SELECT (SELECT COALESCE(SUM(berries), 0) FROM bounty_events) - (SELECT COALESCE(SUM(price), 0) FROM treats_taken)")
    fun observeBounty(): Flow<Int>

    @Query("SELECT (SELECT COALESCE(SUM(berries), 0) FROM bounty_events) - (SELECT COALESCE(SUM(price), 0) FROM treats_taken)")
    suspend fun bounty(): Int

    @Query("SELECT COALESCE(SUM(berries), 0) FROM bounty_events")
    fun observeEarned(): Flow<Int>

    @Query("SELECT source, SUM(berries) AS berries FROM bounty_events WHERE logical_date = :date GROUP BY source")
    fun observeSources(date: LocalDate): Flow<List<SourceBerries>>

    @Query("SELECT * FROM treats ORDER BY price, id")
    fun observeTreats(): Flow<List<TreatEntity>>

    @Query("SELECT * FROM treats_taken ORDER BY id DESC LIMIT :limit")
    fun observeTaken(limit: Int): Flow<List<TreatTakenEntity>>

    @Insert
    suspend fun addTreat(treat: TreatEntity): Long

    @Query("DELETE FROM treats WHERE id = :id")
    suspend fun deleteTreat(id: Long)

    @Insert
    suspend fun insertTaken(taken: TreatTakenEntity): Long

    @Query("DELETE FROM treats_taken WHERE id = :id")
    suspend fun returnTreat(id: Long)

    @Query("SELECT MAX(taken_at_millis) FROM treats_taken")
    suspend fun lastTaken(): Long?

    /** Takes a treat if there are berries enough. Checked in one go, and a double tap takes it only once. */
    @Transaction
    suspend fun take(treat: TreatEntity, date: LocalDate, at: Long): Boolean {
        if (treat.price <= 0 || bounty() < treat.price) return false
        if (lastTaken()?.let { at - it in 0 until 2000 } == true) return false
        insertTaken(TreatTakenEntity(name = treat.name, price = treat.price, logicalDate = date, takenAtMillis = at))
        return true
    }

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

    // Conversations with Nila
    @Query(
        """
        SELECT t.id, t.title, t.updated_at_millis,
            (SELECT m.text FROM nila_messages m WHERE m.thread_id = t.id ORDER BY m.id DESC LIMIT 1) AS last_text,
            (SELECT m.from_user FROM nila_messages m WHERE m.thread_id = t.id ORDER BY m.id DESC LIMIT 1) AS last_from_user
        FROM nila_threads t ORDER BY t.updated_at_millis DESC
        """
    )
    fun observeThreadPreviews(): Flow<List<ThreadPreview>>

    @Insert
    suspend fun insertThread(thread: NilaThreadEntity): Long

    @Query("UPDATE nila_threads SET updated_at_millis = :at WHERE id = :id")
    suspend fun touchThread(id: Long, at: Long)

    @Query("UPDATE nila_threads SET title = :title WHERE id = :id")
    suspend fun renameThread(id: Long, title: String)

    @Query("DELETE FROM nila_threads WHERE id = :id")
    suspend fun deleteThread(id: Long)

    @Query("SELECT * FROM nila_messages WHERE thread_id = :threadId ORDER BY id")
    fun observeMessages(threadId: Long): Flow<List<NilaMessageEntity>>

    @Query("SELECT * FROM (SELECT * FROM nila_messages WHERE thread_id = :threadId ORDER BY id DESC LIMIT :limit) ORDER BY id")
    suspend fun lastMessages(threadId: Long, limit: Int): List<NilaMessageEntity>

    @Insert
    suspend fun insertMessage(message: NilaMessageEntity): Long

    @Query("SELECT * FROM nila_messages WHERE id = :id")
    suspend fun message(id: Long): NilaMessageEntity?

    @Update
    suspend fun updateMessage(message: NilaMessageEntity)
}
