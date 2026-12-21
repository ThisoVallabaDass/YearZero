package com.yearzero.app.feature.finance.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface PendingUpiDao {
    @Query("SELECT * FROM pending_upi WHERE status = 'PENDING' ORDER BY occurredAtEpochMillis DESC")
    fun observePending(): Flow<List<PendingUpiEntity>>

    @Query("SELECT * FROM pending_upi WHERE id = :id LIMIT 1")
    suspend fun get(id: String): PendingUpiEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfAbsent(item: PendingUpiEntity): Long

    @Query("UPDATE pending_upi SET status = :status WHERE id = :id AND status = 'PENDING'")
    suspend fun setStatus(id: String, status: PendingUpiStatus): Int

    // Keep a deleted captured expense from immediately being imported again.
    @Query("UPDATE pending_upi SET createdAtEpochMillis = :now WHERE id = :id AND status != 'PENDING'")
    suspend fun retainProcessedReference(id: String, now: Long)

    // Keep fingerprints for deduplication but purge older processed records after 90 days.
    @Query("DELETE FROM pending_upi WHERE status != 'PENDING' AND createdAtEpochMillis < :cutoff")
    suspend fun purgeOldProcessed(cutoff: Long)
}
