package com.yearzero.app.feature.hydration

import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

data class HydrationStatus(
    val cycleId: Long?,
    val consumedMl: Int,
    val goalMl: Int,
    val expectedMl: Int
) {
    val remainingMl: Int get() = (goalMl - consumedMl).coerceAtLeast(0)
    val behindMl: Int get() = (expectedMl - consumedMl).coerceAtLeast(0)
    val progress: Float get() = if (goalMl <= 0) 1f else (consumedMl.toFloat() / goalMl).coerceIn(0f, 1f)
    val goalReached: Boolean get() = consumedMl >= goalMl
}

/** Adaptive pacing across the awake hours (Architecture.md 4.3). */
object HydrationPacer {
    /** Aim to finish an hour before bed, so you aren't up all night. */
    const val FINISH_BEFORE_BED_MILLIS = 60 * 60 * 1000L
    const val TAKEOVER_BEHIND_ML = 400
    const val TAKEOVER_AFTER_IGNORED = 2

    fun expectedByNow(goalMl: Int, wakeAt: Long, bedtimeAt: Long, now: Long): Int {
        val end = bedtimeAt - FINISH_BEFORE_BED_MILLIS
        if (end <= wakeAt) return goalMl
        val fraction = ((now - wakeAt).toDouble() / (end - wakeAt)).coerceIn(0.0, 1.0)
        return (goalMl * fraction).roundToInt()
    }

    /** Tier 2 (full-screen) when more than 400 ml behind or after 2 ignored reminders. */
    fun shouldTakeover(behindMl: Int, ignoredReminders: Int): Boolean =
        behindMl > TAKEOVER_BEHIND_ML || ignoredReminders >= TAKEOVER_AFTER_IGNORED

    /** The bedtime that ends the day started at [wakeAt] (at least 4 hours after waking). */
    fun bedtimeAfter(wakeAt: Long, bedtimeMinute: Int, zone: ZoneId): Long {
        val wake = Instant.ofEpochMilli(wakeAt).atZone(zone)
        var bed = wake.toLocalDate().atStartOfDay(zone).plusMinutes(bedtimeMinute.toLong())
        if (!bed.isAfter(wake.plusHours(4))) bed = bed.plusDays(1)
        return bed.toInstant().toEpochMilli()
    }
}
