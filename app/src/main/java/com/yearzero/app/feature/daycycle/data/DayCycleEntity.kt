package com.yearzero.app.feature.daycycle.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

/**
 * How the wake/sleep times of a cycle were obtained.
 * AUTO = opened implicitly (e.g. water logged before any wake-up was recorded); a later
 * sleep inference or a manual "I woke up" may move its wake time.
 */
enum class SleepSource { MANUAL, INFERRED, CONFIRMED, AUTO }

/**
 * One Wake-to-Wake logical day (Architecture.md 4.1). It opens at [wakeAtMillis] and closes when the
 * next cycle starts, at which point [nextWakeAtMillis] is filled in. Every other module attaches its
 * daily data to [id].
 */
@Entity(
    tableName = "day_cycles",
    indices = [Index(value = ["logical_date"], unique = true), Index(value = ["wake_at_millis"])]
)
data class DayCycleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "logical_date") val logicalDate: LocalDate,
    @ColumnInfo(name = "wake_at_millis") val wakeAtMillis: Long,
    @ColumnInfo(name = "next_wake_at_millis") val nextWakeAtMillis: Long? = null,
    /** When the user fell asleep before this cycle's wake-up, if known. */
    @ColumnInfo(name = "sleep_start_millis") val sleepStartMillis: Long? = null,
    @ColumnInfo(name = "sleep_source") val sleepSource: SleepSource = SleepSource.MANUAL,
    // Nullable distinguishes unobserved nights (including older records) from uninterrupted nights.
    @ColumnInfo(name = "night_checks") val nightChecks: Int? = null,
    @ColumnInfo(name = "night_resets") val nightResets: Int? = null,
    @ColumnInfo(name = "night_calls") val nightCalls: Int? = null,
    @ColumnInfo(name = "longest_quiet") val longestQuiet: Long? = null,
    @ColumnInfo(name = "quiet_total") val quietTotal: Long? = null
)

/** Milliseconds slept before this cycle's wake-up, if the sleep start is known. */
fun DayCycleEntity.sleptMillis(): Long? = sleepStartMillis?.let { (wakeAtMillis - it).coerceAtLeast(0) }
