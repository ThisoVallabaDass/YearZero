package com.yearzero.app.core.ui.scene

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Where the camera is and looks: metres, degrees (yaw to the right, pitch up) and the vertical field of view. */
class Pose(var x: Float = 0f, var y: Float = 0f, var z: Float = 0f, var yaw: Float = 0f, var pitch: Float = 0f, var fov: Float = 60f) {
    fun set(o: Pose): Pose { x = o.x; y = o.y; z = o.z; yaw = o.yaw; pitch = o.pitch; fov = o.fov; return this }
    fun copy(): Pose = Pose().set(this)
    /** The same view, give or take a hair. */
    fun near(o: Pose): Boolean = abs(x - o.x) + abs(y - o.y) + abs(z - o.z) < .002f && abs(yaw - o.yaw) + abs(pitch - o.pitch) + abs(fov - o.fov) < .02f

    /** The camera's axes, each three numbers. */
    fun axes(right: FloatArray, up: FloatArray, forward: FloatArray) {
        val y = yaw * RADIANS; val q = pitch * RADIANS
        forward[0] = sin(y) * cos(q); forward[1] = sin(q); forward[2] = -cos(y) * cos(q)
        right[0] = cos(y); right[1] = 0f; right[2] = sin(y)
        up[0] = right[1] * forward[2] - right[2] * forward[1]
        up[1] = right[2] * forward[0] - right[0] * forward[2]
        up[2] = right[0] * forward[1] - right[1] * forward[0]
    }
}

/** The screen a view has to fit: width / height, and the shares of its height (from the top) and width (from the left) that panels leave free. */
data class Screen(val aspect: Float, val free: Float = 1f, val across: Float = 1f)

/** A place the camera can stand. How far you may look around from it is part of the place. */
interface Station {
    /** Degrees you can turn the view to each side, and up and down. */
    val turn: Float
    val nod: Float
    fun pose(screen: Screen, out: Pose): Pose
}

/**
 * A fixed standpoint. [half] is the tangent of the half width that has to stay in view, so narrow
 * screens get a wider lens instead of losing what stands at the sides. [needs] is the share of the
 * height that has to stay free: where bars or panels cover more than that, the view looks lower.
 */
class Standpoint(
    private val x: Float, private val y: Float, private val z: Float, private val yaw: Float, private val pitch: Float, private val fov: Float,
    private val half: Float, override val turn: Float, override val nod: Float, private val needs: Float = 0f
) : Station {
    override fun pose(screen: Screen, out: Pose): Pose {
        val wide = when {                                  // a very wide screen would bend its edges
            screen.aspect <= .75f -> fov
            else -> mix(fov, fov * .86f, ((screen.aspect - .75f) / .75f).coerceIn(0f, 1f))
        }
        out.x = x; out.y = y; out.z = z; out.yaw = yaw
        out.fov = max(wide, 2f * atan(half / screen.aspect) / RADIANS).coerceAtMost(96f)
        val hidden = (needs - screen.free).coerceAtLeast(0f)
        out.pitch = pitch - atan(2f * hidden * tan(out.fov * RADIANS / 2f)) / RADIANS
        return out
    }
}

/**
 * Stands back from ([x], [y], [z]) just far enough for something [width] by [height] metres to fill the
 * free part of the screen, looking along [yaw] and [pitch].
 */
class CloseUp(
    private val x: Float, private val y: Float, private val z: Float, private val yaw: Float, private val pitch: Float,
    private val width: Float, private val height: Float, private val fov: Float = 48f, private val nearest: Float = .8f, private val farthest: Float = 4.2f,
    override val turn: Float = 7f, override val nod: Float = 5f,
    /** Beside a panel, step aside instead of turning: for things looked at from above, where turning would only spin them. */
    private val aside: Boolean = false
) : Station {
    override fun pose(screen: Screen, out: Pose): Pose {
        val t = tan(fov * RADIANS / 2f)
        val distance = max(width / 2f / (t * screen.aspect * screen.across), height / 2f / (t * screen.free)).coerceIn(nearest, farthest)
        // The free part's middle lies above the screen's middle: look a little lower, and the thing moves up.
        val look = pitch - atan((1f - screen.free) * t) / RADIANS
        val yr = yaw * RADIANS; val pr = pitch * RADIANS
        out.x = x - sin(yr) * cos(pr) * distance
        out.y = y - sin(pr) * distance
        out.z = z + cos(yr) * cos(pr) * distance
        val beside = (1f - screen.across) * t * screen.aspect
        if (aside) { out.x += cos(yr) * beside * distance; out.z += sin(yr) * beside * distance; out.yaw = yaw }
        else out.yaw = yaw + atan(beside) / RADIANS      // likewise a little to the right of it
        out.pitch = look; out.fov = fov
        return out
    }
}

/**
 * Moves the camera between stations and lets the viewer look around. All calls come from the main
 * thread; [update] advances it by one frame and leaves the result in [pose].
 */
class CameraRig(start: Station) {
    val pose = Pose()
    var station: Station = start
        private set
    /** 1 while standing still, rising from 0 during a move. */
    var progress = 1f
        private set
    val moving: Boolean get() = progress < 1f
    /** How far the viewer has turned away from the station's own direction, in degrees. */
    var turned = 0f
        private set
    var nodded = 0f
        private set
    /** 1 is the station's own lens; smaller is closer. */
    var zoom = 1f
        private set

    private val from = Pose()
    private val to = Pose()
    private var viaX = 0f; private var viaY = 0f; private var viaZ = 0f
    private var curved = false
    /** Placed somewhere by [jumpTo] and not on the way to a station yet. */
    private var loose = false
    private var seconds = 1f
    private var clock = 1f
    private var spin = 0f
    private var held = false
    private var leanX = 0f
    private var leanY = 0f
    private var near = 1f
    private val lean = Pose(fov = 0f)          // what the lean added to the last frame
    private var screen = Screen(.45f)

    init { start.pose(screen, to); pose.set(to); from.set(to) }

    /** Call when the screen or the panel over it changes. A move under way bends to the new place; otherwise the camera glides there. */
    fun fit(next: Screen) {
        if (next == screen) return
        val turnedScreen = screen.aspect != next.aspect
        screen = next
        when {
            loose -> Unit
            moving -> { station.pose(screen, to); nearTurn() }
            turnedScreen -> { station.pose(screen, to); from.set(to) }
            else -> { station.pose(screen, scratch); if (!scratch.near(to)) glide(station, .45f, null) }
        }
    }
    private val scratch = Pose()

    /** Turn the short way round. */
    private fun nearTurn() {
        while (to.yaw - from.yaw > 180f) to.yaw -= 360f
        while (to.yaw - from.yaw < -180f) to.yaw += 360f
    }

    /** [via] lifts the path over things in between: x, y, z of the point the curve bends toward. */
    fun goTo(next: Station, duration: Float, via: FloatArray? = null) {
        station = next
        glide(next, duration, via)
    }

    /** Places the camera at once, as at the start of the entrance. */
    fun jumpTo(place: Pose) { loose = true; lean.set(Pose(fov = 0f)); from.set(place); to.set(place); pose.set(place); progress = 1f; clock = 1f; turned = 0f; nodded = 0f; zoom = 1f; spin = 0f }

    private fun glide(next: Station, duration: Float, via: FloatArray?) {
        loose = false
        from.set(pose)
        from.x -= lean.x; from.y -= lean.y; from.z -= lean.z; from.yaw -= lean.yaw; from.pitch -= lean.pitch      // it is added again every frame
        next.pose(screen, to)
        nearTurn()
        turned = 0f; nodded = 0f; zoom = 1f; spin = 0f; held = false
        curved = via != null
        if (via != null) { viaX = via[0]; viaY = via[1]; viaZ = via[2] }
        if (duration <= 0f) { from.set(to); progress = 1f; clock = 1f } else { seconds = duration; clock = 0f; progress = 0f }
    }

    /** Ends a move at once, for a tap that skips the entrance. */
    fun finish() { from.set(to); clock = 1f; progress = 1f }

    /** The viewer drags by this many degrees; the world follows the finger. */
    fun drag(degreesX: Float, degreesY: Float) {
        if (moving) return
        held = true
        turned = stretch(turned - degreesX, station.turn)
        nodded = stretch(nodded + degreesY, station.nod)
    }

    /** Let go with this speed in degrees per second. */
    fun release(degreesPerSecond: Float) { held = false; spin = -degreesPerSecond.coerceIn(-90f, 90f) }

    fun pinch(factor: Float) { if (!moving) zoom = (zoom / factor).coerceIn(.55f, 1f) }

    /** Back to the station's own direction. */
    fun straighten() { held = false; spin = 0f; if (!moving) glide(station, .5f, null) }

    val away: Boolean get() = abs(turned) > 6f || abs(nodded) > 4f || zoom < .92f

    /** Past the limit it gives way less and less, like something on a spring. */
    private fun stretch(value: Float, limit: Float): Float {
        val over = abs(value) - limit
        return if (over <= 0f) value else (if (value > 0f) 1f else -1f) * (limit + over / (1f + over / 5f))
    }

    /** [leanTo] x and y in -1..1: the phone's tilt or the pointer's place; it shifts the eye a little. */
    fun update(dt: Float, leanToX: Float, leanToY: Float, sway: Float = 1f): Pose {
        val step = dt.coerceIn(0f, .1f)
        if (clock < 1f) { clock = (clock + step / seconds).coerceAtMost(1f); progress = ease(clock).let { if (clock >= 1f) 1f else it.coerceAtMost(.9999f) } }
        val t = progress
        if (t >= 1f) pose.set(to) else {
            if (curved) {
                val a = (1f - t) * (1f - t); val b = 2f * t * (1f - t); val c = t * t
                pose.x = a * from.x + b * viaX + c * to.x; pose.y = a * from.y + b * viaY + c * to.y; pose.z = a * from.z + b * viaZ + c * to.z
            } else { pose.x = mix(from.x, to.x, t); pose.y = mix(from.y, to.y, t); pose.z = mix(from.z, to.z, t) }
            pose.yaw = mix(from.yaw, to.yaw, t); pose.pitch = mix(from.pitch, to.pitch, t); pose.fov = mix(from.fov, to.fov, t)
        }
        if (!held) {
            turned += spin * step
            spin *= exp(-3.2f * step)
            val back = 1f - exp(-9f * step)
            if (abs(turned) > station.turn) { turned = mix(turned, if (turned > 0f) station.turn else -station.turn, back); spin *= .8f }
            if (abs(nodded) > station.nod) nodded = mix(nodded, if (nodded > 0f) station.nod else -station.nod, back)
        }
        val follow = 1f - exp(-6.5f * step)
        leanX = mix(leanX, leanToX.coerceIn(-1f, 1f), follow)
        leanY = mix(leanY, leanToY.coerceIn(-1f, 1f), follow)
        near = mix(near, sway * (if (station.turn > 20f) 1f else .45f), follow)
        val yr = pose.yaw * RADIANS
        // Turning also carries the head sideways, so near things move against far ones.
        val side = turned / 34f * .35f * (if (station.turn > 20f) 1f else .3f)
        lean.x = cos(yr) * leanX * .10f * near; lean.z = sin(yr) * leanX * .10f * near; lean.y = leanY * .06f * near
        lean.yaw = -leanX * 1.3f * near; lean.pitch = -leanY * .9f * near
        pose.x += cos(yr) * side + lean.x; pose.z += sin(yr) * side + lean.z; pose.y += lean.y
        pose.yaw += turned + lean.yaw
        pose.pitch += nodded + lean.pitch
        pose.fov *= zoom
        return pose
    }

    /** Something still changes without new input. */
    val restless: Boolean get() = moving || abs(spin) > .4f || abs(turned) > station.turn + .05f || abs(nodded) > station.nod + .05f

    companion object {
        /** Seconds a move should take: longer ways take longer, but never drag. */
        fun travelTime(a: Pose, b: Pose): Float {
            val d = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y) + (a.z - b.z) * (a.z - b.z))
            return (.55f + d * .075f).coerceIn(.55f, 1.25f)
        }
    }
}

/** Turns a pose into the matrix that both the picture and the touch targets use. */
class Projection {
    val matrix = FloatArray(16)
    val right = FloatArray(3); val up = FloatArray(3); val forward = FloatArray(3); val eye = FloatArray(3)
    private val lens = FloatArray(16); private val view = FloatArray(16); private val point = FloatArray(4)

    fun set(pose: Pose, aspect: Float) {
        pose.axes(right, up, forward)
        eye[0] = pose.x; eye[1] = pose.y; eye[2] = pose.z
        Mat4.perspective(lens, pose.fov * RADIANS, aspect, NEAR, FAR)
        Mat4.view(view, eye, right, up, forward)
        Mat4.multiply(matrix, lens, view)
    }

    /** Screen place of a scene point as shares of width and height, 0..1 from the top left; false behind the camera. */
    fun place(x: Float, y: Float, z: Float, out: FloatArray): Boolean {
        Mat4.transform(point, matrix, x, y, z, 1f)
        if (point[3] <= NEAR) return false
        out[0] = point[0] / point[3] * .5f + .5f
        out[1] = .5f - point[1] / point[3] * .5f
        return true
    }

    companion object { const val NEAR = .12f; const val FAR = 4200f }
}
