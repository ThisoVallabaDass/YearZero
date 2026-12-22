package com.yearzero.app.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.yearzero.app.core.ui.theme.ThemeMode
import com.yearzero.app.core.ui.motion.VoyageEffects
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

/**
 * App-wide, non-secret settings. Feature modules add their own typed stores the same way
 * instead of scattering SharedPreferences files (Architecture.md principle 2).
 */
class SettingsStore(context: Context) {
    private val store = context.applicationContext.settingsDataStore

    val themeMode: Flow<ThemeMode> = store.data.map { prefs ->
        prefs[THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        store.edit { it[THEME_MODE] = mode.name }
    }

    val voyageEffects: Flow<VoyageEffects> = store.data.map { prefs ->
        VoyageEffects(motion = prefs[MOTION] ?: true, sound = prefs[SOUND] ?: true)
    }

    suspend fun setVoyageMotion(enabled: Boolean) {
        store.edit { it[MOTION] = enabled }
    }

    suspend fun setVoyageSound(enabled: Boolean) {
        store.edit { it[SOUND] = enabled }
    }

    private companion object {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val MOTION = booleanPreferencesKey("voyage_motion")
        val SOUND = booleanPreferencesKey("voyage_sound")
    }
}
