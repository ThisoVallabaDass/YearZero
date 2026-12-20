package com.yearzero.app.feature.hydration.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "water_intake", indices = [Index("day_cycle_id")])
data class WaterIntakeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "day_cycle_id") val dayCycleId: Long,
    @ColumnInfo(name = "logged_at_millis") val loggedAtMillis: Long,
    @ColumnInfo(name = "amount_ml") val amountMl: Int
)

@Dao
interface WaterDao {
    @Query("SELECT COALESCE(SUM(amount_ml), 0) FROM water_intake WHERE day_cycle_id = :cycleId")
    fun observeTotal(cycleId: Long): Flow<Int>

    @Query("SELECT COALESCE(SUM(amount_ml), 0) FROM water_intake WHERE day_cycle_id = :cycleId")
    suspend fun total(cycleId: Long): Int

    @Query("SELECT * FROM water_intake WHERE day_cycle_id = :cycleId ORDER BY logged_at_millis DESC")
    fun observeEntries(cycleId: Long): Flow<List<WaterIntakeEntity>>

    @Insert
    suspend fun insert(entry: WaterIntakeEntity): Long

    @Query("DELETE FROM water_intake WHERE id = :id")
    suspend fun delete(id: Long)
}
