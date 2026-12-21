package com.yearzero.app.feature.screenguard.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** A limit on one app (Architecture.md 4.2). Null limits are off. */
@Entity(tableName = "app_restriction_rules")
data class AppRestrictionRuleEntity(
    @PrimaryKey @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "app_label") val appLabel: String,
    @ColumnInfo(name = "daily_limit_minutes") val dailyLimitMinutes: Int? = null,
    @ColumnInfo(name = "max_opens_per_hour") val maxOpensPerHour: Int? = null,
    @ColumnInfo(name = "block_during_bedtime") val blockDuringBedtime: Boolean = false,
    @ColumnInfo(name = "enabled") val enabled: Boolean = true
)

enum class BlockReason { DAILY_LIMIT, OPEN_BURST, BEDTIME }

/** One time the shield stopped an app; feeds Nila's "blocked app hits". */
@Entity(tableName = "shield_events", indices = [Index("day_cycle_id"), Index("occurred_at_millis")])
data class ShieldEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "day_cycle_id") val dayCycleId: Long?,
    @ColumnInfo(name = "occurred_at_millis") val occurredAtMillis: Long,
    @ColumnInfo(name = "package_name") val packageName: String,
    @ColumnInfo(name = "reason") val reason: BlockReason
)

@Dao
interface ScreenGuardDao {
    @Query("SELECT * FROM app_restriction_rules ORDER BY app_label COLLATE NOCASE")
    fun observeRules(): Flow<List<AppRestrictionRuleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: AppRestrictionRuleEntity)

    @Query("DELETE FROM app_restriction_rules WHERE package_name = :packageName")
    suspend fun deleteRule(packageName: String)

    @Insert
    suspend fun insertShieldEvent(event: ShieldEventEntity)

    @Query("SELECT COUNT(*) FROM shield_events WHERE occurred_at_millis >= :fromMillis")
    fun observeShieldCountSince(fromMillis: Long): Flow<Int>

    @Query("SELECT COUNT(*) FROM shield_events WHERE occurred_at_millis >= :from AND occurred_at_millis < :to")
    suspend fun shieldCount(from: Long, to: Long): Int

    @Query("SELECT * FROM app_restriction_rules")
    suspend fun rules(): List<AppRestrictionRuleEntity>
}
