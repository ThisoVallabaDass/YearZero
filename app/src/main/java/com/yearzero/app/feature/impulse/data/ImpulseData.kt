package com.yearzero.app.feature.impulse.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

enum class ImpulseOutcome {
    /** The browsing shield refused an adult site. Counts as an urge you were steered away from. */
    BLOCKED,
    /** Picked a healthy option from the urge reset. */
    RESISTED,
    /** Logged a lapse. */
    CONTINUED,
    /** Only in records from before trigger-word detection was removed; counts as a lapse. */
    REDIRECTED
}

/** Anonymised record (Architecture.md 4.4): when it happened and how it ended, nothing else. */
@Entity(tableName = "impulse_events", indices = [Index("occurred_at_millis")])
data class ImpulseEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "day_cycle_id") val dayCycleId: Long?,
    @ColumnInfo(name = "occurred_at_millis") val occurredAtMillis: Long,
    @ColumnInfo(name = "outcome") val outcome: ImpulseOutcome
)

@Dao
interface ImpulseDao {
    @Insert
    suspend fun insertEvent(event: ImpulseEventEntity): Long

    @Query("DELETE FROM impulse_events WHERE id = :id")
    suspend fun deleteEvent(id: Long)

    @Query("SELECT COUNT(*) FROM impulse_events WHERE occurred_at_millis >= :fromMillis AND outcome = 'BLOCKED'")
    fun observeBlockedSince(fromMillis: Long): Flow<Int>

    @Query("SELECT MAX(occurred_at_millis) FROM impulse_events WHERE outcome IN ('CONTINUED', 'REDIRECTED')")
    fun observeLastLapse(): Flow<Long?>

    @Query("SELECT COUNT(*) FROM impulse_events WHERE occurred_at_millis >= :fromMillis")
    fun observeCountSince(fromMillis: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM impulse_events WHERE occurred_at_millis >= :from AND occurred_at_millis < :to")
    suspend fun count(from: Long, to: Long): Int

    @Query("SELECT COUNT(*) FROM impulse_events WHERE occurred_at_millis >= :from AND occurred_at_millis < :to AND outcome IN ('CONTINUED', 'REDIRECTED')")
    suspend fun lapses(from: Long, to: Long): Int
}
