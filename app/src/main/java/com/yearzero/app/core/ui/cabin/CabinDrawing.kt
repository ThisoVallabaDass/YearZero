package com.yearzero.app.core.ui.cabin

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import com.yearzero.app.core.ui.components.HarborScene
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/*
 * The captain's cabin, drawn in one-point perspective. Everything is plain Canvas drawing: no 3D
 * engine, models or image files. The camera sits inside the cabin looking aft at the stern windows;
 * the room stays still (we are on the ship) while the sea outside rolls and bobs. The weather is
 * always fair: a bright sky, a sparkling sea and bunting over the windows.
 *
 * Time t runs 0..LOOP seconds and every cycle divides LOOP, so the animation loops without a jump.
 */
internal const val LOOP = 35f
private const val TAU = (2 * PI).toFloat()

internal val BrassLight = Color(0xFFF6D58E)
internal val Brass = Color(0xFFC9973F)
internal val BrassDark = Color(0xFF7A5420)
private val Flame = Color(0xFFFFB55C)

// Outside, in picture-book colours.
private val Sand = Color(0xFFF4DCA6)
private val Grass = Color(0xFF46B05E)
private val GrassDark = Color(0xFF2F8A4A)
private val Trunk = Color(0xFF8B5A2B)
private val Hull = Color(0xFF7A4A26)
private val HullStripe = Color(0xFFF2C14E)
private val Sail = Color(0xFFFFFCF2)
private val FlagRed = Color(0xFFE6463B)
private val Gull = Color(0xFF3F4E5C)
private val CloudShade = Color(0xFFD9EEFA)

/** Bunting colours, in the order they hang. */
private val Pennants = listOf(Color(0xFFE6463B), Color(0xFFFFC93C), Color(0xFF2D8FE0), Color(0xFF3FB56B), Color(0xFFFFFBF0))

/** Wood colours, by theme. */
internal class CabinWood(
    val wall: Color, val wallDark: Color, val seam: Color, val shine: Color,
    val floorFar: Color, val floorNear: Color, val beam: Color, val frame: Color,
    val scrim: Color, val scrimAlpha: Float, val glow: Float
)

/** Dark theme: warm honey-brown planks in the sunlight, not a gloomy hold. */
internal val NightWood = CabinWood(
    wall = Color(0xFF6B4428), wallDark = Color(0xFF3E2716), seam = Color(0xFF24160C), shine = Color(0xFFA87A4E),
    floorFar = Color(0xFF4A2F1B), floorNear = Color(0xFF6E4A2C), beam = Color(0xFF311E11), frame = Color(0xFF3A2414),
    scrim = Color(0xFF1A110A), scrimAlpha = .30f, glow = .30f
)
internal val DayWood = CabinWood(
    wall = Color(0xFFE0B983), wallDark = Color(0xFFB98A57), seam = Color(0xFF7A5430), shine = Color(0xFFF6DDB0),
    floorFar = Color(0xFFBF915C), floorNear = Color(0xFFE2BC88), beam = Color(0xFF946A3E), frame = Color(0xFF6A4626),
    scrim = Color(0xFFF6EFDF), scrimAlpha = .55f, glow = .12f
)

/** What the stern windows show. */
internal class CabinSky(
    val top: Color, val horizon: Color, val seaFar: Color, val seaNear: Color, val crest: Color,
    val light: Color, val shaft: Float
)

internal val SunnySky = CabinSky(
    top = Color(0xFF3AA0F0), horizon = Color(0xFFC4ECFF), seaFar = Color(0xFF2CC4DC), seaNear = Color(0xFF0B86B0),
    crest = Color.White, light = Color(0xFFFFF4C9), shaft = .22f
)

/** Where the room's planes fall on screen. */
internal class Room(val vp: Offset, val back: Rect, val window: Rect, val glass: Rect) {
    /** The point on the line from the vanishing point through [p], [s] times as far out. */
    fun away(p: Offset, s: Float) = vp + (p - vp) * s
}

/**
 * [top] is the status bar height, [u] one dp in px, [head] how far the viewer's eye has moved
 * (tilt and tab look). Far things move with the eye, the screen plane does not.
 */
internal fun roomGeometry(size: Size, top: Float, u: Float, head: Offset): Room {
    val w = size.width
    val vp = Offset(w / 2f + head.x, top + 94f * u + head.y)
    val wall = head * .45f
    val back = Rect(w * .17f + wall.x, top - 14f * u + wall.y, w * .83f + wall.x, top + 200f * u + wall.y)
    val window = Rect(w * .22f + wall.x, top + 26f * u + wall.y, w * .78f + wall.x, top + 166f * u + wall.y)
    // The glass sits deeper than the wall face, so it is drawn a little closer to the vanishing point.
    val glass = Rect(vp + (window.topLeft - vp) * .9f, vp + (window.bottomRight - vp) * .9f)
    return Room(vp, back, window, glass)
}

private fun poly(a: Offset, b: Offset, c: Offset) = Path().apply {
    moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); close()
}

private fun poly(a: Offset, b: Offset, c: Offset, d: Offset) = Path().apply {
    moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close()
}

/** Deterministic 0..1 noise, so planks and sparkles stay put between frames. */
private fun hash(i: Int): Float {
    var x = i * 374761393 + 668265263
    x = (x xor (x ushr 13)) * 1274126177
    return ((x xor (x ushr 16)) and 0xFFFF) / 65535f
}

internal fun DrawScope.withAlpha(alpha: Float, block: DrawScope.() -> Unit) {
    if (alpha <= .002f) return
    if (alpha >= .998f) { block(); return }
    drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), Paint().apply { this.alpha = alpha }) }
    block()
    drawIntoCanvas { it.restore() }
}

// ---------------------------------------------------------------------------------------------
// The room
// ---------------------------------------------------------------------------------------------

internal fun DrawScope.drawCabinRoom(room: Room, wood: CabinWood, sky: CabinSky, u: Float, windows: Boolean) {
    val b = room.back
    val far = 16f
    val tl = b.topLeft; val tr = b.topRight; val bl = b.bottomLeft; val br = b.bottomRight

    drawRect(wood.beam)
    // Ceiling
    drawPath(poly(room.away(tl, far), tl, tr, room.away(tr, far)), Brush.verticalGradient(listOf(wood.beam, wood.wallDark), 0f, tl.y))
    // Side walls: hull planking, lighter toward the back where the window light reaches.
    drawPath(poly(room.away(tl, far), tl, bl, room.away(bl, far)), Brush.horizontalGradient(listOf(wood.wallDark, wood.wall), 0f, tl.x))
    drawPath(poly(room.away(tr, far), tr, br, room.away(br, far)), Brush.horizontalGradient(listOf(wood.wall, wood.wallDark), tr.x, size.width))
    for (j in 0..10) {
        val f = j / 10f
        val l = Offset(tl.x, tl.y + (bl.y - tl.y) * f)
        val r = Offset(tr.x, tr.y + (br.y - tr.y) * f)
        drawLine(wood.seam.copy(alpha = .55f), l, room.away(l, far), 1.3f * u)
        drawLine(wood.seam.copy(alpha = .55f), r, room.away(r, far), 1.3f * u)
    }
    // Ribs (the ship's frames) on the side walls, wider apart as they come toward us.
    for (s in floatArrayOf(1.16f, 1.45f, 1.95f, 2.9f)) {
        val half = 3.6f * u * s
        for (left in booleanArrayOf(true, false)) {
            val a = room.away(if (left) tl else tr, s)
            val c = room.away(if (left) bl else br, s)
            drawRect(wood.beam, Offset(a.x - half, a.y), Size(half * 2f, c.y - a.y))
            val edge = if (left) a.x + half else a.x - half
            drawLine(wood.shine.copy(alpha = .35f), Offset(edge, a.y), Offset(edge, c.y), 1.2f * u)
        }
    }

    // Floor boards running toward the windows.
    val floor = poly(room.away(bl, far), bl, br, room.away(br, far))
    drawPath(floor, Brush.verticalGradient(listOf(wood.floorFar, wood.floorNear), bl.y, size.height))
    clipPath(floor) {
        val boards = 11
        val step = (br.x - bl.x) / boards
        for (i in -14..boards + 14) {
            val p = Offset(bl.x + step * i, bl.y)
            drawLine(wood.seam.copy(alpha = .6f), p, room.away(p, far), 1.2f * u)
            // Board ends, staggered.
            val rows = floatArrayOf(1.12f, 1.3f, 1.55f, 1.9f, 2.4f, 3.1f, 4.1f, 5.6f, 7.8f, 11f)
            val q = Offset(p.x + step, bl.y)
            rows.forEachIndexed { r, s ->
                if ((i * 7 + r * 3).mod(4) == 0) drawLine(wood.seam.copy(alpha = .5f), room.away(p, s), room.away(q, s), 1.1f * u)
            }
        }
    }

    // Back wall: horizontal planks around the window.
    drawRect(Brush.verticalGradient(listOf(wood.wall, wood.wallDark), b.top, b.bottom), b.topLeft, b.size)
    val w = room.window
    for (j in 1..11) {
        val y = b.top + b.height * j / 12f
        if (windows && y > w.top - 8f * u && y < w.bottom + 8f * u) {
            drawLine(wood.seam.copy(alpha = .6f), Offset(b.left, y), Offset(w.left - 8f * u, y), 1.2f * u)
            drawLine(wood.seam.copy(alpha = .6f), Offset(w.right + 8f * u, y), Offset(b.right, y), 1.2f * u)
        } else {
            drawLine(wood.seam.copy(alpha = .6f), Offset(b.left, y), Offset(b.right, y), 1.2f * u)
        }
        // Grain: one faint line inside each plank.
        val gy = y - b.height / 24f
        drawLine(wood.shine.copy(alpha = .10f), Offset(b.left + hash(j) * 20f * u, gy), Offset(b.right - hash(j + 40) * 30f * u, gy + u), .8f * u)
    }
    // Corner posts where the walls meet.
    drawLine(wood.beam, tl, bl, 5f * u)
    drawLine(wood.beam, tr, br, 5f * u)
    drawLine(wood.beam, bl, br, 3f * u)

    if (windows) {
        // Sunlight from the windows lands on the floor in front of the stern.
        val a = Offset(w.left, b.bottom)
        val c = Offset(w.right, b.bottom)
        val patch = poly(room.away(a, 1.1f), room.away(c, 1.1f), room.away(c, 2.3f), room.away(a, 2.3f))
        val p1 = room.away(a, 1.1f).y
        val p2 = room.away(a, 2.3f).y
        drawPath(patch, Brush.verticalGradient(listOf(sky.light.copy(alpha = sky.shaft * 1.5f), sky.light.copy(alpha = 0f)), p1, p2))
        val beam = poly(w.topLeft, w.topRight, room.away(c, 2.3f), room.away(a, 2.3f))
        drawPath(beam, Brush.verticalGradient(listOf(sky.light.copy(alpha = sky.shaft * .45f), sky.light.copy(alpha = 0f)), w.top, p2))
    }
}

/**
 * A string of pennants across the back wall, above the windows, fluttering a little. It hangs clear
 * of the window frame, which is drawn on a layer above this one.
 */
internal fun DrawScope.drawBunting(room: Room, t: Float, u: Float) {
    val b = room.back
    val y0 = room.window.top - 24f * u
    val sag = 9f * u
    val p0 = Offset(b.left + 6f * u, y0)
    val p2 = Offset(b.right - 6f * u, y0)
    val ctrl = Offset((p0.x + p2.x) / 2f, y0 + 2f * sag)
    fun at(s: Float) = p0 * ((1 - s) * (1 - s)) + ctrl * (2 * (1 - s) * s) + p2 * (s * s)
    drawPath(Path().apply { moveTo(p0.x, p0.y); quadraticTo(ctrl.x, ctrl.y, p2.x, p2.y) }, Color(0xFF5A3A1E), style = Stroke(1.1f * u))
    val count = ((p2.x - p0.x) / (15f * u)).toInt().coerceAtLeast(2)
    for (i in 0 until count) {
        val s = (i + .5f) / count
        val c = at(s)
        val half = 5.5f * u
        rotate(6f * sin(TAU * t / 1.75f + i * .9f), c) {
            drawPath(poly(Offset(c.x - half, c.y), Offset(c.x + half, c.y), Offset(c.x, c.y + 10f * u)), Pennants[i % Pennants.size])
            drawLine(Color.Black.copy(alpha = .12f), Offset(c.x, c.y + 10f * u), Offset(c.x + half, c.y), .8f * u)
        }
    }
}

/** The recessed stern windows: sea view, then the frame over it. */
internal fun DrawScope.drawSternWindow(room: Room, scene: HarborScene, sky: CabinSky, wood: CabinWood, t: Float, u: Float) {
    drawSeaView(room, scene, sky, t, u)
    drawWindowFrame(room, sky, wood, u)
}

/** What is seen through the glass; the only part of the window that moves. */
internal fun DrawScope.drawSeaView(room: Room, scene: HarborScene, sky: CabinSky, t: Float, u: Float, sceneAlpha: Float = 1f, previous: HarborScene? = null) {
    val g = room.glass
    clipPath(Path().apply { addRect(g) }) {
        drawSea(room.vp, g, sky, t, u) {
            if (previous != null) withAlpha(1f - sceneAlpha) { drawHorizonObject(previous, room.vp, sky, t, u) }
            withAlpha(sceneAlpha) { drawHorizonObject(scene, room.vp, sky, t, u) }
        }
    }
}

/** Reveals (the wall's thickness), mullions, panes, frame and sill. */
internal fun DrawScope.drawWindowFrame(room: Room, sky: CabinSky, wood: CabinWood, u: Float) {
    val w = room.window
    val g = room.glass
    // Reveals: top in shadow, sill catching the light, sides in between.
    drawPath(poly(w.topLeft, w.topRight, g.topRight, g.topLeft), wood.beam)
    drawPath(poly(w.bottomLeft, w.bottomRight, g.bottomRight, g.bottomLeft), lerp(wood.wall, sky.light, .3f))
    drawPath(poly(w.topLeft, g.topLeft, g.bottomLeft, w.bottomLeft), wood.wallDark)
    drawPath(poly(w.topRight, g.topRight, g.bottomRight, w.bottomRight), wood.wallDark)
    // Mullions: three tall lights, each split into small panes.
    val col = g.width / 3f
    for (k in 0..2) {
        val x0 = g.left + col * k
        drawLine(wood.frame.copy(alpha = .9f), Offset(x0 + col / 2f, g.top), Offset(x0 + col / 2f, g.bottom), 1.6f * u)
        for (r in 1..2) {
            val y = g.top + g.height * r / 3f
            drawLine(wood.frame.copy(alpha = .9f), Offset(x0, y), Offset(x0 + col, y), 1.6f * u)
        }
    }
    for (k in 1..2) {
        val x = g.left + col * k
        drawLine(wood.frame, Offset(x, g.top), Offset(x, g.bottom), 5f * u)
        drawLine(wood.shine.copy(alpha = .3f), Offset(x - 2f * u, g.top), Offset(x - 2f * u, g.bottom), .8f * u)
    }
    // Frame on the wall face, with a brass inner bead.
    drawRect(wood.frame, w.topLeft, w.size, style = Stroke(7f * u))
    drawRect(Brass.copy(alpha = .7f), Offset(w.left + 4f * u, w.top + 4f * u), Size(w.width - 8f * u, w.height - 8f * u), style = Stroke(1.2f * u))
    // Sill ledge sticking out toward us.
    val s1 = room.away(w.bottomLeft, 1.05f)
    val s2 = room.away(w.bottomRight, 1.05f)
    drawPath(poly(Offset(w.left - 6f * u, w.bottom), Offset(w.right + 6f * u, w.bottom), Offset(s2.x + 8f * u, s2.y), Offset(s1.x - 8f * u, s1.y)), wood.shine.copy(alpha = .8f))
    drawLine(wood.frame, Offset(s1.x - 8f * u, s1.y), Offset(s2.x + 8f * u, s2.y), 3f * u)
}

// ---------------------------------------------------------------------------------------------
// Outside: sky, sea and what sits on the horizon
// ---------------------------------------------------------------------------------------------

private fun DrawScope.drawSea(vp: Offset, glass: Rect, sky: CabinSky, t: Float, u: Float, horizonObjects: DrawScope.() -> Unit) {
    val roll = 2.4f * sin(TAU * t / 7f)
    val bob = 3.2f * u * sin(TAU * t / 5f)
    val big = Rect(glass.left - glass.width, glass.top - glass.height, glass.right + glass.width, glass.bottom + glass.height)
    rotate(roll, vp) {
        translate(0f, bob) {
            val h = vp.y
            drawRect(Brush.verticalGradient(listOf(sky.top, sky.horizon), glass.top - 10f * u, h), Offset(big.left, big.top), Size(big.width, h - big.top))

            // The sun, with slowly turning rays.
            val sun = Offset(vp.x + 52f * u, h - 50f * u)
            drawCircle(Brush.radialGradient(listOf(sky.light.copy(alpha = .75f), sky.light.copy(alpha = 0f)), sun, 46f * u), 46f * u, sun)
            rotate(360f * t / LOOP, sun) {
                for (k in 0 until 12) {
                    val a = TAU * k / 12f
                    val spread = .09f
                    val inner = 15f * u
                    val outer = (if (k % 2 == 0) 27f else 22f) * u
                    drawPath(
                        poly(
                            Offset(sun.x + cos(a - spread) * inner, sun.y + sin(a - spread) * inner),
                            Offset(sun.x + cos(a) * outer, sun.y + sin(a) * outer),
                            Offset(sun.x + cos(a + spread) * inner, sun.y + sin(a + spread) * inner)
                        ),
                        Color(0xFFFFEFA8).copy(alpha = .55f)
                    )
                }
            }
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFFDEB), Color(0xFFFFE36E)), sun, 12f * u), 12f * u, sun)

            // Puffy clouds drifting by, at two speeds.
            for (i in 0..3) {
                val span = glass.width * 1.8f
                val speed = if (i % 2 == 0) 1 else 2
                val x = vp.x - span / 2f + ((t / LOOP) * span * speed + hash(i + 3) * span) % span
                val y = h - 20f * u - (i % 3) * 16f * u - hash(i + 11) * 6f * u
                cloud(Offset(x, y), (26f + hash(i + 21) * 16f) * u, u)
            }

            drawRect(Brush.verticalGradient(listOf(sky.seaFar, sky.seaNear), h, glass.bottom + 8f * u), Offset(big.left, h), Size(big.width, big.bottom - h))
            horizonObjects()
            // A path of sunlight on the water.
            for (k in 0..15) {
                val y = h + 2f * u + k.toFloat().pow(1.5f) * 1.5f * u
                val spread = 3f * u + k * 1.8f * u
                val x = sun.x + (hash(k + 50) - .5f) * 2f * spread
                val a = .6f * (.5f + .5f * sin(TAU * t / 1.75f + k * 1.3f))
                drawLine(sky.light.copy(alpha = a), Offset(x - (2f + k * .4f) * u, y), Offset(x + (2f + k * .4f) * u, y), (1f + k * .08f) * u, StrokeCap.Round)
            }
            // Swell lines, further apart as they come closer.
            for (j in 1..8) {
                val y = h + j.toFloat().pow(1.6f) * 1.7f * u
                val amp = .35f * u * j
                val path = Path()
                var x = glass.left - 30f * u
                var first = true
                while (x <= glass.right + 30f * u) {
                    val yy = y + amp * sin(x / (14f * u + j * 3f * u) + TAU * t / 3.5f * (if (j % 2 == 0) 1f else -1f) + j)
                    if (first) { path.moveTo(x, yy); first = false } else path.lineTo(x, yy)
                    x += 6f * u
                }
                drawPath(path, sky.crest.copy(alpha = .16f + j * .03f), style = Stroke(.9f * u + j * .12f * u))
            }
            // Sparkles twinkling on the water.
            for (k in 0..9) {
                val x = vp.x + (hash(k + 400) - .5f) * glass.width * 1.1f
                val y = h + 5f * u + hash(k + 500) * (glass.bottom - h)
                val a = max(0f, sin(TAU * t / 2.5f + k * 2.3f)).pow(4f)
                if (a > .03f) sparkle(Offset(x, y), (1.5f + 2.5f * a) * u, Color.White.copy(alpha = a), u)
            }
            drawLine(sky.horizon.copy(alpha = .8f), Offset(big.left, h), Offset(big.right, h), .8f * u)
        }
    }
}

private fun DrawScope.cloud(c: Offset, w: Float, u: Float) {
    drawRoundRect(CloudShade, Offset(c.x - w / 2f, c.y - 1f * u), Size(w, 6f * u), CornerRadius(3f * u))
    drawCircle(Color.White, w * .2f, Offset(c.x - w * .24f, c.y - w * .02f))
    drawCircle(Color.White, w * .28f, Offset(c.x + w * .02f, c.y - w * .12f))
    drawCircle(Color.White, w * .19f, Offset(c.x + w * .28f, c.y - w * .01f))
    drawRoundRect(Color.White, Offset(c.x - w / 2f, c.y - 4f * u), Size(w, 6f * u), CornerRadius(3f * u))
}

/** A four-pointed glint. */
private fun DrawScope.sparkle(c: Offset, r: Float, color: Color, u: Float) {
    val k = r * .28f
    drawPath(Path().apply {
        moveTo(c.x, c.y - r); lineTo(c.x + k, c.y - k); lineTo(c.x + r, c.y); lineTo(c.x + k, c.y + k)
        lineTo(c.x, c.y + r); lineTo(c.x - k, c.y + k); lineTo(c.x - r, c.y); lineTo(c.x - k, c.y - k); close()
    }, color)
    if (r > 2f * u) drawCircle(color, r * .22f, c)
}

/** A sandy island with a green hump; [haze] pales it toward the horizon. */
private fun DrawScope.island(x: Float, h: Float, width: Float, height: Float, haze: Float, sky: CabinSky) {
    val sand = lerp(Sand, sky.horizon, haze)
    val green = lerp(Grass, sky.horizon, haze)
    drawPath(Path().apply {
        moveTo(x - width / 2f, h + .5f)
        cubicTo(x - width / 3f, h - height * .35f, x + width / 3f, h - height * .35f, x + width / 2f, h + .5f)
        close()
    }, sand)
    drawPath(Path().apply {
        moveTo(x - width * .38f, h - height * .12f)
        cubicTo(x - width / 4f, h - height, x + width / 4f, h - height * 1.08f, x + width * .38f, h - height * .12f)
        close()
    }, green)
}

private fun DrawScope.drawHorizonObject(scene: HarborScene, vp: Offset, sky: CabinSky, t: Float, u: Float) {
    val h = vp.y
    when (scene) {
        HarborScene.SHIP -> {
            // A cheerful little two-master, drifting slowly along the horizon.
            val x = vp.x - 58f * u + 8f * u * sin(TAU * t / LOOP)
            rotate(4f * sin(TAU * t / 5f + 1f), Offset(x, h)) {
                drawPath(poly(Offset(x - 15f * u, h - 5f * u), Offset(x + 15f * u, h - 5f * u), Offset(x + 10f * u, h + 2f * u), Offset(x - 10f * u, h + 2f * u)), Hull)
                drawLine(HullStripe, Offset(x - 13.5f * u, h - 2.6f * u), Offset(x + 13.5f * u, h - 2.6f * u), 1.2f * u)
                drawLine(Hull, Offset(x - 4f * u, h - 5f * u), Offset(x - 4f * u, h - 26f * u), 1.3f * u)
                drawLine(Hull, Offset(x + 6f * u, h - 5f * u), Offset(x + 6f * u, h - 20f * u), 1.2f * u)
                drawPath(poly(Offset(x - 12f * u, h - 23f * u), Offset(x - 5f * u, h - 23f * u), Offset(x - 5f * u, h - 8f * u), Offset(x - 13f * u, h - 8f * u)), Sail)
                drawPath(poly(Offset(x - 3f * u, h - 24f * u), Offset(x + 3f * u, h - 23f * u), Offset(x + 2f * u, h - 9f * u), Offset(x - 3f * u, h - 9f * u)), Sail)
                drawPath(poly(Offset(x + 7f * u, h - 19f * u), Offset(x + 15f * u, h - 8f * u), Offset(x + 7f * u, h - 7.5f * u)), Sail)
                val wave = 1.2f * u * sin(TAU * t / 1.75f)
                drawPath(poly(Offset(x - 4f * u, h - 26f * u), Offset(x + 3f * u, h - 24.5f * u + wave), Offset(x - 4f * u, h - 23f * u)), FlagRed)
            }
        }
        HarborScene.LIGHTHOUSE -> {
            val x = vp.x - 60f * u
            island(x, h, 64f * u, 12f * u, 0f, sky)
            drawPath(poly(Offset(x - 6f * u, h - 7f * u), Offset(x + 6f * u, h - 7f * u), Offset(x + 4f * u, h - 38f * u), Offset(x - 4f * u, h - 38f * u)), Color(0xFFFFFAF0))
            for (k in 0..1) {
                val y = h - 14f * u - k * 13f * u
                drawPath(poly(Offset(x - 5.6f * u, y), Offset(x + 5.6f * u, y), Offset(x + 5.2f * u, y - 5f * u), Offset(x - 5.2f * u, y - 5f * u)), FlagRed)
            }
            val lamp = Offset(x, h - 42f * u)
            drawRect(GrassDark, Offset(x - 5f * u, h - 46f * u), Size(10f * u, 8f * u))
            drawRect(Color(0xFFFFE6A3), Offset(x - 3f * u, h - 45f * u), Size(6f * u, 5f * u))
            drawPath(poly(Offset(x - 6.5f * u, h - 46f * u), Offset(x, h - 52f * u), Offset(x + 6.5f * u, h - 46f * u)), FlagRed)
            // The beam sweeps round; it is brightest when it points at us.
            val a = TAU * t / 7f
            val toward = max(0f, sin(a))
            val reach = cos(a) * 130f * u
            val beamAlpha = .12f + toward * .2f
            drawPath(poly(lamp, Offset(lamp.x + reach, lamp.y - (6f + 10f * toward) * u), Offset(lamp.x + reach, lamp.y + (6f + 10f * toward) * u)),
                Brush.horizontalGradient(listOf(Color(0xFFFFF1B8).copy(alpha = beamAlpha), Color(0xFFFFF1B8).copy(alpha = 0f)), lamp.x, lamp.x + reach))
            val flare = toward.pow(6f)
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFF7D6).copy(alpha = .9f * flare), Color.Transparent), lamp, 18f * u), 18f * u, lamp)
        }
        HarborScene.BEACON -> {
            // A bell buoy riding the swell, its lamp blinking; two gulls overhead.
            val b = Offset(vp.x - 34f * u, h + 18f * u)
            rotate(9f * sin(TAU * t / 3.5f), Offset(b.x, b.y + 4f * u)) {
                drawPath(poly(Offset(b.x - 7f * u, b.y), Offset(b.x + 7f * u, b.y), Offset(b.x + 3f * u, b.y - 12f * u), Offset(b.x - 3f * u, b.y - 12f * u)), FlagRed)
                drawLine(Color.White, Offset(b.x - 5f * u, b.y - 5f * u), Offset(b.x + 5f * u, b.y - 5f * u), 2.2f * u)
                drawRect(Gull, Offset(b.x - 2.5f * u, b.y - 19f * u), Size(5f * u, 7f * u), style = Stroke(1f * u))
                val on = (t % 2.5f) < .5f
                val lamp = Offset(b.x, b.y - 15.5f * u)
                drawCircle(if (on) Color(0xFFFFE08A) else Color(0xFFB59A55), 1.9f * u, lamp)
                if (on) drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE08A).copy(alpha = .85f), Color.Transparent), lamp, 16f * u), 16f * u, lamp)
            }
            for (g in 0..1) {
                val gx = vp.x + 10f * u + g * 22f * u + 10f * u * sin(TAU * t / 7f + g * 2f)
                val gy = h - 40f * u - g * 10f * u + 3f * u * sin(TAU * t / 3.5f + g)
                val flap = 3f * u * (.5f + .5f * sin(TAU * t / 1.75f + g))
                drawPath(Path().apply {
                    moveTo(gx - 6f * u, gy - flap); quadraticTo(gx - 3f * u, gy - 1f * u, gx, gy)
                    quadraticTo(gx + 3f * u, gy - 1f * u, gx + 6f * u, gy - flap)
                }, Gull.copy(alpha = .9f), style = Stroke(1.3f * u, cap = StrokeCap.Round))
            }
        }
        HarborScene.MAP -> {
            // Islands to discover.
            listOf(Triple(-74f, 30f, 10f), Triple(-38f, 20f, 7f), Triple(34f, 36f, 13f), Triple(74f, 18f, 6f)).forEach { (dx, wd, ht) ->
                island(vp.x + dx * u, h, wd * u, ht * u, .12f + abs(dx) / 500f, sky)
            }
            palm(Offset(vp.x + 38f * u, h - 12f * u), u, t)
        }
        HarborScene.TREASURE -> {
            val x = vp.x - 46f * u
            island(x, h, 66f * u, 14f * u, 0f, sky)
            palm(Offset(x - 8f * u, h - 11f * u), u, t)
            // A small flag marks the spot.
            drawLine(Trunk, Offset(x + 12f * u, h - 9f * u), Offset(x + 12f * u, h - 23f * u), 1.1f * u)
            val wave = 1.5f * u * sin(TAU * t / 1.75f)
            drawPath(poly(Offset(x + 12f * u, h - 23f * u), Offset(x + 21f * u, h - 20.5f * u + wave), Offset(x + 12f * u, h - 18f * u)), FlagRed)
            // Coins of light glinting on the water.
            for (k in 0..6) {
                val gx = vp.x + (hash(k + 200) - .5f) * 120f * u
                val gy = h + 6f * u + hash(k + 300) * 30f * u
                val a = max(0f, sin(TAU * t / 2.5f + k * 2.1f)).pow(3f)
                if (a > .03f) sparkle(Offset(gx, gy), (1.5f + 2.6f * a) * u, BrassLight.copy(alpha = a), u)
            }
        }
    }
}

private fun DrawScope.palm(top: Offset, u: Float, t: Float) {
    val sway = 1.2f * u * sin(TAU * t / 3.5f)
    val crown = Offset(top.x + 3f * u + sway, top.y - 15f * u)
    drawPath(Path().apply { moveTo(top.x, top.y); quadraticTo(top.x - 1f * u, top.y - 8f * u, crown.x, crown.y) }, Trunk, style = Stroke(1.6f * u, cap = StrokeCap.Round))
    for (k in 0..4) {
        val ang = -PI.toFloat() * (.1f + k * .2f)
        val end = Offset(crown.x + cos(ang) * 9f * u, crown.y - sin(ang) * 4f * u + 4f * u)
        drawPath(Path().apply { moveTo(crown.x, crown.y); quadraticTo((crown.x + end.x) / 2f, crown.y - 3f * u, end.x, end.y) },
            if (k % 2 == 0) Grass else GrassDark, style = Stroke(1.6f * u, cap = StrokeCap.Round))
    }
}

// ---------------------------------------------------------------------------------------------
// The lantern
// ---------------------------------------------------------------------------------------------

internal fun DrawScope.drawLantern(anchor: Offset, swing: Float, flicker: Float, glow: Float, u: Float) {
    rotate(swing, anchor) {
        val x = anchor.x
        val top = anchor.y + 44f * u
        // Chain
        var y = anchor.y
        while (y < top - 2f * u) {
            drawOval(BrassDark, Offset(x - 1.6f * u, y), Size(3.2f * u, 4.6f * u), style = Stroke(1.1f * u))
            y += 4f * u
        }
        val body = Offset(x, top + 22f * u)
        // Warm light on everything around it.
        drawCircle(Brush.radialGradient(listOf(Flame.copy(alpha = glow * flicker), Flame.copy(alpha = 0f)), body, 150f * u), 150f * u, body)
        drawCircle(BrassDark, 3.4f * u, Offset(x, top), style = Stroke(1.4f * u))
        drawPath(poly(Offset(x - 5f * u, top + 3f * u), Offset(x + 5f * u, top + 3f * u), Offset(x + 10f * u, top + 10f * u), Offset(x - 10f * u, top + 10f * u)),
            Brush.horizontalGradient(listOf(BrassDark, BrassLight, Brass), x - 10f * u, x + 10f * u))
        drawRoundRect(Brush.radialGradient(listOf(Color(0xFFFFF1C2), Flame.copy(alpha = .95f), Color(0xFFB5621E)), body, 14f * u),
            Offset(x - 8f * u, top + 10f * u), Size(16f * u, 24f * u), CornerRadius(3f * u))
        drawPath(Path().apply {
            moveTo(x, body.y - 7f * u * flicker)
            quadraticTo(x + 3.5f * u, body.y, x, body.y + 4f * u)
            quadraticTo(x - 3.5f * u, body.y, x, body.y - 7f * u * flicker)
        }, Color(0xFFFFFBEA))
        for (k in -1..1) drawLine(BrassDark, Offset(x + k * 5f * u, top + 10f * u), Offset(x + k * 5f * u, top + 34f * u), 1.1f * u)
        drawPath(poly(Offset(x - 10f * u, top + 34f * u), Offset(x + 10f * u, top + 34f * u), Offset(x + 6f * u, top + 39f * u), Offset(x - 6f * u, top + 39f * u)),
            Brush.horizontalGradient(listOf(BrassDark, BrassLight, Brass), x - 10f * u, x + 10f * u))
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFE7A8).copy(alpha = .7f * flicker), Color.Transparent), body, 32f * u), 32f * u, body)
    }
}
