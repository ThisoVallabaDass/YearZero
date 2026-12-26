package com.yearzero.app.feature.nila.cabin

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import android.view.View
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import com.yearzero.app.core.time.Times
import com.yearzero.app.core.ui.cabin.ShipTilt
import com.yearzero.app.core.ui.scene.CameraRig
import com.yearzero.app.core.ui.scene.DeckSound
import com.yearzero.app.core.ui.scene.Pose
import com.yearzero.app.core.ui.scene.Projection
import com.yearzero.app.core.ui.scene.SceneSurface
import com.yearzero.app.core.ui.scene.Screen
import com.yearzero.app.core.ui.scene.Station
import com.yearzero.app.feature.deck.captain.Bounds
import com.yearzero.app.feature.deck.captain.DeckMemory
import com.yearzero.app.feature.deck.captain.Follow
import com.yearzero.app.feature.deck.captain.Ink
import com.yearzero.app.feature.deck.captain.PictureStand
import com.yearzero.app.feature.deck.captain.Swing
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.exp
import kotlin.math.sqrt
import kotlin.math.tan

/** The pages of the journal, each behind a leather bookmark. */
enum class JournalPage(val title: String) { TODAY("Today"), PAST("Past days") }

/**
 * The Captain's Cabin as the app sees it: where the camera stands, what is open, what glows. It works
 * like the Captain's Deck's stage and draws with the same engine, but its 3D room exists only while
 * Nila's tab is open: [close] lets go of everything it loaded. All of it belongs to the main thread.
 */
@Stable
class CabinStage(context: Context) {
    /** CLOSED: nobody is here. OPENING: the room is still loading behind a picture. PICTURE: there is no 3D room. */
    enum class Show { CLOSED, OPENING, LIVE, PICTURE }
    /** How we come in: straight to our place, through the open door from the deck, or from outside the closed door. */
    enum class Way { PRESENT, OUTSIDE }

    private val app = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private val memory = DeckMemory(app, "cabin_scene")

    var show by mutableStateOf(Show.CLOSED)
        private set
    /** Why there is no 3D room although it was asked for; null when all is well. */
    var trouble by mutableStateOf<String?>(null)
        private set
    /** The object we have stepped up to. */
    var focus by mutableStateOf<CabinObject?>(null)
        private set
    var settings by mutableStateOf(false)
        private set
    var page by mutableStateOf(JournalPage.TODAY)
        private set
    /** On the way in. A touch ends it. */
    var arriving by mutableStateOf(false)
        private set
    var astray by mutableStateOf(false)
        private set
    /** True once the room has been drawn since it was last hidden. */
    var fresh by mutableStateOf(false)
        private set
    var way by mutableStateOf(Way.PRESENT)
        private set
    /** Goes up whenever the view changes; everything laid out over the scene reads it. */
    var view by mutableIntStateOf(0)
        private set
    /** Sound may start only after a touch. */
    var touched by mutableStateOf(false)
        private set
    var newcomer by mutableStateOf(!memory.welcomed)
        private set
    var width by mutableFloatStateOf(0f)
        private set
    var height by mutableFloatStateOf(0f)
        private set

    var onSound: (DeckSound) -> Unit = {}

    /** Nothing is open and nobody is under way: the whole room can be used. */
    val quiet: Boolean get() = focus == null && !settings && !arriving

    private var wantsScene = true
    private var still = false
    private var shareOfPage = 1f                            // share of the height above the app's bottom bar
    private var free = 1f
    private var across = 1f

    private val rig = CameraRig(CabinStations.HOME)
    private val projection = Projection()
    private val frame = CabinFrame()
    private val box = CabinFrameBox()
    private var renderer: CabinRenderer? = null
    private var surface: SceneSurface? = null
    private val written = arrayOfNulls<Bitmap>(Ink.entries.size)

    private val door = Swing(1.05f); private val cover = Swing(.95f); private val leaf0 = Swing(.75f); private val leaf1 = Swing(.75f)
    private val lid = Swing(.85f); private val drawer = Swing(.7f); private val tome = Swing(.6f)
    private val swings = listOf(door, cover, leaf0, leaf1, lid, drawer, tome)
    private val gleam = Follow(0f, 12f); private val exposure = Follow(1f, 2.4f); private val calm = Follow(1f, 2.2f); private val beams = Follow(1f, 4f)
    private var turning = 0f                                // of the globe, degrees a second
    private var marked: CabinObject? = null
    private var leanX = 0f; private var leanY = 0f
    private var touching = false

    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var dirty = true
    private var visible = false
    private var shownAt = 0L
    private var last = 0L
    private var asked = 0L
    private var late = 0; private var judged = 0; private var settling = 0f
    private var step = 0
    private var full = 1f
    private var clock = 0f
    private var saving = false

    // ------------------------------------------------------------------------------------- set-up

    /** [scene]: draw the 3D room if this phone can. [reduced]: no rocking, no camera flights. */
    fun configure(scene: Boolean, reduced: Boolean, hour: Float) {
        if (still != reduced) { still = reduced; calm.target = if (reduced) 0f else 1f; if (reduced) { calm.value = 0f; turning = 0f } }
        if (still && arriving) skipEntrance()
        frame.hour = hour
        if (show == Show.CLOSED || scene != wantsScene) {
            wantsScene = scene
            leave()
            open()
        }
        change()
    }

    private fun open() {
        trouble = null
        when {
            !wantsScene -> toPicture(null)
            !SceneSurface.supported(app) -> toPicture("This phone's graphics chip is too old for the 3D cabin.")
            memory.tripped -> toPicture("The 3D cabin did not start twice in a row, so its picture is shown.")
            else -> {
                fresh = false
                if (show == Show.CLOSED) {
                    val first = memory.firstToday(LocalDate.now())
                    if (still) way = Way.PRESENT else if (way == Way.PRESENT && first) way = Way.OUTSIDE
                } else way = Way.PRESENT
                arriving = way != Way.PRESENT
                show = Show.OPENING
                when (way) {
                    Way.OUTSIDE -> { door.jump(false); rig.jumpTo(CabinStations.OUTSIDE) }
                    Way.PRESENT -> { door.jump(false); stand() }
                }
                if (arriving) { exposure.value = DIM; exposure.target = DIM }
            }
        }
    }

    /** Another go at the 3D room after [trouble]. */
    fun retry() { memory.fine(); step = 0; leave(); open(); change() }

    /** Nobody is in the cabin any more. The host has taken the surface down, and all textures and meshes with it. */
    fun close() {
        if (show == Show.CLOSED) return
        visible(false)
        leave()
        swings.forEach { it.jump(false) }
        renderer = null; surface = null
        arriving = false; fresh = false; trouble = null
        exposure.value = 1f; way = Way.PRESENT; page = JournalPage.TODAY
        show = Show.CLOSED
        stand()
    }

    private fun toPicture(why: String?) {
        trouble = why
        show = Show.PICTURE
        fresh = true
        surface = null; renderer = null
        leave(); arriving = false; way = Way.PRESENT
        stand()
    }

    private fun stand() { rig.goTo(middle, 0f); change() }
    private val middle: Station get() = if (show == Show.PICTURE) PICTURE else CabinStations.HOME

    /** The view for the drawing; Compose calls this when it needs one. */
    fun surface(context: Context): SceneSurface {
        memory.starting()
        lateinit var own: CabinRenderer
        // A renderer that has been replaced in the meantime has nothing to report any more.
        own = CabinRenderer(app.assets, box, onFirstFrame = { main.post { if (renderer === own) onReady() } }, onFailed = { why -> main.post { if (renderer === own) onFailed(why) } })
        renderer = own
        shownAt = 0L; asked = 0L
        for ((i, b) in written.withIndex()) if (b != null) own.write(Ink.entries[i], b)
        publish()
        return SceneSurface(context, own).also { surface = it; quality(); if (!visible) { it.run(false); it.visibility = View.INVISIBLE } }
    }

    fun surfaceGone() { surface = null; if (show == Show.LIVE) { show = Show.OPENING; fresh = false } }

    private fun onReady() {
        memory.fine()
        settling = 1.5f
        if (show != Show.OPENING) return
        fresh = true
        show = Show.LIVE
        if (arriving) {
            door.open = true
            exposure.target = 1f
            if (way == Way.OUTSIDE) onSound(DeckSound.DOOR)
            rig.goTo(CabinStations.HOME, if (way == Way.OUTSIDE) 3.3f else 1.7f)
        }
        Log.d(TAG, report())
        change()
    }

    private fun onFailed(why: String) {
        memory.fine()
        if (show == Show.OPENING || show == Show.LIVE) {
            Log.w(TAG, "Using the still cabin: $why")
            toPicture("3D is unavailable on this display.")
        }
    }

    fun loadTimeout() { if (show == Show.OPENING) onFailed("loading timed out") }

    fun resize(w: Float, h: Float) {
        if (w <= 0f || h <= 0f || (w == width && h == height)) return
        width = w; height = h
        full = sqrt(PIXELS / (w * h)).coerceIn(.5f, 1f)
        quality()
        fit()
    }

    /** The app's bottom bar covers what lies below [share] of the height. */
    fun pageEnds(share: Float) { if (abs(shareOfPage - share) > .004f) { val same = free == shareOfPage; shareOfPage = share; if (same) { free = share; fit() } } }

    /** Panels cover the lower part ([free] of the height stays) or the right part ([across] of the width stays). */
    fun leaveFree(free: Float, across: Float) {
        if (abs(this.free - free) < .004f && abs(this.across - across) < .004f) return
        this.free = free; this.across = across
        fit()
    }

    private fun screen() = Screen(if (width > 0f) width / height else .45f, free.coerceIn(.32f, 1f), across.coerceIn(.4f, 1f))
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
        if (next) {
            saving = app.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
            shownAt = renderer?.drawn ?: 0L; asked = shownAt; settling = 1f
            s?.visibility = View.VISIBLE; s?.run(true)
        } else {
            memory.fine(); s?.run(false); s?.visibility = View.INVISIBLE
            if (show == Show.LIVE) { fresh = false; if (arriving) skipEntrance() }
        }
        change()
    }

    private fun change() { dirty = true; wake.trySend(Unit) }

    private val restless: Boolean
        get() = dirty || touching || rig.restless || turning != 0f || swings.any { it.restless } || gleam.restless || exposure.restless || calm.restless || beams.restless || (show == Show.LIVE && !fresh)

    /** Runs as long as it is not cancelled: 60 pictures a second while something moves, 30 for the sea alone, none when all is still. */
    suspend fun run(tilt: ShipTilt) {
        last = 0L
        while (true) {
            val draws = visible && (show == Show.LIVE || show == Show.OPENING)
            val tilted = !still && draws && (abs(tilt.x - seenTiltX) > .01f || abs(tilt.y - seenTiltY) > .01f)
            if (!visible || (!restless && !tilted && (still || !draws))) { last = 0L; wake.receive(); continue }
            val lively = (restless || tilted) && step < 3 && !saving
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

    private fun advance(dt: Float, tiltX: Float, tiltY: Float) {
        dirty = false
        seenTiltX = tiltX; seenTiltY = tiltY
        swings.forEach { it.step(dt) }
        gleam.step(dt); exposure.step(dt); calm.step(dt); beams.step(dt)
        // The first leaf follows the cover over, so that the day lies open on both pages.
        if (focus == CabinObject.JOURNAL && !leaf0.open && cover.value > .5f) leaf0.open = true
        if (turning != 0f) { frame.spin = (frame.spin + turning * dt) % 360f; turning *= exp(-1.1f * dt); if (abs(turning) < 2f) turning = 0f }
        val live = show == Show.LIVE || show == Show.OPENING
        if (!still && live) frame.time += dt
        clock -= dt
        if (clock <= 0f) { clock = 5f; frame.minute = Times.minuteOfDay(System.currentTimeMillis()) }
        val p = rig.update(dt, (tiltX + leanX).coerceIn(-1f, 1f), (tiltY + leanY).coerceIn(-1f, 1f), if (still || !live) 0f else 1f)
        if (arriving && show == Show.LIVE && (!rig.moving || rig.progress > .93f)) { arriving = false; door.open = false }
        if (astray != rig.away) astray = rig.away
        if (show == Show.LIVE && !fresh && (renderer?.drawn ?: 0L) > shownAt) fresh = true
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
        f.door = door.value; f.cover = cover.value; f.leaf0 = leaf0.value; f.leaf1 = leaf1.value
        f.lid = lid.value; f.drawer = drawer.value; f.tome = tome.value
        f.gleam = gleam.value; f.exposure = exposure.value; f.beams = beams.value
        f.fine = step < 2
        box.put(f)
        surface?.let { asked++; it.requestRender() }
    }

    /** Gives up a little sharpness, then the small extras, when drawing does not keep up. */
    private fun judge(dt: Float) {
        val drawn = renderer?.drawn ?: return
        if (settling > 0f) { settling -= dt; asked = drawn; judged = 0; late = 0; return }
        judged++
        if (asked - drawn > 1) { late++; asked = drawn + 1 }
        if (judged < 90) return
        if (late > 62 && step == SHARPNESS.lastIndex) toPicture("The phone could not keep up with the 3D view.")
        else if (late > 38 && step < SHARPNESS.size - 1) { step++; settling = 1f; quality(); Log.d(TAG, report()) }
        judged = 0; late = 0
    }

    private fun quality() { surface?.resolution(full * SHARPNESS[step]) }

    fun report(): String = "show=$show step=$step sharpness=${full * SHARPNESS[step]} drawn=${renderer?.drawn ?: 0}"

    // ------------------------------------------------------------------------------------- moving about

    private fun travel(to: Station, seconds: Float? = null) {
        if (show == Show.PICTURE) { change(); return }
        if (still) rig.goTo(to, 0f) else {
            to.pose(screen(), scratch)
            rig.goTo(to, seconds ?: CameraRig.travelTime(rig.pose, scratch))
        }
        change()
    }
    private val scratch = Pose()

    private fun Swing.go(next: Boolean) { if (still || show == Show.PICTURE) jump(next) else open = next }

    /** Steps up to [o], which opens, turns or slides out. */
    fun visit(o: CabinObject) {
        leave()
        arriving = false
        focus = o
        beams.target = .12f
        mark(null)
        when (o) {
            CabinObject.JOURNAL -> { page = JournalPage.TODAY; cover.go(true); if (!cover.restless) leaf0.jump(true) }
            CabinObject.CHEST -> lid.go(true)
            CabinObject.DRAWER -> drawer.go(true)
            CabinObject.BOOKSHELF -> tome.go(true)
            CabinObject.GLOBE -> if (!still) turning = 190f
            CabinObject.DESK -> Unit
        }
        travel(o.station)
        onSound(o.sound)
    }

    /** Turns to another page of the journal: a leaf goes over, or comes back. */
    fun turnTo(next: JournalPage) {
        if (next == page) return
        // Both leaves carry the same writing, so one leaf is enough to turn on, and back, any number of times.
        val onward = next > page
        page = next
        leaf1.jump(!onward)
        leaf1.go(onward)
        onSound(DeckSound.PAPER)
        change()
    }

    fun openSettings() { leave(); settings = true; arriving = false; onSound(DeckSound.STEP); travel(middle) }

    /** From wherever we are, back to the middle of the room. */
    fun home() {
        when {
            arriving -> skipEntrance()
            focus != null || settings -> { if (focus == CabinObject.JOURNAL) onSound(DeckSound.PAPER); leave(); travel(middle) }
            else -> { if (still) stand() else rig.straighten(); change() }
        }
    }

    private fun leave() {
        focus = null; settings = false; beams.target = 1f; free = shareOfPage; across = 1f
        for (s in swings) if (s !== door) s.go(false)
        if (width > 0f) rig.fit(screen())
    }

    fun skipEntrance() {
        arriving = false
        door.jump(false)
        exposure.target = 1f; exposure.value = 1f
        stand()
    }

    // ------------------------------------------------------------------------------------- touch

    fun touch(down: Boolean) {
        touching = down
        if (down) touched = true
        if (down && arriving && show == Show.LIVE) skipEntrance()
        change()
    }

    /** The view follows the finger; at the globe the finger turns the globe. Pixels. */
    fun drag(dx: Float, dy: Float) {
        if (width <= 0f || show == Show.PICTURE) return
        if (focus == CabinObject.GLOBE) { frame.spin = (frame.spin + dx * .35f) % 360f; turning = 0f; spun = dx; change(); return }
        val t = tan(rig.pose.fov / 2f * RAD)
        rig.drag(dx / width * 2f * atan(t * width / height) / RAD, dy / height * rig.pose.fov)
        greeted()
        change()
    }
    private var spun = 0f

    fun release() {
        if (focus == CabinObject.GLOBE && !still && spun != 0f) turning = (spun * 18f).coerceIn(-420f, 420f)
        spun = 0f
        rig.release(0f)
        change()
    }

    fun pinch(factor: Float) { if (focus == null && show != Show.PICTURE) { rig.pinch(factor); change() } }

    /** A mouse pointer leans the view a little; -1..1 from the middle. */
    fun pointer(x: Float, y: Float) { if (still) return; leanX = x * .8f; leanY = -y * .6f; change() }

    fun mark(o: CabinObject?) {
        if (o == marked) return
        marked = o
        if (o != null) { o.bounds.lo.copyInto(frame.markLo); o.bounds.hi.copyInto(frame.markHi) }
        gleam.target = if (o == null) 0f else 1f
        change()
    }
    fun unmark(o: CabinObject) { if (marked == o) mark(null) }

    fun greeted() { if (newcomer) { newcomer = false; memory.welcomed = true } }

    // ------------------------------------------------------------------------------------- writing, and where things are

    fun write(on: Ink, bitmap: Bitmap) { written[on.ordinal] = bitmap; renderer?.write(on, bitmap); change() }

    private val spot = FloatArray(2)
    fun point(x: Float, y: Float, z: Float): Offset? {
        if (width <= 0f || !projection.place(x, y, z, spot)) return null
        val crop = if (show == Show.PICTURE) (width - height).coerceAtLeast(0f) * PictureStand.VERTICAL_BIAS / 2f else 0f
        return Offset(spot[0] * width, spot[1] * height - crop)
    }
    fun point(b: Bounds): Offset? = point(b.x, b.y, b.z)

    companion object {
        private const val TAG = "CaptainsCabin"
        private const val RAD = .017453292f
        /** How dark the room is before the door lets the light in. */
        private const val DIM = .12f
        private const val PIXELS = 1_650_000f
        private val SHARPNESS = floatArrayOf(1f, .86f, .74f, .64f)
        private val PICTURE = PictureStand(CabinStations.HOME, CabinStations.HOME_LENS)
    }
}
