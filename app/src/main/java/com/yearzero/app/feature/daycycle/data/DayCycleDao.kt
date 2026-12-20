package com.yearzero.app.feature.daycycle.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface DayCycleDao {
    /** The open cycle: the latest one that has not been closed by a newer wake-up. */
    @Query("SELECT * FROM day_cycles WHERE next_wake_at_millis IS NULL ORDER BY wake_at_millis DESC LIMIT 1")
    fun observeActive(): Flow<DayCycleEntity?>

    @Query("SELECT * FROM day_cycles WHERE next_wake_at_millis IS NULL ORDER BY wake_at_millis DESC LIMIT 1")
    suspend fun active(): DayCycleEntity?

    @Query("SELECT * FROM day_cycles ORDER BY wake_at_millis DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<DayCycleEntity>>

    @Query("SELECT * FROM day_cycles WHERE logical_date = :isoDate LIMIT 1")
    suspend fun byLogicalDate(isoDate: String): DayCycleEntity?

    @Query("SELECT * FROM day_cycles WHERE id = :id")
    suspend fun byId(id: Long): DayCycleEntity?

    /** The cycle that was closed by the wake-up at [wakeAtMillis]. */
    @Query("SELECT * FROM day_cycles WHERE next_wake_at_millis = :wakeAtMillis LIMIT 1")
    suspend fun closedAt(wakeAtMillis: Long): DayCycleEntity?

    @Insert
    suspend fun insert(cycle: DayCycleEntity): Long

    @Update
    suspend fun update(cycle: DayCycleEntity)

    /** Closes the open cycle (if any) at [next]'s wake time and opens [next], atomically. */
    @Transaction
    suspend fun startNewCycle(next: DayCycleEntity): Long {
        active()?.let { update(it.copy(nextWakeAtMillis = next.wakeAtMillis)) }
        return insert(next)
    }

    /** Moves a cycle's wake-up (and sleep) time, keeping the previous cycle's end in step. */
    @Transaction
    suspend fun moveWake(cycle: DayCycleEntity, newWakeAt: Long, sleepStart: Long?, source: SleepSource) {
        closedAt(cycle.wakeAtMillis)?.let { update(it.copy(nextWakeAtMillis = newWakeAt)) }
        update(cycle.copy(wakeAtMillis = newWakeAt, sleepStartMillis = sleepStart, sleepSource = source))
    }
}
