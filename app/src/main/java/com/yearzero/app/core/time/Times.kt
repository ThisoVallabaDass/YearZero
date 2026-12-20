package com.yearzero.app.core.time

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

object Times {
    const val MINUTE = 60_000L
    const val HOUR = 60 * MINUTE

    fun zone(): ZoneId = ZoneId.systemDefault()

    fun at(millis: Long, zone: ZoneId = zone()): ZonedDateTime = Instant.ofEpochMilli(millis).atZone(zone)

    fun minuteOfDay(millis: Long, zone: ZoneId = zone()): Int = at(millis, zone).let { it.hour * 60 + it.minute }

    fun startOfDay(millis: Long, zone: ZoneId = zone()): Long =
        at(millis, zone).toLocalDate().atStartOfDay(zone).toInstant().toEpochMilli()

    /** The next moment (strictly after [now]) whose local time is [minuteOfDay]. */
    fun nextOccurrence(minuteOfDay: Int, now: Long, zone: ZoneId = zone()): Long {
        val here = at(now, zone)
        var candidate = here.toLocalDate().atStartOfDay(zone).plusMinutes(minuteOfDay.toLong())
        if (!candidate.isAfter(here)) candidate = candidate.plusDays(1)
        return candidate.toInstant().toEpochMilli()
    }

    fun formatTime(millis: Long): String =
        at(millis).toLocalTime().format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

    fun formatMinuteOfDay(minuteOfDay: Int): String =
        LocalTime.of(minuteOfDay / 60, minuteOfDay % 60).format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

    fun formatDuration(millis: Long): String {
        val totalMinutes = (millis / MINUTE).coerceAtLeast(0)
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return when {
            h == 0L -> "${m}m"
            m == 0L -> "${h}h"
            else -> "${h}h ${m}m"
        }
    }

    /** Emits immediately, then every [periodMillis]; used to keep pace-based UI fresh. */
    fun ticker(periodMillis: Long): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(periodMillis)
        }
    }
}
