package com.yearzero.app.feature.impulse

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.impulseDataStore: DataStore<Preferences> by preferencesDataStore(name = "impulse")

class ImpulseSettings(context: Context) {
    private val store = context.applicationContext.impulseDataStore

    /** A YouTube link (video or playlist) or plain search words. */
    val youtubeTarget: Flow<String> = store.data.map { p -> p[TARGET]?.takeIf { it.isNotBlank() } ?: DEFAULT_TARGET }

    suspend fun currentTarget(): String = youtubeTarget.first()

    suspend fun setYoutubeTarget(target: String) {
        store.edit { it[TARGET] = target.trim() }
    }

    companion object {
        const val DEFAULT_TARGET = "discipline motivation speech"
        private val TARGET = stringPreferencesKey("youtube_target")
    }
}
