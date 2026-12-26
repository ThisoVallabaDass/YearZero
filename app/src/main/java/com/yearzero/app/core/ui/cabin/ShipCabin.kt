package com.yearzero.app.core.ui.cabin

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yearzero.app.core.ui.components.HarborScene
import com.yearzero.app.core.ui.motion.LocalVoyageEffects
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** True inside the main app, where the cabin's stern windows sit behind each tab's header. */
val LocalCabinHeader = staticCompositionLocalOf { false }

/** The part of the screen the pages scroll in, in root px; panels tip back as they leave it. */
@Stable
class CabinViewport {
    var top by mutableFloatStateOf(0f)
    var bottom by mutableFloatStateOf(Float.MAX_VALUE)
}

val LocalCabinViewport = staticCompositionLocalOf<CabinViewport?> { null }

private val Ivory = Color(0xFFFFF1CD)
private val PlaqueTop = Color(0xFF55331F)
private val PlaqueBottom = Color(0xFF2A170C)

// ---------------------------------------------------------------------------------------------
// Tilt: the phone's gravity sensor moves the viewer's eye a little, so the room shows depth.
// ---------------------------------------------------------------------------------------------

/** How far the phone has tipped from the way it is usually held, each -1..1. Read it in a draw or layer block. */
@Stable
class ShipTilt internal constructor() {
    var x by mutableFloatStateOf(0f)
        private set
    var y by mutableFloatStateOf(0f)
        private set
    private var baseX = Float.NaN
    private var baseY = Float.NaN
    private var smoothX = 0f
    private var smoothY = 0f

    /** The baseline drifts toward however the phone is held, so only movement shows. */
    internal fun feed(gx: Float, gy: Float) {
        if (baseX.isNaN()) { baseX = gx; baseY = gy }
        baseX += (gx - baseX) * .01f
        baseY += (gy - baseY) * .01f
        smoothX += (((gx - baseX) / 2.5f).coerceIn(-1f, 1f) - smoothX) * .18f
        smoothY += (((gy - baseY) / 2.5f).coerceIn(-1f, 1f) - smoothY) * .18f
        // Ignore tiny changes so a phone lying still does not keep redrawing.
        if (abs(smoothX - x) > .004f) x = smoothX
        if (abs(smoothY - y) > .004f) y = smoothY
    }

    internal fun reset() {
        x = 0f; y = 0f; smoothX = 0f; smoothY = 0f
        baseX = Float.NaN; baseY = Float.NaN
    }
}

/** The tilt the main app's cabin follows, so things on a page can lean with it; null outside the app. */
val LocalShipTilt = staticCompositionLocalOf<ShipTilt?> { null }

/** Listens only while the screen is resumed and animations are on. */
@Composable
fun rememberShipTilt(enabled: Boolean): ShipTilt {
    val tilt = remember { ShipTilt() }
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(enabled, lifecycle) {
        val manager = context.getSystemService(SensorManager::class.java)
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_GRAVITY) ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (!enabled || manager == null || sensor == null) {
            tilt.reset()
            return@DisposableEffect onDispose { }
        }
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) = tilt.feed(event.values[0], event.values[1])
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        var listening = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && !listening) {
                listening = manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
            } else if (event == Lifecycle.Event.ON_PAUSE && listening) {
                manager.unregisterListener(listener)
                listening = false
                tilt.reset()
            }
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            manager.unregisterListener(listener)
        }
    }
    return tilt
}

/** Seconds into the loop, stepped to 1/30 s: ambient motion needs no more, and it halves redraws. */
@Composable
private fun rememberCabinClock(motion: Boolean): State<Float> {
    if (!motion) return remember { mutableFloatStateOf(0f) }
    val raw = rememberInfiniteTransition(label = "cabin").animateFloat(
        0f, LOOP, infiniteRepeatable(tween((LOOP * 1000).toInt(), easing = LinearEasing)), label = "sea")
    return remember(raw) { derivedStateOf { (raw.value * 30f).toInt() / 30f } }
}

@Composable
private fun cabinWood(): CabinWood = if (MaterialTheme.colorScheme.background.luminance() < .5f) NightWood else DayWood

// ---------------------------------------------------------------------------------------------
// The backdrop behind every page
// ---------------------------------------------------------------------------------------------

/**
 * The cabin seen from inside: walls, ribs, floor, the stern windows with [scene] outside, bunting,
 * and a swinging lantern. [look] (-1..1) turns the view toward a tab; [focus] (0..1) steps toward
 * the windows and dims the room, for pages opened from a tab; [lantern] (0..1) fades the lantern,
 * for the page where Nila, a lantern herself, is standing in the room.
 */
@Composable
fun CabinBackdrop(
    scene: HarborScene,
    modifier: Modifier = Modifier,
    windows: Boolean = true,
    look: () -> Float = { 0f },
    focus: () -> Float = { 0f },
    lantern: () -> Float = { 1f },
    tilt: ShipTilt = rememberShipTilt(LocalVoyageEffects.current.motion)
) {
    val motion = LocalVoyageEffects.current.motion
    val wood = cabinWood()
    val sky = SunnySky
    val clock = rememberCabinClock(motion)
    val top = WindowInsets.statusBars.getTop(LocalDensity.current).toFloat()

    var shown by remember { mutableStateOf(scene) }
    var previous by remember { mutableStateOf<HarborScene?>(null) }
    val fade = remember { Animatable(1f) }
    LaunchedEffect(scene) {
        if (scene == shown) return@LaunchedEffect
        previous = shown
        shown = scene
        fade.snapTo(0f)
        fade.animateTo(1f, tween(if (motion) 650 else 0))
        previous = null
    }

    // Separate layers, each with its own render node, so the moving sea and lantern do not make the
    // room, the window frame or the pages above redraw: those change only when the view moves.
    fun head(u: Float) = Offset(look() * 26f * u + tilt.x * 20f * u, -tilt.y * 16f * u)
    Box(modifier) {
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val u = density
            val room = roomGeometry(size, top, u, head(u))
            scale(1f + .1f * focus(), pivot = room.vp) {
                drawCabinRoom(room, wood, sky, u, windows)
                // Soften the floor behind the pages so text stays easy to read.
                val start = room.back.bottom
                drawRect(
                    Brush.verticalGradient(
                        0f to wood.scrim.copy(alpha = 0f),
                        .12f to wood.scrim.copy(alpha = wood.scrimAlpha),
                        1f to wood.scrim.copy(alpha = (wood.scrimAlpha + .1f).coerceAtMost(1f)),
                        startY = start, endY = size.height
                    ),
                    Offset(0f, start), Size(size.width, size.height - start)
                )
            }
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val u = density
            val t = clock.value
            val h = head(u)
            val room = roomGeometry(size, top, u, h)
            scale(1f + .1f * focus(), pivot = room.vp) {
                if (windows) {
                    drawSeaView(room, shown, sky, t, u, fade.value, previous)
                    drawBunting(room, t, u)
                }
                val swing = 5f * sin((2 * PI).toFloat() * (t / 7f) - .6f)
                val flicker = .92f + .08f * sin((2 * PI).toFloat() * t / 1.75f) * sin((2 * PI).toFloat() * t / .7f)
                withAlpha(lantern()) {
                    drawLantern(Offset(size.width * .9f + h.x * .15f, top - 4f * u), swing, flicker, wood.glow, u)
                }
            }
        }
        if (windows) Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val u = density
            val room = roomGeometry(size, top, u, head(u))
            scale(1f + .1f * focus(), pivot = room.vp) { drawWindowFrame(room, sky, wood, u) }
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            val f = focus()
            // Pages opened from a tab are mostly forms and lists: keep the room as a faint hint.
            if (f > 0f) drawRect(wood.scrim.copy(alpha = .82f * f))
        }
    }
}

/** Full-screen cabin for screens shown outside the main app; their HarborBanner brings the window. */
@Composable
fun CabinScreen(scene: HarborScene, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        CabinBackdrop(scene, Modifier.fillMaxSize(), windows = false, focus = { .3f })
        Surface(color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground, modifier = Modifier.fillMaxSize()) {
            content()
        }
    }
}

/** A stand-alone stern window set in a wooden panel, for screens shown outside the main app. */
@Composable
fun CabinWindowPanel(scene: HarborScene, modifier: Modifier = Modifier) {
    val motion = LocalVoyageEffects.current.motion
    val wood = cabinWood()
    val sky = SunnySky
    val clock = rememberCabinClock(motion)
    val tilt = rememberShipTilt(motion)
    Canvas(modifier.shadow(12.dp, RoundedCornerShape(20.dp)).clip(RoundedCornerShape(20.dp))) {
        val u = density
        drawRect(Brush.verticalGradient(listOf(wood.wall, wood.wallDark)))
        for (j in 1..7) {
            val y = size.height * j / 8f
            drawLine(wood.seam.copy(alpha = .5f), Offset(0f, y), Offset(size.width, y), 1.2f * u)
        }
        val head = Offset(tilt.x * 12f * u, -tilt.y * 9f * u)
        val wall = head * .45f
        val window = Rect(size.width * .07f + wall.x, 14f * u + wall.y, size.width * .93f + wall.x, size.height - 16f * u + wall.y)
        val vp = Offset(size.width / 2f + head.x, window.center.y + 6f * u + head.y)
        val glass = Rect(vp + (window.topLeft - vp) * .9f, vp + (window.bottomRight - vp) * .9f)
        drawSternWindow(Room(vp, Rect(Offset.Zero, size), window, glass), scene, sky, wood, clock.value, u)
        drawRoundRect(BrassDark, cornerRadius = CornerRadius(20f * u), style = androidx.compose.ui.graphics.drawscope.Stroke(2f * u))
    }
}

// ---------------------------------------------------------------------------------------------
// Panels: brass nameplate, and the tip-back as a panel scrolls away
// ---------------------------------------------------------------------------------------------

private class PanelPosition {
    var top by mutableFloatStateOf(0f)
    var height by mutableFloatStateOf(0f)
}

/**
 * A panel leaving the top of the page tips back on its bottom edge and fades, as if sliding off
 * toward the stern windows; one coming up from below rises slightly. Off when animations are off.
 */
fun Modifier.cabinDepth(): Modifier = composed {
    val viewport = LocalCabinViewport.current
    val motion = LocalVoyageEffects.current.motion
    if (viewport == null || !motion) return@composed this
    val pos = remember { PanelPosition() }
    this
        .onGloballyPositioned { pos.top = it.positionInRoot().y; pos.height = it.size.height.toFloat() }
        .graphicsLayer {
            val height = pos.height
            cameraDistance = 14f * density
            val zone = 120.dp.toPx()
            val leave = if (height > 0f) ((viewport.top + zone - (pos.top + height)) / zone).coerceIn(0f, 1f) else 0f
            val rise = zone * .7f
            val arrive = if (height > 0f) ((pos.top - (viewport.bottom - rise)) / rise).coerceIn(0f, 1f) else 0f
            when {
                leave > 0f -> {
                    transformOrigin = TransformOrigin(.5f, 1f)
                    rotationX = 62f * leave * leave
                    val s = 1f - .06f * leave
                    scaleX = s; scaleY = s
                    alpha = 1f - .8f * leave
                }
                arrive > 0f -> {
                    transformOrigin = TransformOrigin(.5f, 0f)
                    rotationX = -14f * arrive
                    val s = 1f - .04f * arrive
                    scaleX = s; scaleY = s
                    alpha = 1f - .2f * arrive
                }
                else -> {
                    rotationX = 0f; scaleX = 1f; scaleY = 1f; alpha = 1f
                }
            }
        }
}

/** Brass-edged nameboard with the page title, engraved in gold. */
@Composable
fun CabinPlaque(title: String, subtitle: String, detail: String?, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.fillMaxWidth()
            .shadow(14.dp, shape, ambientColor = Color.Black, spotColor = Color.Black)
            .clip(shape)
            .background(Brush.verticalGradient(listOf(PlaqueTop, PlaqueBottom)))
            .border(2.dp, Brush.verticalGradient(listOf(BrassLight, Brass, BrassDark)), shape)
            .drawWithContent {
                drawContent()
                val r = 2.6.dp.toPx()
                val inset = 8.dp.toPx()
                listOf(Offset(inset, inset), Offset(size.width - inset, inset), Offset(inset, size.height - inset), Offset(size.width - inset, size.height - inset))
                    .forEach { c ->
                        drawCircle(Brush.radialGradient(listOf(BrassLight, BrassDark), c - Offset(r / 2f, r / 2f), r * 1.6f), r, c)
                    }
            }
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.headlineLarge.copy(shadow = Shadow(Color.Black.copy(alpha = .7f), Offset(0f, 3f), 6f)),
                color = Color(0xFFF7DFA4)
            )
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = Ivory.copy(alpha = .82f))
        }
        if (detail != null) {
            Text(
                detail,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = BrassLight,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(start = 10.dp)
            )
        }
    }
}
