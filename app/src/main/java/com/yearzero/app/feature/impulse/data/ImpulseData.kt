package com.yearzero.app.feature.impulse.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

enum class ImpulseOutcome {
    /** Picked a healthy option from the popup. */
    RESISTED,
    /** Chose "continue anyway". */
    CONTINUED,
    /** Kept going after the warning; sent home and to YouTube. */
    REDIRECTED
}

/**
 * Anonymised record (Architecture.md 4.4): when it happened and how it ended. Never the text,
 * the address or the app.
 */
@Entity(tableName = "impulse_events", indices = [Index("occurred_at_millis")])
data class ImpulseEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "day_cycle_id") val dayCycleId: Long?,
    @ColumnInfo(name = "occurred_at_millis") val occurredAtMillis: Long,
    @ColumnInfo(name = "outcome") val outcome: ImpulseOutcome
)

/** A user-added trigger word, phrase or domain. */
@Entity(tableName = "trigger_keywords", indices = [Index(value = ["phrase"], unique = true)])
data class TriggerKeywordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "phrase") val phrase: String
)

@Dao
interface ImpulseDao {
    @Insert
    suspend fun insertEvent(event: ImpulseEventEntity)

    @Query("SELECT MAX(occurred_at_millis) FROM impulse_events WHERE outcome IN ('CONTINUED', 'REDIRECTED')")
    fun observeLastLapse(): Flow<Long?>

    @Query("SELECT COUNT(*) FROM impulse_events WHERE occurred_at_millis >= :fromMillis")
    fun observeCountSince(fromMillis: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM impulse_events WHERE occurred_at_millis >= :from AND occurred_at_millis < :to")
    suspend fun count(from: Long, to: Long): Int

    @Query("SELECT COUNT(*) FROM impulse_events WHERE occurred_at_millis >= :from AND occurred_at_millis < :to AND outcome IN ('CONTINUED', 'REDIRECTED')")
    suspend fun lapses(from: Long, to: Long): Int

    @Query("SELECT * FROM trigger_keywords ORDER BY phrase")
    fun observeKeywords(): Flow<List<TriggerKeywordEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertKeyword(keyword: TriggerKeywordEntity)

    @Query("DELETE FROM trigger_keywords WHERE id = :id")
    suspend fun deleteKeyword(id: Long)
}
