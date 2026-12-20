package com.yearzero.app.feature.daycycle

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.routineDataStore: DataStore<Preferences> by preferencesDataStore(name = "routine")

/** Minutes after local midnight. The window may wrap past midnight (23:00 → 06:00). */
data class BedtimeWindow(val startMinute: Int, val endMinute: Int) {
    fun contains(minuteOfDay: Int): Boolean =
        if (startMinute <= endMinute) minuteOfDay in startMinute until endMinute
        else minuteOfDay >= startMinute || minuteOfDay < endMinute

    /** Minutes from [minuteOfDay] until the window next opens (0 when already inside). */
    fun minutesUntilStart(minuteOfDay: Int): Int =
        if (contains(minuteOfDay)) 0 else ((startMinute - minuteOfDay) + MINUTES_PER_DAY) % MINUTES_PER_DAY

    private companion object {
        const val MINUTES_PER_DAY = 24 * 60
    }
}

data class Routine(
    /** When you aim to be asleep; starts the bedtime lock and ends the water day. */
    val bedtimeMinute: Int = 23 * 60,
    /** When the bedtime lock ends in the morning. */
    val wakeMinute: Int = 6 * 60,
    /** Set by "Going to sleep"; used as the sleep start of the next wake-up. */
    val pendingSleepStart: Long? = null,
    val lastSleepCheckDate: String? = null
) {
    val bedtime: BedtimeWindow get() = BedtimeWindow(bedtimeMinute, wakeMinute)
}

class RoutineSettings(context: Context) {
    private val store = context.applicationContext.routineDataStore

    val routine: Flow<Routine> = store.data.map { p ->
        Routine(
            bedtimeMinute = p[BEDTIME] ?: 23 * 60,
            wakeMinute = p[WAKE] ?: 6 * 60,
            pendingSleepStart = p[PENDING_SLEEP],
            lastSleepCheckDate = p[LAST_CHECK]
        )
    }

    suspend fun current(): Routine = routine.first()

    suspend fun setBedtime(minuteOfDay: Int) {
        store.edit { it[BEDTIME] = minuteOfDay }
    }

    suspend fun setWake(minuteOfDay: Int) {
        store.edit { it[WAKE] = minuteOfDay }
    }

    suspend fun setPendingSleepStart(millis: Long?) {
        store.edit { if (millis == null) it.remove(PENDING_SLEEP) else it[PENDING_SLEEP] = millis }
    }

    suspend fun setLastSleepCheckDate(isoDate: String) {
        store.edit { it[LAST_CHECK] = isoDate }
    }

    private companion object {
        val BEDTIME = intPreferencesKey("bedtime_minute")
        val WAKE = intPreferencesKey("wake_minute")
        val PENDING_SLEEP = longPreferencesKey("pending_sleep_start")
        val LAST_CHECK = stringPreferencesKey("last_sleep_check_date")
    }
}
