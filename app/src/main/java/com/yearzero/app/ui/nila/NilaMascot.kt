package com.yearzero.app.ui.nila

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.yearzero.app.core.ui.cabin.LocalShipTilt
import com.yearzero.app.core.ui.motion.LocalVoyageEffects
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// Nila floats with the tide. One clock drives the face, glints and breathing halo.
private const val TAU = (2 * PI).toFloat()
private const val CLOCK = 12f

private val Ink = Color(0xFF2C2342)
private val Cheek = Color(0xFFFF7E6B)
private val MouthDark = Color(0xFF6E2816)
private val Tongue = Color(0xFFFF6F61)
private val Snooze = Color(0xFFFFF4D6)

/** Width to height of the full-size Nila; give her a size in this ratio, such as 84 x 84 dp. */
const val NilaAspect = 1f

@Composable
private fun rememberNilaClock(motion: Boolean): State<Float> {
    if (!motion) return remember { mutableFloatStateOf(0f) }
    return rememberInfiniteTransition(label = "nila").animateFloat(
        0f, CLOCK, infiniteRepeatable(tween((CLOCK * 1000).toInt(), easing = LinearEasing)), label = "nilaClock"
    )
}

/** Eyes open 1, shut 0: a quick blink every four seconds, a double one every twelve. */
private fun openness(t: Float): Float {
    fun blinkAt(start: Float): Float {
        val d = t - start
        return if (d in 0f..0.16f) abs(d - .08f) / .08f else 1f
    }
    return minOf(blinkAt(3.7f), blinkAt(7.7f), blinkAt(11.5f), blinkAt(11.76f))
}

/**
 * Nila at full size. [look] (-1..1 each way) is where her eyes turn; [onTap] runs when she is
 * tapped, after which she hops in a burst of sparkles.
 */
@Composable
fun NilaMoon(mood: NilaMood, modifier: Modifier = Modifier, look: Offset = Offset.Zero, onTap: (() -> Unit)? = null) {
    val motion = LocalVoyageEffects.current.motion
    val tilt = LocalShipTilt.current
    val clock = rememberNilaClock(motion)
    val jump = remember { Animatable(0f) }
    val squash = remember { Animatable(0f) }
    val burst = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()

    val tap = if (onTap == null) Modifier else Modifier.clickable(
        interactionSource = remember { MutableInteractionSource() }, indication = null,
        onClickLabel = "Cheer", role = Role.Button
    ) {
        onTap()
        if (motion) {
            scope.launch {
                burst.snapTo(0f)
                burst.animateTo(1f, tween(800, easing = LinearOutSlowInEasing))
            }
            scope.launch {
                squash.animateTo(.14f, tween(90))
                squash.animateTo(-.1f, tween(130))
                squash.animateTo(0f, spring(dampingRatio = .35f, stiffness = 500f))
            }
            scope.launch {
                delay(90)
                jump.animateTo(1f, tween(230, easing = FastOutSlowInEasing))
                jump.animateTo(0f, spring(dampingRatio = .42f, stiffness = 260f))
            }
        }
    }

    Box(modifier.then(tap).semantics { contentDescription = "Nila, your first mate" }) {
        Canvas(
            Modifier.fillMaxSize().graphicsLayer {
                val t = clock.value
                val bob = sin(TAU * t / 3f)
                translationY = (-3.5f * bob - 18f * jump.value) * density
                rotationZ = 3.5f * sin(TAU * t / 4f)
                // She turns a little as she floats, and leans with the phone.
                rotationY = 10f * sin(TAU * t / 6f) + (tilt?.x ?: 0f) * 18f
                rotationX = -(tilt?.y ?: 0f) * 8f
                cameraDistance = 9f * density
                val sq = squash.value
                scaleX = 1f + sq * .7f
                scaleY = 1f - sq
                transformOrigin = TransformOrigin(.5f, .85f)
            }
        ) { drawNila(mood, clock.value, look, motion) }
        Canvas(Modifier.fillMaxSize()) { if (burst.value < 1f) drawBurst(burst.value) }
    }
}

/** Nila's face in a small round porthole, for chat messages and lists. [animated] lets her blink. */
@Composable
fun NilaAvatar(mood: NilaMood, modifier: Modifier = Modifier, look: Offset = Offset.Zero, animated: Boolean = false) {
    val motion = LocalVoyageEffects.current.motion && animated
    val clock = rememberNilaClock(motion)
    Canvas(modifier) { drawNila(mood, clock.value, look, motion, portrait = true) }
}

private fun Path.moveTo(o: Offset) = moveTo(o.x, o.y)
private fun Path.quadTo(c: Offset, e: Offset) = quadraticTo(c.x, c.y, e.x, e.y)

private fun DrawScope.drawNila(mood: NilaMood, t: Float, look: Offset, motion: Boolean, portrait: Boolean = false) {
    val r = size.minDimension * if (portrait) .47f else .382f
    val c = center
    val pearl = Color(0xFFFFF7D8)
    val amber = Color(0xFFFFCA68)
    fun p(x: Float, y: Float) = c + Offset(x * r, y * r)
    if (!portrait) {
        val glow = 1.6f + .08f * sin(TAU * t / 3f)
        drawCircle(Brush.radialGradient(listOf(pearl, amber.copy(.5f), Color.Transparent), c, glow * r), glow * r)
    }
    drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFFF5), pearl, Color(0xFFFFD783), Color(0xFFED9570)), p(-.34f,-.36f), r * 1.48f), r)
    drawCircle(pearl, r, style = Stroke(.038f * r))
    fun crater(x: Float, y: Float, scale: Float) {
        drawCircle(Color.White.copy(.57f), scale * r, p(x, y + .032f))
        drawCircle(Color(0xFFDA9562).copy(.45f), scale * r, p(x, y))
    }
    crater(-.53f, -.55f, .136f)
    crater(-.29f, -.73f, .066f)
    crater(.69f, .4f, .093f)
    crater(.5f, .57f, .05f)
    crater(-.4f, .68f, .08f)
    val smile = if (motion && t in 5f..5.9f && mood != NilaMood.SLEEPY) NilaMood.HAPPY else mood
    val glance = if (motion) look + Offset(.56f * sin(TAU * t / 6f), .34f * cos(TAU * t / 4f)) else look
    drawNilaFace(p(0f,.09f), r/24f, smile, if (motion) openness(t) else 1f, glance, t, motion)
    if (!portrait) {
        repeat(4) { i ->
            val a = i * 1.57f - .74f + sin(t * TAU / 6f) * .09f
            val s = (.14f + .05f * sin(t * TAU / 2f + i)) * r
            val pt = p(1.22f * cos(a), 1.22f * sin(a))
            drawPath(Path().apply {
                moveTo(pt.x,pt.y - s * 1.4f)
                quadraticTo(pt.x,pt.y,pt.x+s,pt.y)
                quadraticTo(pt.x,pt.y,pt.x,pt.y+s*1.4f)
                quadraticTo(pt.x,pt.y,pt.x-s,pt.y)
                quadraticTo(pt.x,pt.y,pt.x,pt.y-s*1.4f)
            }, if (i % 2 == 0) pearl else amber)
        }
        if (smile == NilaMood.SLEEPY) drawSnooze(r/38f, t)
    }
}

/** The face, centred on [c]; [k] is the size of one grid unit. */
private fun DrawScope.drawNilaFace(c: Offset, k: Float, mood: NilaMood, open: Float, look: Offset, t: Float, motion: Boolean) {
    fun q(dx: Float, dy: Float) = Offset(c.x + dx * k, c.y + dy * k)
    val lx = look.x * 1.8f
    val ly = look.y * 1.5f
    val eyes = listOf(q(-9.5f + lx, -4f + ly), q(9.5f + lx, -4f + ly))

    val cheek = Cheek.copy(alpha = if (mood == NilaMood.HAPPY) .65f else .45f)
    for (s in floatArrayOf(-1f, 1f)) drawOval(cheek, q(s * 15.5f - 4f, 1.7f), Size(8f * k, 4.6f * k))

    when (mood) {
        NilaMood.SLEEPY -> eyes.forEach { e ->
            drawPath(Path().apply { moveTo(e.x - 4f * k, e.y); quadraticTo(e.x, e.y + 3f * k, e.x + 4f * k, e.y) }, Ink, style = Stroke(2.3f * k, cap = StrokeCap.Round))
        }
        NilaMood.HAPPY -> eyes.forEach { e ->
            drawPath(Path().apply { moveTo(e.x - 4f * k, e.y + 1.5f * k); quadraticTo(e.x, e.y - 5f * k, e.x + 4f * k, e.y + 1.5f * k) }, Ink, style = Stroke(2.6f * k, cap = StrokeCap.Round))
        }
        else -> eyes.forEach { e ->
            val h = 9.4f * k * open.coerceAtLeast(.12f)
            drawOval(Ink, Offset(e.x - 3.6f * k, e.y - h / 2f), Size(7.2f * k, h))
            if (open > .5f) {
                drawCircle(Color.White, 1.7f * k, Offset(e.x + 1.4f * k, e.y - 2.3f * k))
                drawCircle(Color.White.copy(alpha = .8f), .8f * k, Offset(e.x - 1.3f * k, e.y + 2f * k))
            }
        }
    }
    if (mood == NilaMood.WORRIED) {
        drawLine(Ink.copy(alpha = .85f), q(-14f, -11.5f), q(-5.5f, -14f), 2f * k, StrokeCap.Round)
        drawLine(Ink.copy(alpha = .85f), q(5.5f, -14f), q(14f, -11.5f), 2f * k, StrokeCap.Round)
    }

    val stroke = Stroke(2.5f * k, cap = StrokeCap.Round)
    when (mood) {
        NilaMood.HAPPY -> {
            // A wide grin that keeps chattering a little, as if she is laughing.
            val chatter = if (motion) 1f + .12f * sin(TAU * t / .6f) else 1f
            val mouth = Path().apply { moveTo(q(-6.5f, 4.5f)); quadTo(q(0f, 4.5f + 11.5f * chatter), q(6.5f, 4.5f)); close() }
            drawPath(mouth, MouthDark)
            clipPath(mouth) { drawCircle(Tongue, 4.2f * k, q(0f, 13f * chatter)) }
        }
        NilaMood.CONTENT -> drawPath(Path().apply { moveTo(q(-6f, 5.5f)); quadTo(q(0f, 12f), q(6f, 5.5f)) }, Ink, style = stroke)
        NilaMood.CALM -> drawPath(Path().apply { moveTo(q(-4f, 6.5f)); quadTo(q(0f, 9.5f), q(4f, 6.5f)) }, Ink, style = stroke)
        NilaMood.SLEEPY -> drawOval(Ink, q(-1.6f, 5.5f), Size(3.2f * k, 3.8f * k), style = Stroke(1.8f * k))
        NilaMood.WORRIED -> drawPath(Path().apply {
            moveTo(q(-5.5f, 9f)); quadTo(q(-2.75f, 6.2f), q(0f, 8f)); quadTo(q(2.75f, 9.8f), q(5.5f, 7f))
        }, Ink, style = stroke)
    }
}

/** Three little z's drifting up while she sleeps. */
private fun DrawScope.drawSnooze(k: Float, t: Float) {
    for (i in 0..2) {
        val ph = ((t / 3f) + i / 3f) % 1f
        val x = (76f + ph * 12f + i * 2f) * k
        val y = (30f - ph * 22f) * k
        val s = (3.5f + ph * 3f) * k
        val a = sin(ph * PI.toFloat())
        val z = Path().apply { moveTo(x, y); lineTo(x + s, y); lineTo(x, y + s); lineTo(x + s, y + s) }
        drawPath(z, Ink.copy(alpha = .45f * a), style = Stroke(2.8f * k, cap = StrokeCap.Round))
        drawPath(z, Snooze.copy(alpha = a), style = Stroke(1.5f * k, cap = StrokeCap.Round))
    }
}

/** Sparkles flying out after a tap; [p] runs 0..1. */
private fun DrawScope.drawBurst(p: Float) {
    val k = size.width / 100f
    val center = this.center
    val ease = 1f - (1f - p) * (1f - p)
    for (i in 0 until 9) {
        val a = TAU * i / 9f + .3f
        val dist = (22f + 34f * ease) * k * (if (i % 2 == 0) 1f else .8f)
        val c = center + Offset(cos(a) * dist, sin(a) * dist)
        val r = (5.5f - 3f * p) * k
        val color = when (i % 3) { 0 -> Color.White; 1 -> Color(0xFFFFE07A); else -> Color(0xFFFF9E7A) }.copy(alpha = 1f - p)
        val n = r * .3f
        drawPath(Path().apply {
            moveTo(c.x, c.y - r); lineTo(c.x + n, c.y - n); lineTo(c.x + r, c.y); lineTo(c.x + n, c.y + n)
            lineTo(c.x, c.y + r); lineTo(c.x - n, c.y + n); lineTo(c.x - r, c.y); lineTo(c.x - n, c.y - n); close()
        }, color)
    }
}
