package com.yearzero.app.feature.deck.captain

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import com.yearzero.app.core.time.Times
import com.yearzero.app.core.ui.cabin.ShipTilt
import com.yearzero.app.core.ui.motion.LocalVoyageEffects
import com.yearzero.app.core.ui.scene.HarborSound
import com.yearzero.app.core.ui.scene.SceneSettings
import com.yearzero.app.core.ui.scene.SceneStyle
import com.yearzero.app.core.ui.scene.SkyMode
import com.yearzero.app.core.ui.scene.hour
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Keeps the ship, and where you stood on it, while the screen turns. */
private class DeckStageHolder(context: Context) : ViewModel() {
    val stage = DeckStage(context)

    companion object {
        val Factory = viewModelFactory { initializer { DeckStageHolder(this[APPLICATION_KEY]!!) } }
    }
}

@Composable
fun rememberDeckStage(): DeckStage = viewModel<DeckStageHolder>(factory = DeckStageHolder.Factory).stage

/** Whether things on the deck may move: the app's own switch, and Android's (battery saver turns that one off too). */
@Composable
fun reducedMotion(): Boolean {
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val system = remember(state) { ValueAnimator.areAnimatorsEnabled() }
    return !LocalVoyageEffects.current.motion || !system
}

/** The hour whose light lies over the ship, looked up again every minute. */
@Composable
internal fun shipHour(sky: SkyMode): Float {
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val awake = state.isAtLeast(Lifecycle.State.STARTED)
    var minute by remember { mutableStateOf(Times.minuteOfDay(System.currentTimeMillis())) }
    LaunchedEffect(sky, awake) { while (awake && sky == SkyMode.CLOCK) { minute = Times.minuteOfDay(System.currentTimeMillis()); delay(60_000 - System.currentTimeMillis() % 60_000 + 50) } }
    return sky.hour(minute)
}

/** The set of painted pictures that fits an hour. */
internal fun pictureLight(hour: Float): String = when {
    hour < 5.4f || hour >= 19.4f -> "night"
    hour < 7f || hour >= 17f -> "dusk"
    else -> "day"
}

/**
 * The ship behind the whole app: the 3D view, or the painted picture where there is none. It lies
 * under every page and shows only on the Deck ([shown]); the pages above it bring what can be touched.
 */
@Composable
fun DeckBackdrop(stage: DeckStage, settings: SceneSettings, shown: Boolean, tilt: ShipTilt, modifier: Modifier = Modifier) {
    val effects = LocalVoyageEffects.current
    val reduced = reducedMotion()
    val hour = shipHour(settings.sky)
    val state by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val inView = shown && state.isAtLeast(Lifecycle.State.RESUMED)
    LaunchedEffect(stage, stage.show, inView) {
        if (inView && stage.show == DeckStage.Show.OPENING) {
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
    // The sea is heard only after the deck has been touched, and only while it is in view.
    LaunchedEffect(effects.sound, settings.volume, inView, stage.touched) { harbor.setVolume(if (effects.sound && inView && stage.touched) settings.volume else 0f) }
    DisposableEffect(harbor) { onDispose { harbor.setVolume(0f); stage.onSound = {} } }

    Box(modifier.background(DeepSea).onSizeChanged { stage.resize(it.width.toFloat(), it.height.toFloat()) }) {
        if (stage.show == DeckStage.Show.OPENING || stage.show == DeckStage.Show.LIVE)
            AndroidView(factory = { stage.surface(it) }, modifier = Modifier.fillMaxSize(), onRelease = { stage.surfaceGone() })

        // Until the ship has been drawn, a picture of the same view stands in for it.
        val painted = stage.show == DeckStage.Show.PICTURE
        val cover = !stage.fresh || painted
        val veil by animateFloatAsState(if (cover) 1f else 0f, if (cover || reduced) snap() else tween(520), label = "veil")
        if (veil > 0f && stage.show != DeckStage.Show.CLOSED) Box(Modifier.fillMaxSize().alpha(veil)) {
            Box(Modifier.fillMaxSize().background(DeepSea))
            val kind = when { painted -> "helm"; stage.arriving -> "arrival"; stage.focus == null && !stage.settings -> "helm"; else -> null }
            // Which picture it is stays as it was when the veil went up, or it would change under our eyes.
            val held = remember { arrayOfNulls<String>(1) }
            if (cover) held[0] = kind
            held[0]?.let { Still("${it}_${pictureLight(hour)}", if (reduced) 0 else 700) }
        }
    }
}

internal val DeepSea = Brush.verticalGradient(listOf(Color(0xFF174B70), Color(0xFF0D2F49), Color(0xFF071B2C)))

/** A square picture of the ship, cut to the screen the way the live view is. */
@Composable
internal fun Still(name: String, fadeMillis: Int, folder: String = CaptainsDeckRenderer.FOLDER) {
    val assets = LocalContext.current.applicationContext.assets
    val picture by produceState<ImageBitmap?>(null, name) {
        value = withContext(Dispatchers.IO) { runCatching { assets.open("$folder/stills/$name.webp").use { BitmapFactory.decodeStream(it)?.asImageBitmap() } }.getOrNull() } ?: value
    }
    Crossfade(picture, animationSpec = tween(if (picture == null) 0 else fadeMillis / 3), label = "still") { p ->
        if (p != null) Image(p, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
            alignment = BiasAlignment(0f, PictureStand.VERTICAL_BIAS))
    }
}
