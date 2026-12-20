package com.yearzero.app.feature.impulse

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.impulseDataStore: DataStore<Preferences> by preferencesDataStore(name = "impulse")

data class ImpulseConfig(
    val enabled: Boolean = true,
    /** A YouTube link (video or playlist) or plain search words. */
    val youtubeTarget: String = DEFAULT_TARGET
) {
    companion object {
        const val DEFAULT_TARGET = "discipline motivation speech"
    }
}

class ImpulseSettings(context: Context) {
    private val store = context.applicationContext.impulseDataStore

    val config: Flow<ImpulseConfig> = store.data.map { p ->
        ImpulseConfig(
            enabled = p[ENABLED] ?: true,
            youtubeTarget = p[TARGET]?.takeIf { it.isNotBlank() } ?: ImpulseConfig.DEFAULT_TARGET
        )
    }

    suspend fun current(): ImpulseConfig = config.first()

    suspend fun setEnabled(enabled: Boolean) {
        store.edit { it[ENABLED] = enabled }
    }

    suspend fun setYoutubeTarget(target: String) {
        store.edit { it[TARGET] = target.trim() }
    }

    private companion object {
        val ENABLED = booleanPreferencesKey("enabled")
        val TARGET = stringPreferencesKey("youtube_target")
    }
}
