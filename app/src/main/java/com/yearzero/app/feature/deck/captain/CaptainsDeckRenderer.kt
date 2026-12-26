package com.yearzero.app.feature.deck.captain

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.util.Log
import com.yearzero.app.core.ui.scene.DayLight
import com.yearzero.app.core.ui.scene.GlMesh
import com.yearzero.app.core.ui.scene.GlTexture
import com.yearzero.app.core.ui.scene.Glb
import com.yearzero.app.core.ui.scene.Ktx
import com.yearzero.app.core.ui.scene.Light
import com.yearzero.app.core.ui.scene.Mat4
import com.yearzero.app.core.ui.scene.Pose
import com.yearzero.app.core.ui.scene.Projection
import com.yearzero.app.core.ui.scene.SceneUnsupported
import com.yearzero.app.core.ui.scene.ShaderProgram
import com.yearzero.app.core.ui.scene.boxInView
import com.yearzero.app.core.ui.scene.glProblem
import com.yearzero.app.core.ui.scene.readAsset
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale
import java.util.concurrent.atomic.AtomicIntegerArray
import java.util.concurrent.atomic.AtomicReferenceArray
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** The deck at one instant. The main thread fills one in, the drawing thread takes a copy. */
class DeckFrame {
    val pose = Pose()
    var aspect = .45f
    /** Seconds of ship time. It stands still when animations are off. */
    var time = START_TIME
    var hour = 10.5f
    /** How strongly the ship rocks and things sway, 0..1. */
    var rocking = 1f
    var wheel = 0f
    /** 0 shut .. 1 open. */
    var cabinDoor = 0f
    var navigationDoor = 0f
    var hatch = 0f
    var lid = 0f
    /** Share of the cask that is filled. */
    var water = .5f
    /** Strength of the glow on the object being pointed at, and the box it stands in. */
    var gleam = 0f
    val markLo = FloatArray(3)
    val markHi = FloatArray(3)
    val portFlame = floatArrayOf(1f, 1f, 1f)
    val starboardFlame = floatArrayOf(1f, 1f, 1f)
    /** Opens the lens for places in the shade. */
    var exposure = 1f
    /** Small extras: loose rigging, dust in the light. Slow phones go without. */
    var fine = true

    fun set(o: DeckFrame) {
        pose.set(o.pose); aspect = o.aspect; time = o.time; hour = o.hour; rocking = o.rocking; wheel = o.wheel
        cabinDoor = o.cabinDoor; navigationDoor = o.navigationDoor; hatch = o.hatch; lid = o.lid; water = o.water; gleam = o.gleam
        o.markLo.copyInto(markLo); o.markHi.copyInto(markHi); o.portFlame.copyInto(portFlame); o.starboardFlame.copyInto(starboardFlame)
        exposure = o.exposure; fine = o.fine
    }

    companion object { const val START_TIME = 12.3f }
}

/** Hands frames from the main thread to the drawing thread. */
class FrameBox {
    private val held = DeckFrame()
    @Synchronized fun put(frame: DeckFrame) = held.set(frame)
    @Synchronized fun take(into: DeckFrame) = into.set(held)
}

/** Surfaces the app writes on, with their place on the picture sheet (in its 2048 pixels) and the size of the writing. */
enum class Ink(val x: Int, val y: Int, val w: Int, val h: Int, val width: Int, val height: Int, val shine: Float) {
    BOARD(0, 1280, 640, 160, 1024, 256, .62f),
    /** The signs on the board's two studs. */
    STUDS(640, 1280, 320, 160, 320, 160, .55f),
    CHART(0, 0, 1024, 768, 1024, 768, .10f),
    JOURNAL(1024, 0, 1024, 704, 1024, 704, .10f)
}

/**
 * Draws the Captain's Deck with OpenGL ES 3. Everything it needs lies in assets/deck, made by the
 * scripts in tools/cabin3d and tools/emblem. A phone that cannot draw it reports [onFailed] once and stays blank.
 */
class CaptainsDeckRenderer(
    private val assets: AssetManager,
    private val frames: FrameBox,
    private val onFirstFrame: () -> Unit,
    private val onFailed: (String) -> Unit
) : GLSurfaceView.Renderer {

    /** Counts finished frames, so the main thread can tell whether drawing keeps up. */
    @Volatile var drawn = 0L
        private set

    private class Part(val name: String, val kind: String, val at: FloatArray, val scale: Float, val lo: FloatArray, val hi: FloatArray, val mesh: GlMesh, val inks: List<Ink>) {
        /** Widens the bounds to everything the part can reach by turning, and a little for cloth in the wind. */
        fun turnsRoundItsHinge() {
            var r = 0f
            for (k in 0..7) { var d = 0f; for (c in 0..2) { val e = (if (k shr c and 1 == 0) lo[c] else hi[c]) - at[c]; d += e * e }; r = maxOf(r, d) }
            r = sqrt(r) + .1f + if (name == "sail" || name == "flags") 1f else 0f
            for (c in 0..2) { lo[c] = at[c] - r; hi[c] = at[c] + r }
        }
    }

    private val frame = DeckFrame()
    private val written = AtomicReferenceArray<Bitmap>(Ink.entries.size)
    private val fresh = AtomicIntegerArray(Ink.entries.size)
    private val inkTextures = arrayOfNulls<GlTexture>(Ink.entries.size)

    private var ready = false
    private var broken = false
    private var width = 1
    private var height = 1

    private lateinit var ship: ShaderProgram
    private lateinit var writing: ShaderProgram
    private lateinit var cloth: ShaderProgram
    private lateinit var banner: ShaderProgram
    private lateinit var sea: ShaderProgram
    private lateinit var sky: ShaderProgram
    private lateinit var sprite: ShaderProgram
    private lateinit var bird: ShaderProgram
    private lateinit var mote: ShaderProgram
    private lateinit var daylight: DayLight
    private var still = emptyList<Part>()
    private var glass = emptyList<Part>()
    private var parts = emptyMap<String, Part>()
    private var lights = emptyList<FloatArray>()
    private var cloudRects = emptyList<FloatArray>()
    private var isleRects = emptyList<FloatArray>()
    private lateinit var seaMesh: GlMesh
    private lateinit var quad: GlMesh
    private lateinit var bannerMesh: GlMesh
    private lateinit var motes: GlMesh
    private lateinit var nothing: GlMesh

    private val light = Light()
    private var litHour = Float.NaN
    private val projection = Projection()
    private val rocking = Rocking()
    private val outside = FloatArray(16); private val unproject = FloatArray(16)
    private val m0 = FloatArray(16); private val m1 = FloatArray(16); private val m2 = FloatArray(16); private val model = FloatArray(16); private val turn = FloatArray(9)
    private val v4 = FloatArray(4)
    private val discWorld = FloatArray(3); private val discShip = FloatArray(3); private val eyeWorld = FloatArray(3); private val rightWorld = FloatArray(3); private val upWorld = FloatArray(3)
    private val lamp = FloatArray(3)
    private val birdPlace = FloatArray(BIRDS.size * 4); private val birdBeat = FloatArray(BIRDS.size * 4)
    private var flicker = 1f

    /** Called from any thread. The bitmap belongs to the renderer from then on. */
    fun write(on: Ink, bitmap: Bitmap) { written.set(on.ordinal, bitmap); fresh.incrementAndGet(on.ordinal) }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        ready = false
        broken = false
        litHour = Float.NaN
        inkTextures.fill(null)
        try { load() } catch (e: Throwable) {
            broken = true
            Log.w(TAG, "the deck cannot be drawn", e)
            onFailed(e.message ?: e.javaClass.simpleName)
        }
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { width = w.coerceAtLeast(1); height = h.coerceAtLeast(1) }

    override fun onDrawFrame(gl: GL10?) {
        if (broken) { GLES30.glClearColor(.03f, .11f, .17f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        frames.take(frame)
        try {
            draw(frame)
        } catch (e: RuntimeException) {
            broken = true
            Log.w(TAG, "Deck frame failed", e)
            onFailed(e.javaClass.simpleName)
            return
        }
        drawn++
        if (!ready) {
            val problem = glProblem()
            if (problem != null) { broken = true; onFailed("graphics error $problem"); return }
            ready = true
            onFirstFrame()
        }
    }

    // ------------------------------------------------------------------------------------------ loading

    private fun load() {
        val version = GLES30.glGetString(GLES30.GL_VERSION).orEmpty()
        if (!version.contains("ES 3")) throw SceneUnsupported("OpenGL ES 3 is needed, this phone has $version")
        // CPU rasterisation cannot sustain the live water, lights and cloth on a mobile power budget.
        val driver = GLES30.glGetString(GLES30.GL_RENDERER).orEmpty()
        if (driver.contains("SwiftShader", ignoreCase = true) || driver.contains("llvmpipe", ignoreCase = true)) {
            throw SceneUnsupported("software rendering")
        }
        val size = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, size, 0)
        if (size[0] < 2048) throw SceneUnsupported("textures up to ${size[0]} only")

        val shared = text("common.glsl")
        fun program(name: String) = ShaderProgram(name, HEAD + shared + text("$name.vert"), HEAD + "#define FRAGMENT\n" + shared + text("$name.frag"))
        ship = program("ship"); writing = program("ink"); cloth = program("cloth"); banner = program("banner"); sea = program("sea")
        sky = program("sky"); sprite = program("sprite"); bird = program("bird"); mote = program("mote")
        for (p in listOf(ship, writing, cloth)) { p.use(); p.set("u_sheet", SHEET); p.set("u_sunMap", SUN_MAP); p.set("u_skyMap", SKY_MAP); p.set("u_matcap", MATCAP); p.set("u_ink", INK) }
        sea.use(); sea.set("u_water", WATER)

        daylight = DayLight.read(assets.open("$FOLDER/light.json").use { it.readBytes().decodeToString() })
        val rects = Json.parseToJsonElement(assets.open("$FOLDER/sprites.json").use { it.readBytes().decodeToString() }).jsonObject
        fun table(name: String) = rects.getValue(name).jsonArray.map { r -> r.jsonArray.map { it.jsonPrimitive.float }.toFloatArray() }
        cloudRects = table("clouds"); isleRects = table("isles")
        texture("sheet", repeatU = true, sharp = true).bind(SHEET)
        picture("crest", srgb = true, repeat = false).bind(CREST)
        for (p in listOf(cloth, banner)) { p.use(); p.set("u_crest", CREST) }
        texture("sun").bind(SUN_MAP)
        texture("sky").bind(SKY_MAP)
        texture("clouds").bind(CLOUDS_PICTURE)
        texture("isles").bind(ISLES_PICTURE)
        picture("matcap", srgb = true, repeat = false).bind(MATCAP)
        picture("water", srgb = false, repeat = true).bind(WATER)

        val glb = Glb.read(readAsset(assets, "$FOLDER/captains_deck.glb"))
        val all = glb.nodes.map { n -> Part(n.name, n.kind, n.at, n.scale, n.lo, n.hi, GlMesh.upload(glb, n, SLOTS), Ink.entries.filter { it.name.lowercase(Locale.ROOT) in n.pictures }) }
        parts = all.filter { it.name in MOVING }.onEach { it.turnsRoundItsHinge() }.associateBy { it.name }
        glass = all.filter { it.kind == "glass" }
        still = all.filter { it.name !in MOVING && it.kind != "glass" }
        lights = glb.lights
        for (name in MOVING) if (name !in parts) throw SceneUnsupported("the ship has no $name")

        seaMesh = rings()
        bannerMesh = weave()
        quad = GlMesh.upload(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f), 2)
        var seed = 7L
        motes = GlMesh.upload(FloatArray(MOTES * 4) { seed = seed * 16807 % 2147483647; seed / 2147483647f }, 4)
        nothing = GlMesh.empty()
        glProblem()?.let { throw SceneUnsupported("graphics error $it while loading") }
    }

    private fun text(name: String) = assets.open("$FOLDER/shaders/$name").use { it.readBytes().decodeToString() } + "\n"
    private fun texture(name: String, repeatU: Boolean = false, sharp: Boolean = false) = GlTexture.compressed(Ktx.read(readAsset(assets, "$FOLDER/$name.ktx")), repeatU, sharp)
    private fun picture(name: String, srgb: Boolean, repeat: Boolean): GlTexture {
        val options = BitmapFactory.Options().apply { inPremultiplied = false; inScaled = false }
        val bitmap = assets.open("$FOLDER/$name.png").use { BitmapFactory.decodeStream(it, null, options) } ?: throw SceneUnsupported("$name.png cannot be read")
        return GlTexture.picture(bitmap, srgb, repeat).also { bitmap.recycle() }
    }

    // ------------------------------------------------------------------------------------------ drawing

    private fun draw(f: DeckFrame) {
        val t = f.time
        if (f.hour != litHour) { daylight.at(f.hour, light); litHour = f.hour }
        projection.set(f.pose, f.aspect)
        // The ship rolls. Seen from on board, everything outside tips the other way.
        rocking.set(t, f.rocking)
        val rock = rocking.rock; val unrock = rocking.unrock
        Mat4.multiply(outside, projection.matrix, unrock)
        Mat4.invert(unproject, outside)
        flicker = .92f + .08f * sin(t * 7.3f) * sin(t * 4.1f + 1f)
        for (c in 0..2) lamp[c] = light.lamp[c] * flicker
        light.discDirection(discWorld)
        direction(discShip, unrock, discWorld, 0f); direction(eyeWorld, rock, projection.eye, 1f)
        direction(rightWorld, rock, projection.right, 0f); direction(upWorld, rock, projection.up, 0f)

        uploadInk()
        GLES30.glViewport(0, 0, width, height)
        GLES30.glDepthMask(true)
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST); GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_CULL_FACE); GLES30.glDisable(GLES30.GL_BLEND)

        drawShip(f, t); drawInk(f, t)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        drawCloth(f, t)
        drawBirds(f, t)
        drawSea(f, t)
        drawSky(f, t)
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glDepthMask(false)
        drawHorizon(f, t)
        drawGlass(f, t)
        drawGlows(f, t)
        if (f.fine && f.rocking > 0f) drawMotes(f, t)
        GLES30.glDepthMask(true); GLES30.glBindVertexArray(0)
        GLES30.glInvalidateFramebuffer(GLES30.GL_FRAMEBUFFER, 1, DEPTH, 0)      // nobody reads it again: saves memory traffic
    }

    private fun direction(out: FloatArray, m: FloatArray, v: FloatArray, w: Float) { Mat4.transform(v4, m, v[0], v[1], v[2], w); out[0] = v4[0]; out[1] = v4[1]; out[2] = v4[2] }

    /** What every shader shares. [world]: for things outside the ship. */
    private fun shared(p: ShaderProgram, f: DeckFrame, t: Float, world: Boolean) {
        p.use()
        p.setMatrix("u_viewProj", if (world) outside else projection.matrix)
        p.set3("u_eye", if (world) eyeWorld else projection.eye)
        p.set3("u_right", if (world) rightWorld else projection.right)
        p.set3("u_up", if (world) upWorld else projection.up)
        p.set3("u_discDir", if (world) discWorld else discShip)
        p.set3("u_sunDir", BAKED_SUN)
        p.set3("u_sun", light.sun); p.set3("u_skyLight", light.sky); p.set3("u_ground", light.ground); p.set3("u_lamp", lamp)
        p.set3("u_haze", light.haze); p.set3("u_mid", light.mid); p.set3("u_zenith", light.zenith); p.set3("u_disc", light.disc)
        p.set("u_time", t)
        p.set("u_exposure", light.exposure * f.exposure)
        p.set("u_screen", 1f / width, 1f / height)
    }

    /** Puts [part] in its place, turned by [m] round its own hinge. */
    private fun place(p: ShaderProgram, part: Part, m: FloatArray?, tall: Float = 1f) {
        val s = part.scale
        if (m == null) { Mat4.identity(model); model[0] = s; model[5] = s * tall; model[10] = s; turn.fill(0f); turn[0] = 1f; turn[4] = 1f; turn[8] = 1f } else {
            for (c in 0..2) for (r in 0..2) { model[c * 4 + r] = m[c * 4 + r] * s; turn[c * 3 + r] = m[c * 4 + r] }
            model[3] = 0f; model[7] = 0f; model[11] = 0f; model[15] = 1f
        }
        model[12] = part.at[0]; model[13] = part.at[1]; model[14] = part.at[2]
        p.setMatrix("u_model", model); p.setTurn("u_turn", turn)
    }

    private fun drawPart(p: ShaderProgram, name: String, m: FloatArray?) {
        val part = parts.getValue(name)
        if (!boxInView(projection.matrix, part.lo, part.hi, v4)) return
        place(p, part, m); part.mesh.draw()
    }

    /** Things on hooks keep upright while the ship rolls, and swing a little of their own accord. */
    private fun sway(f: DeckFrame, t: Float, k: Float, degrees: Float): FloatArray {
        Mat4.rotation(m0, 0f, 0f, 1f, -rocking.roll * 1.6f + f.rocking * degrees * RAD * sin(t * 1.3f + k))
        Mat4.rotation(m1, 1f, 0f, 0f, -rocking.tip * 1.6f + f.rocking * degrees * .6f * RAD * sin(t * 1.1f + k * 2f))
        return Mat4.multiply(m2, m0, m1)
    }

    private fun drawShip(f: DeckFrame, t: Float) {
        val p = ship
        val glow = light.glow * flicker
        shared(p, f, t, false)
        p.set("u_glow", glow); p.set("u_alpha", 1f); p.set("u_wind", 0f, 0f, -.035f * f.rocking)
        p.set("u_flame", 1f, 1f, 1f)
        p.set("u_mark", 1.5f * f.gleam, 1.05f * f.gleam, .4f * f.gleam); p.set3("u_markLo", f.markLo); p.set3("u_markHi", f.markHi)

        drawPart(p, "wheel", Mat4.rotation(m2, 0f, 0f, 1f, f.wheel * RAD))
        drawPart(p, "plate", sway(f, t, 5f, .5f))
        drawPart(p, "bell", sway(f, t, 3f, .8f))
        drawPart(p, "compass", Mat4.rotation(m2, 0f, CARD_UP, CARD_AFT, (sin(t * .4f) * 5f + 8f) * RAD))
        drawPart(p, "door0", Mat4.rotation(m2, 0f, 1f, 0f, -100f * f.cabinDoor * RAD))
        drawPart(p, "door1", Mat4.rotation(m2, 0f, 1f, 0f, -100f * f.navigationDoor * RAD))
        drawPart(p, "hatch", Mat4.rotation(m2, 1f, 0f, 0f, -75f * f.hatch * RAD))
        drawPart(p, "lid", Mat4.rotation(m2, LID_X, 0f, LID_Z, 70f * f.lid * RAD))
        for (i in 0..1) {
            p.set3("u_flame", if (i == 0) f.portFlame else f.starboardFlame)
            drawPart(p, LANTERNS[i], sway(f, t, 48f + i, 1.4f))
        }
        p.set("u_flame", 1f, 1f, 1f)
        parts.getValue("water").let { p.set("u_glow", .9f); place(p, it, null, f.water.coerceIn(.02f, 1f)); it.mesh.draw() }

        // Rooms and the space below have lamps of their own, and are drawn only when you can look in.
        p.set("u_glow", 1.7f * flicker)
        if (f.lid > 0f) drawPart(p, "treasure", null)
        val warm = 2.1f * flicker / (light.exposure * f.exposure)
        p.set("u_lamp", warm, warm * .43f, warm * .107f)
        if (f.cabinDoor > 0f) drawPart(p, "room0", null)
        if (f.navigationDoor > 0f) drawPart(p, "room1", null)
        drawPart(p, "below", null)
        p.set3("u_lamp", lamp); p.set("u_glow", glow)

        for (part in still) if ((f.fine || part.kind != "fine") && boxInView(projection.matrix, part.lo, part.hi, v4)) { place(p, part, null); part.mesh.draw() }
    }

    private fun uploadInk() {
        for (ink in Ink.entries) {
            val i = ink.ordinal
            if (fresh.getAndSet(i, 0) == 0 && inkTextures[i] != null) continue
            val bitmap = written.get(i) ?: continue
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + INK)
            val texture = inkTextures[i]
            if (texture == null) inkTextures[i] = GlTexture.picture(bitmap) else texture.replace(bitmap)
        }
    }

    private fun drawInk(f: DeckFrame, t: Float) {
        if (inkTextures.all { it == null }) return
        val p = writing
        shared(p, f, t, false)
        p.set("u_wind", 0f, 0f, -.035f * f.rocking)
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA); GLES30.glDepthMask(false)
        for (ink in Ink.entries) {
            val texture = inkTextures[ink.ordinal] ?: continue
            texture.bind(INK)
            p.set("u_rect", (ink.x + 2f) / 2048f, (ink.y + 2f) / 2048f, (ink.w - 4f) / 2048f, (ink.h - 4f) / 2048f)
            p.set("u_bright", ink.shine)
            if (ink == Ink.BOARD || ink == Ink.STUDS) drawPart(p, "plate", sway(f, t, 5f, .5f))
            else for (part in still) if (ink in part.inks && boxInView(projection.matrix, part.lo, part.hi, v4)) { place(p, part, null); part.mesh.draw() }
        }
        GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDepthMask(true)
    }

    private fun drawCloth(f: DeckFrame, t: Float) {
        val p = cloth
        shared(p, f, t, false)
        p.set("u_push", 0f, 0f, -.55f); p.set("u_ripple", 1.7f, .9f, 2.2f, .055f)
        drawPart(p, "sail", null)
        p.set("u_push", .60f, 0f, .80f); p.set("u_ripple", 3.4f, .8f, 6.2f, .13f)
        drawPart(p, "flags", null)

        val board = parts.getValue("plate")
        shared(banner, f, t, false)
        sway(f, t, 5f, .5f).copyInto(model)
        for (c in 0..2) model[12 + c] = board.at[c]
        banner.setMatrix("u_model", model)
        banner.set("u_hang", 0f, -.475f, .012f, 0f)
        banner.set("u_span", .36f, .45f)
        banner.set("u_stir", f.rocking)
        bannerMesh.draw()
    }

    private fun drawBirds(f: DeckFrame, t: Float) {
        val gull = parts.getValue("gull")
        for ((i, b) in BIRDS.withIndex()) {
            val a = t * b[4] + b[5]
            val flap = (.5f + 1.1f * sin(t * .37f + b[5] * 2.3f)).coerceIn(0f, 1f)
            val o = i * 4
            birdPlace[o] = b[0] + cos(a) * b[2]; birdPlace[o + 1] = b[3] + .8f * sin(t * .31f + b[5]); birdPlace[o + 2] = b[1] + sin(a) * b[2]
            birdPlace[o + 3] = (if (b[4] > 0f) PI.toFloat() else 0f) + a
            birdBeat[o] = t * 8.2f + b[5] * 5f; birdBeat[o + 1] = .10f + .62f * flap; birdBeat[o + 2] = if (b[4] > 0f) -.34f else .34f; birdBeat[o + 3] = b[6]
        }
        shared(bird, f, t, true)
        bird.set("u_unit", gull.scale)
        bird.set4("u_place[0]", birdPlace, BIRDS.size); bird.set4("u_beat[0]", birdBeat, BIRDS.size)
        gull.mesh.drawMany(BIRDS.size)
    }

    private fun drawSea(f: DeckFrame, t: Float) {
        val p = sea
        shared(p, f, t, true)
        p.set("u_seaY", SEA_LEVEL); p.set("u_run", t * 2.6f); p.set("u_shade", light.shade)
        p.set3("u_deep", light.deep); p.set3("u_shallow", light.shallow); p.set3("u_crest", light.crest, .55f)
        for (c in 0..2) v4[c] = light.foam[c] * (.35f * light.sun[c] + .65f * light.sky[c] + .12f)
        p.set3("u_foam", v4)
        seaMesh.draw()
    }

    private fun drawSky(f: DeckFrame, t: Float) {
        shared(sky, f, t, true)
        sky.setMatrix("u_unproject", unproject)
        sky.set("u_stars", light.stars); sky.set("u_discSize", cos(light.discSize * RAD))
        nothing.arrays(GLES30.GL_TRIANGLES, 3)
    }

    private fun drawHorizon(f: DeckFrame, t: Float) {
        val p = sprite
        shared(p, f, t, true)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        p.set3("u_cloudLit", light.cloudLit); p.set3("u_cloudShade", light.cloudShade); p.set("u_rise", 0f, 1f, 0f)
        p.set("u_picture", CLOUDS_PICTURE); p.set("u_kind", 0)
        for ((i, c) in CLOUDS.withIndex()) {
            val drift = c[0] + t * .035f * (1f + (i % 3) * .3f) + 90f
            val azimuth = ((drift % 180f) + 180f) % 180f - 90f
            flat(p, azimuth, 2600f - i * 20f, c[2], cloudRects[c[3].toInt()], c[1], c[4], i % 2 == 1, cloud = true)
        }
        p.set("u_picture", ISLES_PICTURE); p.set("u_kind", 1)
        for ((i, c) in ISLES.withIndex()) flat(p, c[0], ISLE_DISTANCE - i * 10f, c[1], isleRects[c[2].toInt()], 0f, c[3], i % 2 == 1, cloud = false)
    }

    /** One picture standing at the horizon, [wide] degrees across. */
    private fun flat(p: ShaderProgram, azimuth: Float, far: Float, wide: Float, rect: FloatArray, height: Float, haze: Float, flip: Boolean, cloud: Boolean) {
        val a = azimuth * RAD
        val hw = far * tan(wide * RAD / 2f)
        val hh = hw * rect[4]
        p.set("u_color", haze, 0f, 0f, 1f)
        p.set("u_center", eyeWorld[0] + sin(a) * far, SEA_LEVEL + if (cloud) far * tan(height * RAD) else -far * ISLE_SINK, eyeWorld[2] - cos(a) * far)
        p.set("u_size", if (flip) -hw else hw, hh, hh, 0f)
        p.set("u_rect", rect[0], rect[1], rect[2], rect[3])
        p.set("u_side", cos(a), 0f, sin(a))
        quad.arrays(GLES30.GL_TRIANGLE_STRIP, 4)
    }

    private fun drawGlass(f: DeckFrame, t: Float) {
        val p = ship
        p.use()
        p.set("u_alpha", .20f); p.set("u_glow", light.glow * .22f)
        for (part in glass) if (boxInView(projection.matrix, part.lo, part.hi, v4)) { place(p, part, null); part.mesh.draw() }
        for (i in 0..1) { p.set3("u_flame", if (i == 0) f.portFlame else f.starboardFlame); drawPart(p, PANES[i], sway(f, t, 48f + i, 1.4f)) }
    }

    private fun drawGlows(f: DeckFrame, t: Float) {
        val p = sprite
        shared(p, f, t, false)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)
        p.set("u_kind", 2); p.set("u_rect", 0f, 0f, 1f, 1f)
        p.set3("u_side", projection.right); p.set3("u_rise", projection.up)
        val dim = min(1f, Mat4.length(light.lamp) * .55f)
        for ((i, l) in lights.withIndex()) {
            val open = when (i) { 0 -> f.cabinDoor; 1 -> f.navigationDoor; 4 -> f.hatch; else -> 1f }
            val hanging = i - (lights.size - 2)           // the last two are the lanterns beside the name board
            val flame = when (hanging) { 0 -> f.portFlame; 1 -> f.starboardFlame; else -> WHITE }
            if (hanging >= 0) {
                val part = parts.getValue(LANTERNS[hanging])
                val m = sway(f, t, 48f + hanging, 1.4f)
                Mat4.transform(v4, m, l[0] - part.at[0], l[1] - part.at[1], l[2] - part.at[2], 0f)
                p.set("u_center", v4[0] + part.at[0], v4[1] + part.at[1], v4[2] + part.at[2])
            } else p.set("u_center", l[0], l[1], l[2])
            // A lantern that wants to be noticed also shows by day.
            val alarm = if (flame[0] + flame[1] + flame[2] < 2.95f || flame[2] > 1.05f) .55f else 0f
            val strength = maxOf(dim, alarm, if (i <= 1 || i == 4) open else 0f) * open * flicker * .85f
            if (strength < .01f) continue
            p.set("u_size", .52f, .52f, 0f, 0f)
            p.set("u_color", flame[0], .62f * flame[1], .26f * flame[2], strength)
            quad.arrays(GLES30.GL_TRIANGLE_STRIP, 4)
        }
        val bright = min(1f, Mat4.length(light.disc))
        if (bright > .01f) {
            shared(p, f, t, true)
            p.set3("u_side", rightWorld); p.set3("u_rise", upWorld)
            p.set("u_center", eyeWorld[0] + discWorld[0] * 3000f, eyeWorld[1] + discWorld[1] * 3000f, eyeWorld[2] + discWorld[2] * 3000f)
            p.set("u_size", 900f, 900f, 0f, 0f)
            val k = 1f / Mat4.length(light.disc)
            p.set("u_color", light.disc[0] * k, light.disc[1] * k, light.disc[2] * k, .30f * bright)
            quad.arrays(GLES30.GL_TRIANGLE_STRIP, 4)
        }
    }

    private fun drawMotes(f: DeckFrame, t: Float) {
        val p = mote
        shared(p, f, t, false)
        val sun = Mat4.length(light.sun).coerceAtLeast(1e-4f)
        val day = min(1f, sun / 2.2f)
        p.set("u_box", 3.4f, 2.6f, 3.6f)
        p.set("u_middle", projection.eye[0] + projection.forward[0] * 1.9f, projection.eye[1] + projection.forward[1] * 1.9f + .1f, projection.eye[2] + projection.forward[2] * 1.9f)
        p.set("u_drift", .05f, .012f, -.09f)
        p.set("u_pixels", height / 2f / tan(f.pose.fov * RAD / 2f))
        p.set("u_color", 1f + (light.sun[0] / sun * 1.3f - 1f) * day, .62f + (light.sun[1] / sun * 1.3f - .62f) * day, .28f + (light.sun[2] / sun * 1.3f - .28f) * day, .34f)
        motes.arrays(GLES30.GL_POINTS, MOTES)
    }

    companion object {
        const val FOLDER = "deck"
        private const val TAG = "CaptainsDeck"
        private const val RAD = .017453292f
        private const val CREST = 8
        private const val MOTES = 90
        const val SEA_LEVEL = -4.3f

        private const val SHEET = 0; private const val SUN_MAP = 1; private const val SKY_MAP = 2; private const val MATCAP = 3
        private const val WATER = 4; private const val CLOUDS_PICTURE = 5; private const val ISLES_PICTURE = 6; private const val INK = 7

        private val HEAD = """#version 300 es
            precision highp float;
            precision highp int;
            precision highp sampler2DArray;
            uniform sampler2D u_sunMap;
            uniform sampler2D u_skyMap;
            #define BAKED(uv) vec3(texture(u_sunMap, uv).r, texture(u_skyMap, uv).rg)
        """.trimIndent() + "\n"

        val SLOTS = mapOf("POSITION" to 0, "NORMAL" to 1, "TEXCOORD_0" to 2, "TEXCOORD_1" to 3, "COLOR_0" to 4, "_PARAM" to 5, "_LIGHT" to 6)
        private val LANTERNS = arrayOf("lantern0", "lantern1")
        private val PANES = arrayOf("pane0", "pane1")
        /** Pieces of the model that are drawn one by one because they move or come and go; the rest stands still. */
        val MOVING = setOf("wheel", "plate", "bell", "compass", "door0", "door1", "hatch", "lid", "treasure", "room0", "room1", "below", "water", "sail", "flags", "gull") + LANTERNS + PANES
        private val DEPTH = intArrayOf(0x1801)                      // GL_DEPTH of the window's own framebuffer
        private val WHITE = floatArrayOf(1f, 1f, 1f)
        /** Where the baked daylight came from. */
        private val BAKED_SUN = Light.direction(FloatArray(3), 42f, 40f)
        /** The compass card is tilted toward the helm; the chest stands turned. */
        private val CARD_UP = cos(24f * RAD); private val CARD_AFT = sin(24f * RAD)
        private val LID_X = cos(-36f * RAD); private val LID_Z = sin(-36f * RAD)

        /** Clouds: degrees from the bow, height, width, picture, haze. They drift slowly round. */
        private val CLOUDS = arrayOf(
            floatArrayOf(-9f, 1f, 20f, 0f, .10f), floatArrayOf(10f, .6f, 17f, 1f, .12f), floatArrayOf(27f, 1.4f, 26f, 2f, .05f), floatArrayOf(-31f, 1.2f, 28f, 1f, .06f),
            floatArrayOf(47f, .8f, 22f, 3f, .10f), floatArrayOf(-52f, 1f, 26f, 2f, .08f), floatArrayOf(-4f, 9.5f, 15f, 4f, .02f), floatArrayOf(17f, 12f, 18f, 5f, 0f),
            floatArrayOf(-22f, 14f, 20f, 4f, 0f), floatArrayOf(38f, 15f, 22f, 5f, 0f), floatArrayOf(-43f, 13f, 18f, 3f, .02f), floatArrayOf(66f, 2f, 30f, 0f, .08f), floatArrayOf(-72f, 2f, 32f, 0f, .08f)
        )

        /** Islands: degrees from the bow, width, picture, haze. */
        private val ISLES = arrayOf(
            floatArrayOf(7.2f, 7.6f, 0f, .30f), floatArrayOf(-8.4f, 6.4f, 1f, .38f), floatArrayOf(27f, 12.5f, 2f, .16f), floatArrayOf(-34f, 13f, 0f, .20f), floatArrayOf(52f, 9f, 1f, .30f)
        )
        /** The sea: rings round the ship, close together near it and far apart at the horizon. */
        fun rings(): GlMesh {
            val around = 144; val out = 80
            val v = FloatArray((around + 1) * (out + 1) * 2)
            var i = 0
            for (r in 0..out) for (a in 0..around) { v[i++] = ((a.toFloat() / around - .5f) * 2f * PI).toFloat(); v[i++] = r.toFloat() / out }
            val index = ShortArray(around * out * 6)
            i = 0
            for (r in 0 until out) for (a in 0 until around) {
                val p = r * (around + 1) + a; val q = p + around + 1
                index[i++] = p.toShort(); index[i++] = q.toShort(); index[i++] = (p + 1).toShort()
                index[i++] = (p + 1).toShort(); index[i++] = q.toShort(); index[i++] = (q + 1).toShort()
            }
            return GlMesh.upload(v, 2, index)
        }

        /** The cloth of the banner: a small grid, so that it can wave. */
        private fun weave(): GlMesh {
            val across = 6; val down = 12
            val v = FloatArray((across + 1) * (down + 1) * 2)
            var i = 0
            for (r in 0..down) for (c in 0..across) { v[i++] = c.toFloat() / across; v[i++] = r.toFloat() / down }
            val index = ShortArray(across * down * 6)
            i = 0
            for (r in 0 until down) for (c in 0 until across) {
                val p = r * (across + 1) + c; val q = p + across + 1
                for (k in intArrayOf(p, q, p + 1, p + 1, q, q + 1)) index[i++] = k.toShort()
            }
            return GlMesh.upload(v, 2, index)
        }

        private const val ISLE_DISTANCE = 1500f
        private const val ISLE_SINK = .0045f

        /** Gulls: centre of the circle x and z, its radius, height, turning speed, start, size. */
        private val BIRDS = arrayOf(
            floatArrayOf(-6f, -27f, 9f, 3.4f, .30f, 0f, .72f), floatArrayOf(7f, -24f, 8f, 4.3f, -.33f, 2.1f, .70f), floatArrayOf(0f, -52f, 17f, 6.4f, .19f, 4f, .80f),
            floatArrayOf(-19f, -20f, 10f, 5.5f, -.27f, 1.2f, .72f), floatArrayOf(20f, -17f, 10f, 5f, .28f, 5.1f, .72f), floatArrayOf(2f, -36f, 13f, 8.5f, -.24f, 3.3f, .76f)
        )
    }
}
