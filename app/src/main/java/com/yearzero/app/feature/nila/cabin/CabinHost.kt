package com.yearzero.app.feature.nila.cabin

import androidx.compose.runtime.getValue
import android.content.Context
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yearzero.app.core.ui.cabin.ShipTilt
import com.yearzero.app.core.ui.motion.LocalVoyageEffects
import com.yearzero.app.core.ui.scene.HarborSound
import com.yearzero.app.core.ui.scene.SceneSettings
import com.yearzero.app.core.ui.scene.SceneStyle
import com.yearzero.app.feature.deck.captain.Still
import com.yearzero.app.feature.deck.captain.pictureLight
import com.yearzero.app.feature.deck.captain.reducedMotion
import com.yearzero.app.feature.deck.captain.shipHour
import kotlinx.coroutines.delay

/** Remembers where you stood in the cabin while the screen turns. */
private class CabinStageHolder(context: Context) : ViewModel() {
    val stage = CabinStage(context)

    companion object {
        val Factory = viewModelFactory { initializer { CabinStageHolder(this[APPLICATION_KEY]!!) } }
    }
}

@Composable
fun rememberCabinStage(): CabinStage = viewModel<CabinStageHolder>(factory = CabinStageHolder.Factory).stage

/**
 * The cabin behind Nila's page: the 3D room, or its painted picture where there is none. It is part of
 * the app only while Nila's tab is; taking it out of the composition frees the graphics memory.
 */
@Composable
fun CaptainsCabinBackdrop(stage: CabinStage, settings: SceneSettings, shown: Boolean, tilt: ShipTilt, modifier: Modifier = Modifier) {
    val effects = LocalVoyageEffects.current
    val reduced = reducedMotion()
    val hour = shipHour(settings.sky)
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val inView = shown && state.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(stage, stage.show, inView) {
        if (inView && stage.show == CabinStage.Show.OPENING) {
            delay(10_000)
            stage.loadTimeout()
        }
    }
    LaunchedEffect(stage, settings.style, reduced, hour) { stage.configure(settings.style == SceneStyle.SCENE, reduced, hour) }
    LaunchedEffect(inView) { stage.visible(inView) }
    DisposableEffect(stage) { onDispose { stage.visible(false) } }
    LaunchedEffect(stage, tilt) { stage.run(tilt) }

    val context = LocalContext.current
    val harbor = remember { HarborSound(context) }
    val loud by rememberUpdatedState(effects.sound)
    SideEffect { stage.onSound = { if (loud) harbor.play(it) } }
    // Behind glass and planks the sea is quieter than on deck. As there, nothing sounds before the first touch.
    LaunchedEffect(effects.sound, settings.volume, inView, stage.touched) { harbor.setVolume(if (effects.sound && inView && stage.touched) settings.volume * INDOORS else 0f) }
    DisposableEffect(harbor) { onDispose { harbor.setVolume(0f); stage.onSound = {} } }

    Box(modifier.background(Dark).onSizeChanged { stage.resize(it.width.toFloat(), it.height.toFloat()) }) {
        if (stage.show == CabinStage.Show.OPENING || stage.show == CabinStage.Show.LIVE)
            AndroidView(factory = { stage.surface(it) }, modifier = Modifier.fillMaxSize(), onRelease = { stage.surfaceGone() })

        // Until the room has been drawn, a picture of what will be seen first stands in for it.
        val painted = stage.show == CabinStage.Show.PICTURE
        val cover = !stage.fresh || painted
        val veil by animateFloatAsState(if (cover) 1f else 0f, if (cover || reduced) snap() else tween(480), label = "cabinVeil")
        if (veil > 0f && stage.show != CabinStage.Show.CLOSED) Box(Modifier.fillMaxSize().alpha(veil)) {
            Box(Modifier.fillMaxSize().background(Dark))
            val kind = when {
                painted -> "home"
                stage.arriving && stage.way == CabinStage.Way.OUTSIDE -> "outside"
                stage.arriving || stage.focus != null -> null       // the dark doorway, or a close-up without a picture of its own
                else -> "home"
            }
            val held = remember { arrayOfNulls<String>(1) }
            if (cover) held[0] = kind
            held[0]?.let { Still("${it}_${pictureLight(hour)}", if (reduced) 0 else 700, CabinRenderer.FOLDER) }
        }
    }
}

private const val INDOORS = .62f
private val Dark = Brush.verticalGradient(listOf(Color(0xFF1B100A), Color(0xFF241409), Color(0xFF120A06)))
