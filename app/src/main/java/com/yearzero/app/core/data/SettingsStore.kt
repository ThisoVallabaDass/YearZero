package com.yearzero.app.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.yearzero.app.core.ui.scene.SceneSettings
import com.yearzero.app.core.ui.scene.SceneStyle
import com.yearzero.app.core.ui.scene.SkyMode
import com.yearzero.app.core.ui.theme.ThemeMode
import com.yearzero.app.core.ui.motion.VoyageEffects
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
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
        VoyageEffects(motion = prefs[MOTION] ?: true, sound = prefs[SOUND] ?: false)
    }

    suspend fun setVoyageMotion(enabled: Boolean) {
        store.edit { it[MOTION] = enabled }
    }

    suspend fun setVoyageSound(enabled: Boolean) {
        store.edit { it[SOUND] = enabled }
    }

    /** The 3D deck: how it is shown, its light, the volume of the sea and the name tags. */
    private fun readScene(prefs: Preferences): SceneSettings {
        val plain = SceneSettings()
        return SceneSettings(
            style = prefs[SCENE_STYLE]?.let { runCatching { SceneStyle.valueOf(it) }.getOrNull() } ?: plain.style,
            sky = prefs[SCENE_SKY]?.let { runCatching { SkyMode.valueOf(it) }.getOrNull() } ?: plain.sky,
            volume = (prefs[SCENE_VOLUME] ?: plain.volume).coerceIn(0f, 1f),
            names = prefs[SCENE_NAMES] ?: plain.names
        )
    }

    val scene: Flow<SceneSettings> = store.data.map(::readScene).distinctUntilChanged()

    suspend fun setScene(change: (SceneSettings) -> SceneSettings) {
        store.edit {
            val next = change(readScene(it))
            it[SCENE_STYLE] = next.style.name
            it[SCENE_SKY] = next.sky.name
            it[SCENE_VOLUME] = next.volume
            it[SCENE_NAMES] = next.names
        }
    }

    private companion object {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val MOTION = booleanPreferencesKey("voyage_motion")
        val SOUND = booleanPreferencesKey("voyage_sound")
        val SCENE_STYLE = stringPreferencesKey("scene_style")
        val SCENE_SKY = stringPreferencesKey("scene_sky")
        val SCENE_VOLUME = floatPreferencesKey("scene_volume")
        val SCENE_NAMES = booleanPreferencesKey("scene_names")
    }
}
