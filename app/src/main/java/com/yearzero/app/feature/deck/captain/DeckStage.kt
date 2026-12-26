package com.yearzero.app.feature.deck.captain

import android.content.Context
import androidx.core.content.edit
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.view.View
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.yearzero.app.core.ui.cabin.ShipTilt
import com.yearzero.app.core.ui.scene.CameraRig
import com.yearzero.app.core.ui.scene.DeckSound
import com.yearzero.app.core.ui.scene.Mat4
import com.yearzero.app.core.ui.scene.Pose
import com.yearzero.app.core.ui.scene.Projection
import com.yearzero.app.core.ui.scene.SceneSurface
import com.yearzero.app.core.ui.scene.Screen
import com.yearzero.app.core.ui.scene.Station
import com.yearzero.app.core.ui.scene.ease
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Something that opens and shuts with a soft start and stop, 0..1. */
internal class Swing(private val seconds: Float) {
    private var clock = 0f
    var open = false
    val value: Float get() = ease(clock)
    val restless: Boolean get() = clock != if (open) 1f else 0f
    /** Open or shut at once. */
    fun jump(next: Boolean) { open = next; clock = if (next) 1f else 0f }
    fun step(dt: Float) { clock = if (open) minOf(1f, clock + dt / seconds) else maxOf(0f, clock - dt / seconds) }
}

/** A number that follows another one, slowing down as it gets near. */
internal class Follow(var value: Float, private val speed: Float) {
    var target = value
    val restless: Boolean get() = value != target
    fun step(dt: Float): Float {
        value = if (abs(target - value) < .002f) target else value + (target - value) * (1f - exp(-speed * dt))
        return value
    }
}

/** How the sea moves the ship. The picture and the touch targets on far islands both use it. */
internal class Rocking {
    var roll = 0f; private set
    var tip = 0f; private set
    /** Ship to outside world, and back. */
    val rock = FloatArray(16)
    val unrock = FloatArray(16)
    private val a = FloatArray(16); private val b = FloatArray(16)

    fun set(time: Float, strength: Float) {
        roll = strength * (1.5f * sin(time * .55f) + .5f * sin(time * .93f + 1f)) * RAD
        tip = strength * (.9f * sin(time * .43f + 2f) + .3f * sin(time * .81f)) * RAD
        Mat4.rotation(a, 0f, 0f, 1f, roll); Mat4.rotation(b, 1f, 0f, 0f, tip); Mat4.multiply(rock, a, b)
        rock[13] = strength * .16f * sin(time * .47f + .6f)
        Mat4.invert(unrock, rock)
    }

    private companion object { const val RAD = .017453292f }
}

/**
 * What the deck remembers between starts of the app, in a small file of its own.
 *
 * Most of all it counts 3D starts that never reached a picture. After two of them in a row the
 * graphics driver most likely took the whole app down, so the deck shows its painted picture instead:
 * the first page of the app must never be able to lock its owner out. The count has to be on disk
 * before the driver is called, so it is written at once and not through the settings store.
 */
internal class DeckMemory(context: Context, place: String = "deck_scene") {
    private val store = context.getSharedPreferences(place, Context.MODE_PRIVATE)
    val tripped: Boolean get() = store.getInt(STARTS, 0) >= 2
    fun starting() { store.edit(commit = true) { putInt(STARTS, store.getInt(STARTS, 0) + 1) } }
    fun fine() { if (store.getInt(STARTS, 0) != 0) store.edit { putInt(STARTS, 0) } }

    /** True once a day: the flight over the ship is a welcome, not something to sit through at every start. */
    fun firstToday(today: LocalDate): Boolean {
        if (store.getLong(DAY, -1L) == today.toEpochDay()) return false
        store.edit { putLong(DAY, today.toEpochDay()) }
        return true
    }

    /** False until the first look round the deck has been explained. */
    var welcomed: Boolean
        get() = store.getBoolean(WELCOMED, false)
        set(value) { store.edit { putBoolean(WELCOMED, value) } }

    private companion object { const val STARTS = "unfinished_starts"; const val DAY = "last_entrance"; const val WELCOMED = "welcomed" }
}

/**
 * The deck as the app sees it: where the camera stands, what is open, what glows, and how it is
 * drawn. Compose reads its state, [run] moves it along. Everything here belongs to the main thread;
 * the drawing thread only ever gets copies of a [DeckFrame].
 */
@Stable
class DeckStage(context: Context) {
    /** CLOSED: not asked for yet. OPENING: the 3D ship is still loading behind a picture. PICTURE: there is no 3D ship. */
    enum class Show { CLOSED, OPENING, LIVE, PICTURE }

    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val memory = DeckMemory(app)

    var show by mutableStateOf(Show.CLOSED)
        private set
    /** Why there is no 3D ship although it was asked for; null when all is well. */
    var trouble by mutableStateOf<String?>(null)
        private set
    /** The object we have stepped up to. */
    var focus by mutableStateOf<DeckObject?>(null)
        private set
    /** The settings behind the name board are open. */
    var settings by mutableStateOf(false)
        private set
    /** The first flight over the ship, from the picture that opens the app until we are nearly at the wheel. */
    var arriving by mutableStateOf(false)
        private set
    /** On the way through a door to another page. */
    var leaving by mutableStateOf(false)
        private set
    /** The viewer has turned away from the place's own direction. */
    var astray by mutableStateOf(false)
        private set
    /** True once the ship has been drawn since it was last hidden, so uncovering it shows no gap. */
    var fresh by mutableStateOf(false)
        private set
    /** Goes up whenever the view changes; everything laid out over the scene reads it. */
    var view by mutableIntStateOf(0)
        private set
    /** The heading the wheel points at, as an index of [Heading.WHEEL]. */
    var heading by mutableIntStateOf(0)
        private set
    /** The deck has been touched; sound may start only after that. */
    var touched by mutableStateOf(false)
        private set
    /** The short explanation for the first visit is still due. */
    var newcomer by mutableStateOf(!memory.welcomed)
        private set
    /** What the name board says, for the painted picture, which has no writing of its own. */
    var board by mutableStateOf<Bitmap?>(null)
        private set

    /** Played when something on board makes a sound. */
    var onSound: (DeckSound) -> Unit = {}

    /** Nothing is open and nobody is under way: the whole deck can be used. */
    val quiet: Boolean get() = focus == null && !settings && !arriving && !leaving

    private var wantsScene = true
    private var still = false
    var width by androidx.compose.runtime.mutableFloatStateOf(0f)
        private set
    var height by androidx.compose.runtime.mutableFloatStateOf(0f)
        private set
    private var page = 1f                                  // share of the height above the app's bottom bar
    var free by androidx.compose.runtime.mutableFloatStateOf(1f)
        private set
    var across by androidx.compose.runtime.mutableFloatStateOf(1f)
        private set

    private val rig = CameraRig(Stations.HELM)
    private val projection = Projection()
    private val frame = DeckFrame()
    private val box = FrameBox()
    private val renderer = CaptainsDeckRenderer(app.assets, box, onFirstFrame = { main.post { onReady() } }, onFailed = { why -> main.post { onFailed(why) } })
    private var surface: SceneSurface? = null

    private val cabinDoor = Swing(.95f); private val navigationDoor = Swing(.95f)
    private val water = Follow(.5f, 2.6f)
    private val gleam = Follow(0f, 12f)
    private val wheel = Follow(0f, 6.5f)
    private val exposure = Follow(1f, 3.5f)
    private val calm = Follow(1f, 2.2f)                   // how strongly the ship rocks
    private var marked: DeckObject? = null
    private var wheelHeld = false
    private var leanX = 0f; private var leanY = 0f         // from a mouse pointer
    private var touching = false

    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var dirty = true
    private var visible = false
    private var shownAt = 0L                               // frames drawn when the ship last came into view
    private var last = 0L
    private var asked = 0L
    private var late = 0; private var judged = 0; private var settling = 0f
    private var step = 0                                   // quality steps given up so far
    private var full = 1f

    // ------------------------------------------------------------------------------------- set-up

    /** [scene]: draw the 3D ship if this phone can. [reduced]: no rocking, no camera flights. */
    fun configure(scene: Boolean, reduced: Boolean, hour: Float) {
        if (still != reduced) { still = reduced; calm.target = if (reduced) 0f else 1f; if (reduced) calm.value = 0f }
        if (still && arriving) skipEntrance()
        frame.hour = hour
        if (show == Show.CLOSED || scene != wantsScene) {
            wantsScene = scene
            if (settings) leave()
            open()
        }
        change()
    }

    /** Decides whether to try the 3D ship. */
    private fun open() {
        trouble = null
        when {
            !wantsScene -> toPicture(null)
            !SceneSurface.supported(app) -> toPicture("This phone's graphics chip is too old for the 3D ship.")
            memory.tripped -> toPicture("The 3D ship did not start twice in a row, so its picture is shown.")
            else -> {
                fresh = false
                arriving = show == Show.CLOSED && !still && memory.firstToday(LocalDate.now())
                show = Show.OPENING
                if (arriving) rig.jumpTo(Stations.ARRIVAL) else stand()
            }
        }
    }

    /** Another go at the 3D ship after [trouble]. */
    fun retry() { memory.fine(); step = 0; leave(); open(); change() }

    /** List mode can outlive the Activity. Drop the previous close-up before recreating a surface. */
    fun close() {
        visible(false)
        leave()
        arriving = false
        leaving = false
        show = Show.CLOSED
        fresh = false
        trouble = null
        stand()
    }

    private fun toPicture(why: String?) {
        trouble = why
        show = Show.PICTURE
        fresh = true
        surface = null
        leave(); arriving = false; leaving = false
        stand()
    }

    /** Puts the camera where it belongs without a flight. */
    private fun stand() { rig.goTo(home(), 0f); change() }
    private fun home(): Station = if (show == Show.PICTURE) PICTURE else Stations.HELM

    /** The view for the drawing; Compose calls this when it needs one. */
    fun surface(context: Context): SceneSurface {
        memory.starting()
        publish()
        return SceneSurface(context, renderer).also { surface = it; quality(); if (!visible) { it.run(false); it.visibility = View.INVISIBLE } }
    }

    fun surfaceGone() { surface = null; if (show == Show.LIVE) { show = Show.OPENING; fresh = false } }

    private fun onReady() {
        memory.fine()
        settling = 1.5f
        if (show != Show.OPENING) return
        fresh = true
        show = Show.LIVE
        if (arriving) rig.goTo(Stations.HELM, ENTRANCE, Stations.ARRIVAL_VIA)
        android.util.Log.d("CaptainsDeck", report())
        change()
    }

    private fun onFailed(why: String) {
        memory.fine()
        if (show == Show.OPENING || show == Show.LIVE) {
            android.util.Log.w("CaptainsDeck", "Using the still deck: $why")
            toPicture("3D is unavailable on this display.")
        }
    }

    fun loadTimeout() {
        if (show == Show.OPENING) onFailed("loading timed out")
    }

    fun resize(w: Float, h: Float) {
        if (w <= 0f || h <= 0f || (w == width && h == height)) return
        width = w; height = h
        full = sqrt(PIXELS / (w * h)).coerceIn(.5f, 1f)
        quality()
        fit()
    }

    /** The app's bottom bar covers what lies below [share] of the height. */
    fun pageEnds(share: Float) { if (abs(page - share) > .004f) { val same = free == page; page = share; if (same) { free = share; fit() } } }

    /** Panels cover the lower part ([free] of the height stays) or the right part ([across] of the width stays). */
    fun leaveFree(free: Float, across: Float) {
        if (abs(this.free - free) < .004f && abs(this.across - across) < .004f) return
        this.free = free; this.across = across
        fit()
    }

    private fun screen() = Screen(if (width > 0f) width / height else .45f, free.coerceIn(.35f, 1f), across.coerceIn(.4f, 1f))
    private fun fit() {
        if (width <= 0f) return
        rig.fit(screen())
        if (still || show == Show.PICTURE) rig.finish()
        change()
    }

    // ------------------------------------------------------------------------------------- the frame loop

    /** Shown or hidden behind another page. Hidden, nothing is drawn and nothing runs. */
    fun visible(next: Boolean) {
        if (next == visible) return
        visible = next
        val s = surface
        if (next) { checkPower(); shownAt = renderer.drawn; asked = shownAt; settling = 1f; s?.visibility = View.VISIBLE; s?.run(true) }
        else { memory.fine(); s?.run(false); s?.visibility = View.INVISIBLE; if (show == Show.LIVE) fresh = false }
        change()
    }

    private fun change() { dirty = true; wake.trySend(Unit) }

    private val restless: Boolean
        get() = dirty || touching || rig.restless || cabinDoor.restless || navigationDoor.restless ||
            water.restless || gleam.restless || wheel.restless || exposure.restless || calm.restless || (show == Show.LIVE && !fresh)

    /** Runs as long as it is not cancelled. With animations off it sleeps until something changes. */
    suspend fun run(tilt: ShipTilt) {
        last = 0L
        while (true) {
            val draws = visible && (show == Show.LIVE || show == Show.OPENING)
            val tilted = !still && draws && (abs(tilt.x - seenTiltX) > .01f || abs(tilt.y - seenTiltY) > .01f)
            if (!visible || (!restless && !tilted && (still || !draws))) { last = 0L; wake.receive(); continue }
            // 60 pictures a second while something moves, 30 for the sea alone; a touch ends the wait at once.
            val lively = (restless || tilted) && step < 3 && !saving
            // On a 120 Hz display an 18 ms sleep can land on frame three, then skip frame four.
            // Wait once per *drawn* frame and sample vsync until the next deadline.
            if (!lively && last != 0L) {
                val waitMs = (last + 22_000_000L - System.nanoTime()) / 1_000_000L
                if (waitMs > 0) withTimeoutOrNull(waitMs) { wake.receive() }
            }
            withFrameNanos { now ->
                val gap = if (last == 0L) Long.MAX_VALUE else now - last
                if (gap >= if (lively) 14_000_000L else 30_000_000L) {
                    val dt = if (last == 0L) .016f else (gap / 1e9f).coerceAtMost(.1f)
                    last = now
                    advance(dt, if (still) 0f else tilt.x, if (still) 0f else tilt.y)
                    if (draws && show == Show.LIVE && !still && !saving) judge(dt)
                }
            }
        }
    }

    private var seenTiltX = 0f; private var seenTiltY = 0f
    private var saving = false

    private fun advance(dt: Float, tiltX: Float, tiltY: Float) {
        dirty = false
        seenTiltX = tiltX; seenTiltY = tiltY
        cabinDoor.step(dt); navigationDoor.step(dt)
        water.step(dt); gleam.step(dt); exposure.step(dt); calm.step(dt)
        if (!wheelHeld) wheel.step(dt)
        val live = show == Show.LIVE || show == Show.OPENING
        if (!still && live) frame.time += dt
        val p = rig.update(dt, (tiltX + leanX).coerceIn(-1f, 1f), (tiltY + leanY).coerceIn(-1f, 1f), if (still || !live) 0f else 1f)
        if (arriving && show == Show.LIVE && (!rig.moving || rig.progress > .9f)) arriving = false
        if (astray != rig.away) astray = rig.away
        if (show == Show.LIVE && !fresh && renderer.drawn > shownAt) fresh = true
        if (width > 0f) {
            projection.set(p, width / height)
            var d = 0f
            for (i in 0..15) d = maxOf(d, abs(projection.matrix[i] - seen[i]))
            if (d > 2e-4f) { projection.matrix.copyInto(seen); view++ }
        }
        if (live) publish()
    }

    private val seen = FloatArray(16)

    private fun publish() {
        val f = frame
        f.pose.set(rig.pose)
        f.aspect = if (width > 0f) width / height else .45f
        f.rocking = calm.value
        val idle = if (focus == DeckObject.WHEEL || wheelHeld) 0f else calm.value * 3f * sin(f.time * .35f)
        f.wheel = wheel.value + idle
        f.cabinDoor = cabinDoor.value; f.navigationDoor = navigationDoor.value
        f.water = water.value; f.gleam = gleam.value; f.exposure = exposure.value
        f.fine = step < 2
        box.put(f)
        surface?.let { asked++; it.requestRender() }
    }

    /** Watches whether drawing keeps up while something moves; if not, it gives up a little sharpness, then the small extras. */
    private fun judge(dt: Float) {
        if (settling > 0f) { settling -= dt; asked = renderer.drawn; judged = 0; late = 0; return }
        judged++
        if (asked - renderer.drawn > 1) { late++; asked = renderer.drawn + 1 }
        if (judged < 90) return
        if (late > 62 && step == SHARPNESS.lastIndex) {
            toPicture("The phone could not keep up with the 3D view.")
        } else if (late > 38 && step < SHARPNESS.size - 1) {
            step++
            settling = 1f
            quality()
            android.util.Log.d("CaptainsDeck", report())
        }
        judged = 0; late = 0
    }

    private fun quality() { surface?.resolution(full * SHARPNESS[step]) }

    /** Battery saver halves the frame rate; checked whenever the deck comes into view. */
    private fun checkPower() { saving = app.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true }

    /** For the log and the tests: the quality step in use and the frames drawn so far. */
    fun report(): String = "show=$show step=$step sharpness=${full * SHARPNESS[step]} drawn=${renderer.drawn}"

    // ------------------------------------------------------------------------------------- moving about

    private fun travel(to: Station, seconds: Float? = null) {
        if (show == Show.PICTURE) { change(); return }
        if (still) rig.goTo(to, 0f) else {
            to.pose(screen(), scratch)
            rig.goTo(to, seconds ?: CameraRig.travelTime(rig.pose, scratch), Stations.via(rig.pose, scratch))
        }
        change()
    }
    private val scratch = Pose()

    /** Steps up to [o]. */
    fun visit(o: DeckObject) {
        val station = o.station ?: return
        settings = false; arriving = false
        focus = o
        mark(null)
        travel(station)
        when (o) {
            DeckObject.COMPASS -> onSound(DeckSound.COMPASS)
            DeckObject.JOURNAL -> onSound(DeckSound.PAPER)
            else -> onSound(DeckSound.STEP)
        }
    }

    fun openSettings() {
        leave()
        settings = true; arriving = false
        exposure.target = 1f
        travel(Stations.BOARD)
        onSound(DeckSound.STEP)
    }

    /** From wherever we are, back to where we were standing. */
    fun back() {
        leave()
        travel(home())
    }

    private fun leave() {
        focus = null; settings = false; free = page; across = 1f
        exposure.target = 1f
        if (width > 0f) rig.fit(screen())
        wheelHeld = false
        turnWheelTo(0, quietly = true)
    }

    fun skipEntrance() {
        arriving = false
        stand()
    }

    /** To the wheel and the view straight ahead, from anywhere on the deck. */
    fun home(animated: Boolean = true) {
        when {
            arriving -> skipEntrance()
            focus != null || settings -> back()
            else -> straighten()
        }
        if (!animated) stand()
    }

    /** The view straight ahead again. */
    fun straighten() { if (still) stand() else rig.straighten(); change() }

    /** The flight for a page change that is under way. */
    fun depart(o: DeckObject?) {
        if (leaving) return
        leaving = true; arriving = false
        exit = o
        if (show != Show.LIVE || still) return
        when (o) {
            DeckObject.CABIN_DOOR -> cabinDoor.open = true
            DeckObject.NAVIGATION_DOOR -> navigationDoor.open = true
            else -> Unit
        }
        exposure.target = if (o?.threshold != null) 1.35f else 1f
        travel(o?.threshold ?: Stations.AHEAD, 1.05f)
        when (o) {
            DeckObject.CABIN_DOOR, DeckObject.NAVIGATION_DOOR -> onSound(DeckSound.DOOR)
            else -> onSound(DeckSound.STEP)
        }
    }

    /** The door we went out by; the same one lets us back in. */
    var exit: DeckObject? = null
        private set

    /** Back on deck from another page: we come out of where we went in, and return to the helm. */
    fun arrive() {
        leaving = false
        leave()
        if (show == Show.LIVE && !still && exit?.threshold != null) {
            (exit?.threshold ?: Stations.AHEAD).pose(screen(), scratch)
            rig.jumpTo(scratch)
            rig.goTo(Stations.HELM, 1.1f, Stations.via(scratch, HELM_POSE))
        } else if (!arriving) stand()
        cabinDoor.open = false; navigationDoor.open = false
        exit = null
        change()
    }

    // ------------------------------------------------------------------------------------- touch

    fun touch(down: Boolean) {
        touching = down
        if (down) touched = true
        if (down && arriving) skipEntrance()
        change()
    }

    /** The view follows the finger; pixels. */
    fun drag(dx: Float, dy: Float) {
        if (width <= 0f || show == Show.PICTURE || focus == DeckObject.WHEEL) return
        val t = tan(rig.pose.fov / 2f * RAD)
        rig.drag(dx / width * 2f * atan(t * width / height) / RAD, dy / height * rig.pose.fov)
        greeted()
        change()
    }

    fun release(pixelsPerSecond: Float) {
        if (width > 0f) rig.release((if (still) 0f else pixelsPerSecond) / width * 2f * atan(tan(rig.pose.fov / 2f * RAD) * width / height) / RAD)
        change()
    }

    fun pinch(factor: Float) { if (focus == null && show != Show.PICTURE) { rig.pinch(factor); change() } }

    /** A mouse pointer leans the view a little; -1..1 from the middle. */
    fun pointer(x: Float, y: Float) { if (still) return; leanX = x * .8f; leanY = -y * .6f; change() }

    /** Lets [o] glow, or nothing. */
    fun mark(o: DeckObject?) {
        if (o == marked) return
        marked = o
        if (o != null) { o.bounds.lo.copyInto(frame.markLo); o.bounds.hi.copyInto(frame.markHi) }
        gleam.target = if (o == null) 0f else 1f
        change()
    }

    /** Ends the glow of [o], unless something else has taken it over. */
    fun unmark(o: DeckObject) { if (marked == o) mark(null) }

    /** The first look round has happened. */
    fun greeted() { if (newcomer) { newcomer = false; memory.welcomed = true } }

    // ------------------------------------------------------------------------------------- the wheel

    /** The viewer turns the wheel by hand; degrees, clockwise. */
    fun turnWheel(clockwise: Float) {
        wheelHeld = true
        wheel.value -= clockwise; wheel.target = wheel.value
        val n = Heading.WHEEL.size
        val next = ((-wheel.value / (360f / n)).roundToInt() % n + n) % n
        if (next != heading) { heading = next; onSound(DeckSound.WHEEL) }
        change()
    }

    fun letGoOfWheel() { wheelHeld = false; wheel.target = nearestSpoke(heading); change() }

    /** Lets the king spoke swing round to a heading. */
    fun turnWheelTo(index: Int, quietly: Boolean = false) {
        if (heading != index && !quietly) onSound(DeckSound.WHEEL)
        heading = index
        wheel.target = nearestSpoke(index)
        if (still) wheel.value = wheel.target
        change()
    }

    private fun nearestSpoke(index: Int): Float {
        val at = -index * 360f / Heading.WHEEL.size
        return at + ((wheel.value - at) / 360f).roundToInt() * 360f
    }

    // ------------------------------------------------------------------------------------- what the app tells the ship

    fun fillCask(share: Float) { val s = share.coerceIn(0f, 1f); if (water.target != s) { water.target = s; if (still) water.value = s; change() } }

    /** The two lanterns by the name board: red when the app lacks a permission, blue when you should drink. */
    fun setLanterns(needsPermission: Boolean, thirsty: Boolean) {
        (if (needsPermission) RED else AMBER).copyInto(frame.portFlame)
        (if (thirsty) BLUE else AMBER).copyInto(frame.starboardFlame)
        change()
    }

    fun write(on: Ink, bitmap: Bitmap) { renderer.write(on, bitmap); if (on == Ink.BOARD) board = bitmap; change() }

    // ------------------------------------------------------------------------------------- where things are on the screen

    private val spot = FloatArray(2)

    /** The screen box round [b] in window pixels, or null if part of it lies behind the viewer. */
    fun outline(b: Bounds): Rect? {
        if (width <= 0f) return null
        var x0 = Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y1 = -Float.MAX_VALUE
        for (k in 0..7) {
            if (!projection.place(if (k and 1 == 0) b.x0 else b.x1, if (k and 2 == 0) b.y0 else b.y1, if (k and 4 == 0) b.z0 else b.z1, spot)) return null
            x0 = minOf(x0, spot[0]); x1 = maxOf(x1, spot[0]); y0 = minOf(y0, spot[1]); y1 = maxOf(y1, spot[1])
        }
        return Rect(x0 * width, y0 * height, x1 * width, y1 * height)
    }

    fun point(x: Float, y: Float, z: Float): Offset? {
        if (width <= 0f || !projection.place(x, y, z, spot)) return null
        val crop = if (show == Show.PICTURE) (width - height).coerceAtLeast(0f) * PictureStand.VERTICAL_BIAS / 2f else 0f
        return Offset(spot[0] * width, spot[1] * height - crop)
    }
    fun point(p: FloatArray): Offset? = point(p[0], p[1], p[2])

    companion object {
        private const val RAD = .017453292f
        private const val ENTRANCE = 3.6f
        /** About as many pixels as a mid-range phone fills 60 times a second with smoothed edges. */
        private const val PIXELS = 1_650_000f
        /** Share of the resolution at each quality step. */
        private val SHARPNESS = floatArrayOf(1f, .86f, .74f, .64f)
        private val PICTURE = PictureStand(Stations.HELM)
        private val HELM_POSE = Stations.HELM.pose(Screen(.45f), Pose())
        private val AMBER = floatArrayOf(1f, 1f, 1f)
        private val RED = floatArrayOf(1.9f, .42f, .25f)
        private val BLUE = floatArrayOf(.45f, 1.05f, 3.4f)
    }
}
