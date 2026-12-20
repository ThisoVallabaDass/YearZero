package com.yearzero.app.feature.hydration

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.hydrationDataStore: DataStore<Preferences> by preferencesDataStore(name = "hydration")

data class HydrationConfig(
    val goalMl: Int = 2000,
    val intervalMinutes: Int = 45,
    val takeoverEnabled: Boolean = true,
    /** Reminders posted since the last log or snooze. */
    val ignoredCount: Int = 0,
    val snoozeUntil: Long = 0,
    val nextAlarmAt: Long = 0
)

class HydrationSettings(context: Context) {
    private val store = context.applicationContext.hydrationDataStore

    val config: Flow<HydrationConfig> = store.data.map { p ->
        HydrationConfig(
            goalMl = p[GOAL] ?: 2000,
            intervalMinutes = p[INTERVAL] ?: 45,
            takeoverEnabled = p[TAKEOVER] ?: true,
            ignoredCount = p[IGNORED] ?: 0,
            snoozeUntil = p[SNOOZE] ?: 0L,
            nextAlarmAt = p[NEXT_ALARM] ?: 0L
        )
    }

    suspend fun current(): HydrationConfig = config.first()

    suspend fun setGoal(ml: Int) {
        store.edit { it[GOAL] = ml.coerceIn(500, 6000) }
    }

    suspend fun setInterval(minutes: Int) {
        store.edit { it[INTERVAL] = minutes.coerceIn(15, 180) }
    }

    suspend fun setTakeoverEnabled(enabled: Boolean) {
        store.edit { it[TAKEOVER] = enabled }
    }

    suspend fun setIgnoredCount(count: Int) {
        store.edit { it[IGNORED] = count }
    }

    suspend fun snooze(untilMillis: Long) {
        store.edit {
            it[SNOOZE] = untilMillis
            it[IGNORED] = 0
        }
    }

    suspend fun onLogged() {
        store.edit {
            it[IGNORED] = 0
            it[SNOOZE] = 0L
        }
    }

    suspend fun setNextAlarmAt(millis: Long) {
        store.edit { it[NEXT_ALARM] = millis }
    }

    private companion object {
        val GOAL = intPreferencesKey("goal_ml")
        val INTERVAL = intPreferencesKey("interval_minutes")
        val TAKEOVER = booleanPreferencesKey("takeover_enabled")
        val IGNORED = intPreferencesKey("ignored_count")
        val SNOOZE = longPreferencesKey("snooze_until")
        val NEXT_ALARM = longPreferencesKey("next_alarm_at")
    }
}
