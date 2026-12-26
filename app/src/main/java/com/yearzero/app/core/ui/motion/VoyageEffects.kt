package com.yearzero.app.core.ui.motion

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yearzero.app.R
import com.yearzero.app.core.ui.scene.SceneSettings
import com.yearzero.app.core.data.SettingsStore

data class VoyageEffects(val motion: Boolean = true, val sound: Boolean = false)
enum class VoyageCue(val resource: Int) {
    TAP(R.raw.harbor_tap), BELL(R.raw.harbor_bell), WATER(R.raw.harbor_water), DEPARTURE(R.raw.harbor_departure)
}

val LocalSceneSettings = staticCompositionLocalOf { SceneSettings() }
val LocalVoyageEffects = staticCompositionLocalOf { VoyageEffects(sound = false) }
val LocalVoyageCue = staticCompositionLocalOf<(VoyageCue) -> Unit> { {} }

/** Short, original and entirely local audio. No background music or automatic alert audio. */
private class HarborAudio(context: Context) {
    private val manager = context.getSystemService(AudioManager::class.java)
    private val pool = SoundPool.Builder().setMaxStreams(2).setAudioAttributes(
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build()
    private val ready = mutableSetOf<Int>()
    private val sounds: Map<VoyageCue, Int>

    init {
        pool.setOnLoadCompleteListener { _, id, status -> if (status == 0) ready.add(id) }
        sounds = VoyageCue.entries.associateWith { pool.load(context, it.resource, 1) }
    }

    fun play(cue: VoyageCue, volume: Float) {
        val id = sounds[cue] ?: return
        // Never change volume or override silent/vibrate mode.
        if (manager?.ringerMode != AudioManager.RINGER_MODE_NORMAL || id !in ready) return
        val gain = volume * .7f
        pool.play(id, gain, gain, 1, 0, 1f)
    }

    fun release() = pool.release()
}

@Composable
fun VoyageEffectsHost(settings: SettingsStore, content: @Composable () -> Unit) {
    val scene by settings.scene.collectAsStateWithLifecycle(initialValue = null)
    val savedEffects by settings.voyageEffects.collectAsStateWithLifecycle(initialValue = null)
    // Read both preferences before creating a GL surface or starting an entrance.
    val options = scene ?: return
    val effects = savedEffects ?: return
    val context = LocalContext.current.applicationContext
    val audio = remember(context, effects.sound) { if (effects.sound) runCatching { HarborAudio(context) }.getOrNull() else null }
    DisposableEffect(audio) { onDispose { audio?.release() } }
    CompositionLocalProvider(
        LocalSceneSettings provides options,
        LocalVoyageEffects provides effects,
        LocalVoyageCue provides { cue -> audio?.play(cue, options.volume) }
    ) { content() }
}
