package com.yearzero.app.feature.nila.cabin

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
import com.yearzero.app.feature.deck.captain.CaptainsDeckRenderer
import com.yearzero.app.feature.deck.captain.Ink
import com.yearzero.app.feature.deck.captain.Rocking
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

/** The cabin at one instant. The main thread fills one in, the drawing thread takes a copy. */
class CabinFrame {
    val pose = Pose()
    var aspect = .45f
    var time = START_TIME
    /** The hour whose light is shown, and the real time for the clock on the wall, in minutes of the day. */
    var hour = 10.5f
    var minute = 630
    var rocking = 1f
    /** 0 shut .. 1 open, or 0 lying to the right .. 1 turned over to the left for the leaves of the journal. */
    var door = 0f
    var cover = 0f
    var leaf0 = 0f
    var leaf1 = 0f
    var lid = 0f
    var drawer = 0f
    var tome = 0f
    /** Degrees the globe has turned. */
    var spin = 40f
    var gleam = 0f
    val markLo = FloatArray(3)
    val markHi = FloatArray(3)
    var exposure = 1f
    /** How strongly the shafts of light show; close to something they would only veil it. */
    var beams = 1f
    var fine = true

    fun set(o: CabinFrame) {
        pose.set(o.pose); aspect = o.aspect; time = o.time; hour = o.hour; minute = o.minute; rocking = o.rocking
        door = o.door; cover = o.cover; leaf0 = o.leaf0; leaf1 = o.leaf1; lid = o.lid; drawer = o.drawer; tome = o.tome; spin = o.spin
        gleam = o.gleam; o.markLo.copyInto(markLo); o.markHi.copyInto(markHi); exposure = o.exposure; beams = o.beams; fine = o.fine
    }

    companion object { const val START_TIME = 12.3f }
}

/** Hands frames from the main thread to the drawing thread. */
class CabinFrameBox {
    private val held = CabinFrame()
    @Synchronized fun put(frame: CabinFrame) = held.set(frame)
    @Synchronized fun take(into: CabinFrame) = into.set(held)
}

/**
 * Draws the Captain's Cabin with OpenGL ES 3. It uses the Captain's Deck's shaders, sea, sky,
 * islands and trim sheet (assets/deck), so both are plainly one ship; the room itself and its baked
 * light lie in assets/cabin. Two suns are baked: a high one for the day and a low one for evening
 * and moonlight, blended by the hour.
 */
class CabinRenderer(
    private val assets: AssetManager,
    private val frames: CabinFrameBox,
    private val onFirstFrame: () -> Unit,
    private val onFailed: (String) -> Unit
) : GLSurfaceView.Renderer {
    @Volatile var drawn = 0L
        private set

    private class Part(val name: String, val kind: String, val at: FloatArray, val scale: Float, val lo: FloatArray, val hi: FloatArray, val mesh: GlMesh, val inks: List<Ink>) {
        /** Widens the bounds to everything the part can reach by turning or sliding. */
        fun reaches() {
            var r = 0f
            for (k in 0..7) { var d = 0f; for (c in 0..2) { val e = (if (k shr c and 1 == 0) lo[c] else hi[c]) - at[c]; d += e * e }; r = maxOf(r, d) }
            r = sqrt(r) + if (name == "drawer") .45f else .15f
            for (c in 0..2) { lo[c] = at[c] - r; hi[c] = at[c] + r }
        }
    }

    private val frame = CabinFrame()
    private val written = AtomicReferenceArray<Bitmap>(Ink.entries.size)
    private val fresh = AtomicIntegerArray(Ink.entries.size)
    private val inkTextures = arrayOfNulls<GlTexture>(Ink.entries.size)
    private var ready = false
    private var broken = false
    private var width = 1
    private var height = 1

    private lateinit var room: ShaderProgram
    private lateinit var writing: ShaderProgram
    private lateinit var cloth: ShaderProgram
    private lateinit var sea: ShaderProgram
    private lateinit var sky: ShaderProgram
    private lateinit var sprite: ShaderProgram
    private lateinit var mote: ShaderProgram
    private lateinit var shaft: ShaderProgram
    private lateinit var daylight: DayLight
    private var still = emptyList<Part>()
    private var glass = emptyList<Part>()
    private var parts = emptyMap<String, Part>()
    private var lights = emptyList<FloatArray>()
    private var cloudRects = emptyList<FloatArray>()
    private var isleRects = emptyList<FloatArray>()
    private lateinit var seaMesh: GlMesh
    private lateinit var quad: GlMesh
    private lateinit var motes: GlMesh
    private lateinit var shafts: GlMesh
    private lateinit var nothing: GlMesh

    private val light = Light()
    private var litHour = Float.NaN
    private var low = 0f
    private val sunDir = FloatArray(3)
    private val projection = Projection()
    private val rocking = Rocking()
    private val outside = FloatArray(16); private val unproject = FloatArray(16)
    private val m0 = FloatArray(16); private val m1 = FloatArray(16); private val m2 = FloatArray(16); private val model = FloatArray(16); private val turn = FloatArray(9)
    private val v4 = FloatArray(4)
    private val discWorld = FloatArray(3); private val discShip = FloatArray(3); private val eyeWorld = FloatArray(3); private val rightWorld = FloatArray(3); private val upWorld = FloatArray(3)
    private val lamp = FloatArray(3)
    private var flicker = 1f

    /** Called from any thread. The bitmap belongs to the renderer from then on. */
    fun write(on: Ink, bitmap: Bitmap) { written.set(on.ordinal, bitmap); fresh.incrementAndGet(on.ordinal) }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        ready = false; broken = false; litHour = Float.NaN
        inkTextures.fill(null)
        try { load() } catch (e: Throwable) {
            broken = true
            Log.w(TAG, "the cabin cannot be drawn", e)
            onFailed(e.message ?: e.javaClass.simpleName)
        }
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { width = w.coerceAtLeast(1); height = h.coerceAtLeast(1) }

    override fun onDrawFrame(gl: GL10?) {
        if (broken) { GLES30.glClearColor(.03f, .11f, .17f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        frames.take(frame)
        try { draw(frame) } catch (e: RuntimeException) {
            broken = true
            Log.w(TAG, "Cabin frame failed", e)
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
        val driver = GLES30.glGetString(GLES30.GL_RENDERER).orEmpty()
        if (driver.contains("SwiftShader", ignoreCase = true) || driver.contains("llvmpipe", ignoreCase = true)) throw SceneUnsupported("software rendering")
        val size = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAX_TEXTURE_SIZE, size, 0)
        if (size[0] < 2048) throw SceneUnsupported("textures up to ${size[0]} only")

        val shared = text("$SHIP/shaders/common.glsl")
        fun program(name: String, from: String = SHIP) = ShaderProgram(name, HEAD + shared + text("$from/shaders/$name.vert"), HEAD + "#define FRAGMENT\n" + LOW + shared + text("$from/shaders/$name.frag"))
        room = program("ship"); writing = program("ink"); cloth = program("cloth"); sea = program("sea")
        sky = program("sky"); sprite = program("sprite"); mote = program("mote"); shaft = program("shaft", FOLDER)
        for (p in listOf(room, writing, cloth)) {
            p.use(); p.set("u_sheet", SHEET); p.set("u_sunMap", SUN_MAP); p.set("u_skyMap", SKY_MAP); p.set("u_duskMap", DUSK_MAP); p.set("u_matcap", MATCAP); p.set("u_ink", INK)
        }
        sea.use(); sea.set("u_water", WATER)

        daylight = DayLight.read(text("$FOLDER/light.json"))
        val rects = Json.parseToJsonElement(text("$SHIP/sprites.json")).jsonObject
        fun table(name: String) = rects.getValue(name).jsonArray.map { r -> r.jsonArray.map { it.jsonPrimitive.float }.toFloatArray() }
        cloudRects = table("clouds"); isleRects = table("isles")
        GlTexture.layers(Ktx.read(readAsset(assets, "$SHIP/sheet.ktx")), Ktx.read(readAsset(assets, "$FOLDER/pics.ktx")), repeatU = true, sharp = true).bind(SHEET)
        texture("$FOLDER/sun").bind(SUN_MAP)
        texture("$FOLDER/sky").bind(SKY_MAP)
        texture("$FOLDER/dusk").bind(DUSK_MAP)
        texture("$SHIP/clouds").bind(CLOUDS_PICTURE)
        texture("$SHIP/isles").bind(ISLES_PICTURE)
        picture("matcap", srgb = true, repeat = false).bind(MATCAP)
        picture("water", srgb = false, repeat = true).bind(WATER)

        val glb = Glb.read(readAsset(assets, "$FOLDER/captains_cabin.glb"))
        val all = glb.nodes.map { n -> Part(n.name, n.kind, n.at, n.scale, n.lo, n.hi, GlMesh.upload(glb, n, CaptainsDeckRenderer.SLOTS), Ink.entries.filter { it.name.lowercase(Locale.ROOT) in n.pictures }) }
        parts = all.filter { it.name in MOVING }.onEach { it.reaches() }.associateBy { it.name }
        for (name in MOVING) if (name !in parts) throw SceneUnsupported("the cabin has no $name")
        glass = all.filter { it.kind == "glass" }
        still = all.filter { it.name !in MOVING && it.kind != "glass" }
        lights = glb.lights

        seaMesh = CaptainsDeckRenderer.rings()
        quad = GlMesh.upload(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f), 2)
        var seed = 7L
        motes = GlMesh.upload(FloatArray(MOTES * 4) { seed = seed * 16807 % 2147483647; seed / 2147483647f }, 4)
        shafts = beams()
        nothing = GlMesh.empty()
        glProblem()?.let { throw SceneUnsupported("graphics error $it while loading") }
    }

    private fun text(path: String) = assets.open(path).use { it.readBytes().decodeToString() } + "\n"
    private fun texture(path: String) = GlTexture.compressed(Ktx.read(readAsset(assets, "$path.ktx")))
    private fun picture(name: String, srgb: Boolean, repeat: Boolean): GlTexture {
        val options = BitmapFactory.Options().apply { inPremultiplied = false; inScaled = false }
        val bitmap = assets.open("$SHIP/$name.png").use { BitmapFactory.decodeStream(it, null, options) } ?: throw SceneUnsupported("$name.png cannot be read")
        return GlTexture.picture(bitmap, srgb, repeat).also { bitmap.recycle() }
    }

    /** Five upright sheets of light behind every window; the shader slants them along the sun. */
    private fun beams(): GlMesh {
        val v = ArrayList<Float>()
        for ((middle, wide, top) in WINDOWS) for (i in 0 until 5) {
            val e = ((i + .5f) / 5f * 2f - 1f) * .86f
            val x = middle + e * wide / 2f
            val z = -(5.85f + .30f * (1f - (x / 1.3f) * (x / 1.3f)))
            for (k in intArrayOf(0, 1, 2, 2, 1, 3)) {
                val up = k and 1
                v += listOf(x, if (up == 0) .82f else top, z, (k shr 1).toFloat(), e, up.toFloat())
            }
        }
        return GlMesh.upload(v.toFloatArray(), intArrayOf(4, 2))
    }

    // ------------------------------------------------------------------------------------------ drawing

    private fun draw(f: CabinFrame) {
        val t = f.time
        if (f.hour != litHour) {
            daylight.at(f.hour, light); litHour = f.hour
            low = lowSun(f.hour)
            for (c in 0..2) sunDir[c] = HIGH_SUN[c] + (LOW_SUN[c] - HIGH_SUN[c]) * low
            val k = 1f / Mat4.length(sunDir); for (c in 0..2) sunDir[c] *= k
        }
        projection.set(f.pose, f.aspect)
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

        drawRoom(f, t)
        drawInk(f, t)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        val c = cloth
        shared(c, f, t, false)
        c.set("u_push", .05f * f.rocking, 0f, .50f * f.rocking); c.set("u_ripple", 2.6f, 1.1f, 1.7f, .10f)
        drawPart(c, "curtain", null)

        // Sea and sky lie behind everything, so they fill only what the windows leave open.
        drawSea(f, t)
        shared(sky, f, t, true)
        sky.setMatrix("u_unproject", unproject); sky.set("u_stars", light.stars); sky.set("u_discSize", cos(light.discSize * RAD))
        nothing.arrays(GLES30.GL_TRIANGLES, 3)
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glDepthMask(false)
        drawHorizon(f, t)
        drawGlass(f, t)
        drawGlows(f, t)
        drawShafts(f, t)
        if (f.fine && f.rocking > 0f) drawMotes(f, t)
        GLES30.glDepthMask(true); GLES30.glBindVertexArray(0)
        GLES30.glInvalidateFramebuffer(GLES30.GL_FRAMEBUFFER, 1, DEPTH, 0)
    }

    private fun direction(out: FloatArray, m: FloatArray, v: FloatArray, w: Float) { Mat4.transform(v4, m, v[0], v[1], v[2], w); out[0] = v4[0]; out[1] = v4[1]; out[2] = v4[2] }

    /** What every shader shares. [world]: for things outside the ship. */
    private fun shared(p: ShaderProgram, f: CabinFrame, t: Float, world: Boolean) {
        p.use()
        p.setMatrix("u_viewProj", if (world) outside else projection.matrix)
        p.set3("u_eye", if (world) eyeWorld else projection.eye)
        p.set3("u_right", if (world) rightWorld else projection.right)
        p.set3("u_up", if (world) upWorld else projection.up)
        p.set3("u_discDir", if (world) discWorld else discShip)
        p.set3("u_sunDir", sunDir); p.set("u_low", low); p.set("u_curl", 0f)
        p.set3("u_sun", light.sun); p.set3("u_skyLight", light.sky); p.set3("u_ground", light.ground); p.set3("u_lamp", lamp)
        p.set3("u_haze", light.haze); p.set3("u_mid", light.mid); p.set3("u_zenith", light.zenith); p.set3("u_disc", light.disc)
        p.set("u_time", t)
        p.set("u_exposure", light.exposure * f.exposure)
        p.set("u_screen", 1f / width, 1f / height)
    }

    /** Puts [part] in its place, turned by [m] round its own hinge and pushed by the rest. */
    private fun place(p: ShaderProgram, part: Part, m: FloatArray?, dx: Float = 0f, dz: Float = 0f) {
        val s = part.scale
        if (m == null) { Mat4.identity(model); model[0] = s; model[5] = s; model[10] = s; turn.fill(0f); turn[0] = 1f; turn[4] = 1f; turn[8] = 1f } else {
            for (c in 0..2) for (r in 0..2) { model[c * 4 + r] = m[c * 4 + r] * s; turn[c * 3 + r] = m[c * 4 + r] }
            model[3] = 0f; model[7] = 0f; model[11] = 0f; model[15] = 1f
        }
        model[12] = part.at[0] + dx; model[13] = part.at[1]; model[14] = part.at[2] + dz
        p.setMatrix("u_model", model); p.setTurn("u_turn", turn)
    }

    private fun drawPart(p: ShaderProgram, name: String, m: FloatArray?, dx: Float = 0f, dz: Float = 0f) {
        val part = parts.getValue(name)
        if (!boxInView(projection.matrix, part.lo, part.hi, v4)) return
        place(p, part, m, dx, dz); part.mesh.draw()
    }

    /** Things on hooks keep upright while the ship rolls, and swing a little of their own accord. */
    private fun sway(f: CabinFrame, t: Float, k: Float, degrees: Float): FloatArray {
        Mat4.rotation(m0, 0f, 0f, 1f, -rocking.roll * 1.6f + f.rocking * degrees * RAD * sin(t * 1.3f + k))
        Mat4.rotation(m1, 1f, 0f, 0f, -rocking.tip * 1.6f + f.rocking * degrees * .6f * RAD * sin(t * 1.1f + k * 2f))
        return Mat4.multiply(m2, m0, m1)
    }

    /** The journal's cover and leaves turn over its spine; [curl] bows a leaf on its way. */
    private fun drawLeaf(p: ShaderProgram, name: String, over: Float, degrees: Float) {
        p.set("u_curl", if (name == "cover") 0f else .22f * sin(PI.toFloat() * over))
        drawPart(p, name, Mat4.rotation(m2, 0f, 0f, 1f, over * degrees * RAD))
        p.set("u_curl", 0f)
    }

    private fun drawRoom(f: CabinFrame, t: Float) {
        val p = room
        val glow = light.glow * flicker
        shared(p, f, t, false)
        p.set("u_glow", glow); p.set("u_alpha", 1f); p.set("u_wind", 0f, 0f, 0f); p.set("u_flame", 1f, 1f, 1f)
        p.set("u_mark", 1.5f * f.gleam, 1.05f * f.gleam, .4f * f.gleam); p.set3("u_markLo", f.markLo); p.set3("u_markHi", f.markHi)

        // What stands nearest is drawn first, so it hides the rest cheaply.
        // Nila is drawn in Compose at the projected desk anchor.
        drawPart(p, "journal", null)
        drawLeaf(p, "cover", f.cover, 176f)
        if (f.cover > 0f) { drawLeaf(p, "leaf0", f.leaf0, 172f); drawLeaf(p, "leaf1", f.leaf1, 172f) }
        drawPart(p, "chart", null)
        drawPart(p, "drawer", null, dz = f.drawer * .34f)
        drawPart(p, "lid", Mat4.rotation(m2, CHEST_X, 0f, CHEST_Z, -104f * f.lid * RAD))
        if (f.lid > 0f) { p.set("u_glow", 1.7f * flicker); drawPart(p, "treasure", null); p.set("u_glow", glow) }
        drawPart(p, "globe", Mat4.rotation(m2, TILT_X, TILT_Y, 0f, f.spin * RAD))
        drawPart(p, "tome", null, dx = f.tome * .134f, dz = f.tome * .067f)
        drawPart(p, "telescope", null)
        for (i in 0..1) drawPart(p, LANTERNS[i], sway(f, t, 48f + i, 1.4f))
        drawPart(p, "flames", null)
        // The clock tells the real time.
        drawPart(p, "hour", Mat4.rotation(m2, WALL_X, 0f, WALL_Z, -(f.minute % 720) * .5f * RAD))
        drawPart(p, "minute", Mat4.rotation(m2, WALL_X, 0f, WALL_Z, -(f.minute % 60) * 6f * RAD))
        drawPart(p, "door", Mat4.rotation(m2, 0f, 1f, 0f, -100f * f.door * RAD))
        if (f.door > 0f) drawPart(p, "porch", null)
        for (part in still) if ((f.fine || part.kind != "fine") && boxInView(projection.matrix, part.lo, part.hi, v4)) { place(p, part, null); part.mesh.draw() }
    }

    private fun uploadInk() {
        for (ink in INKS) {
            val i = ink.ordinal
            if (fresh.getAndSet(i, 0) == 0 && inkTextures[i] != null) continue
            val bitmap = written.get(i) ?: continue
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + INK)
            val texture = inkTextures[i]
            if (texture == null) inkTextures[i] = GlTexture.picture(bitmap) else texture.replace(bitmap)
        }
    }

    private fun drawInk(f: CabinFrame, t: Float) {
        val p = writing
        shared(p, f, t, false)
        p.set("u_wind", 0f, 0f, 0f)
        GLES30.glEnable(GLES30.GL_BLEND); GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE_MINUS_SRC_ALPHA); GLES30.glDepthMask(false)
        for (ink in INKS) {
            val texture = inkTextures[ink.ordinal] ?: continue
            if (ink == Ink.JOURNAL && f.cover <= 0f) continue
            texture.bind(INK)
            p.set("u_rect", (ink.x + 2f) / 2048f, (ink.y + 2f) / 2048f, (ink.w - 4f) / 2048f, (ink.h - 4f) / 2048f)
            p.set("u_bright", ink.shine)
            if (ink == Ink.CHART) drawPart(p, "chart", null) else {
                drawPart(p, "journal", null)
                drawLeaf(p, "leaf0", f.leaf0, 172f); drawLeaf(p, "leaf1", f.leaf1, 172f)
            }
        }
        GLES30.glDisable(GLES30.GL_BLEND); GLES30.glDepthMask(true)
    }

    private fun drawSea(f: CabinFrame, t: Float) {
        val p = sea
        shared(p, f, t, true)
        p.set("u_seaY", SEA_LEVEL); p.set("u_run", -t * 2.6f); p.set("u_shade", 0f)      // we look back over the wake: the water runs away from us
        p.set3("u_deep", light.deep); p.set3("u_shallow", light.shallow); p.set3("u_crest", light.crest, .55f)
        for (c in 0..2) v4[c] = light.foam[c] * (.35f * light.sun[c] + .65f * light.sky[c] + .12f)
        p.set3("u_foam", v4)
        seaMesh.draw()
    }

    private fun drawHorizon(f: CabinFrame, t: Float) {
        val p = sprite
        shared(p, f, t, true)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        p.set3("u_cloudLit", light.cloudLit); p.set3("u_cloudShade", light.cloudShade); p.set("u_rise", 0f, 1f, 0f)
        p.set("u_picture", CLOUDS_PICTURE); p.set("u_kind", 0)
        for ((i, c) in CLOUDS.withIndex()) {
            val drift = c[0] + t * .012f * (1f + (i % 3) * .3f) + 90f
            flat(p, ((drift % 180f) + 180f) % 180f - 90f, 2600f - i * 20f, c[2], cloudRects[c[3].toInt()], c[1], c[4], i % 2 == 1, cloud = true)
        }
        p.set("u_picture", ISLES_PICTURE); p.set("u_kind", 1)
        for ((i, c) in ISLES.withIndex()) flat(p, c[0], 1500f - i * 10f, c[1], isleRects[c[2].toInt()], 0f, c[3], i % 2 == 1, cloud = false)
    }

    /** One picture standing at the horizon, [wide] degrees across. */
    private fun flat(p: ShaderProgram, azimuth: Float, far: Float, wide: Float, rect: FloatArray, up: Float, haze: Float, flip: Boolean, cloud: Boolean) {
        val a = azimuth * RAD
        val hw = far * tan(wide * RAD / 2f)
        val hh = hw * rect[4]
        p.set("u_color", haze, 0f, 0f, 1f)
        p.set("u_center", eyeWorld[0] + sin(a) * far, SEA_LEVEL + if (cloud) far * tan(up * RAD) else -far * .0045f, eyeWorld[2] - cos(a) * far)
        p.set("u_size", if (flip) -hw else hw, hh, hh, 0f)
        p.set("u_rect", rect[0], rect[1], rect[2], rect[3])
        p.set("u_side", cos(a), 0f, sin(a))
        quad.arrays(GLES30.GL_TRIANGLE_STRIP, 4)
    }

    private fun drawGlass(f: CabinFrame, t: Float) {
        val p = room
        p.use()
        p.set("u_alpha", .20f); p.set("u_glow", light.glow * .22f)
        for (part in glass) if (part.name != "nilaglass" && boxInView(projection.matrix, part.lo, part.hi, v4)) { place(p, part, null); part.mesh.draw() }
        for (i in 0..1) drawPart(p, PANES[i], sway(f, t, 48f + i, 1.4f))

    }

    private fun drawGlows(f: CabinFrame, t: Float) {
        val p = sprite
        shared(p, f, t, false)
        GLES30.glBlendFunc(GLES30.GL_ONE, GLES30.GL_ONE)
        p.set("u_kind", 2); p.set("u_rect", 0f, 0f, 1f, 1f)
        p.set3("u_side", projection.right); p.set3("u_rise", projection.up)
        val dim = min(1f, Mat4.length(light.lamp) * .75f) * flicker * min(1f, f.exposure)
        for ((i, l) in lights.withIndex()) {
            if (i < 2) {
                val part = parts.getValue(LANTERNS[i])
                Mat4.transform(v4, sway(f, t, 48f + i, 1.4f), l[0] - part.at[0], l[1] - part.at[1], l[2] - part.at[2], 0f)
                p.set("u_center", v4[0] + part.at[0], v4[1] + part.at[1], v4[2] + part.at[2])
            } else p.set("u_center", l[0], l[1], l[2])
            val size = if (i < 2) .50f else if (i == 2) .40f else .22f
            p.set("u_size", size, size, 0f, 0f)
            p.set("u_color", 1f, .62f, .26f, dim * .80f)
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

    private fun drawShafts(f: CabinFrame, t: Float) {
        val p = shaft
        val sun = Mat4.length(light.sun).coerceAtLeast(1e-4f)
        shared(p, f, t, false)
        p.set("u_reach", 4.6f)
        p.set("u_color", light.sun[0] / sun, light.sun[1] / sun, light.sun[2] / sun, .17f * min(1.2f, light.sun[0] * .3f + light.sun[1] * .5f + light.sun[2] * .2f) * min(1f, f.exposure) * f.beams)
        shafts.arrays(GLES30.GL_TRIANGLES, shafts.count)
    }

    private fun drawMotes(f: CabinFrame, t: Float) {
        val p = mote
        shared(p, f, t, false)
        val sun = Mat4.length(light.sun).coerceAtLeast(1e-4f)
        val day = min(1f, sun / 2.2f)
        p.set("u_box", 3.4f, 2.6f, 3.6f)
        p.set("u_middle", projection.eye[0] + projection.forward[0] * 1.9f, projection.eye[1] + projection.forward[1] * 1.9f + .1f, projection.eye[2] + projection.forward[2] * 1.9f)
        p.set("u_drift", .02f, .012f, .03f)
        p.set("u_pixels", height / 2f / tan(f.pose.fov * RAD / 2f))
        p.set("u_color", 1f + (light.sun[0] / sun * 1.3f - 1f) * day, .62f + (light.sun[1] / sun * 1.3f - .62f) * day, .28f + (light.sun[2] / sun * 1.3f - .28f) * day, .34f)
        motes.arrays(GLES30.GL_POINTS, MOTES)
    }

    companion object {
        const val FOLDER = "cabin"
        private const val SHIP = CaptainsDeckRenderer.FOLDER
        private const val TAG = "CaptainsCabin"
        private const val RAD = .017453292f
        private const val MOTES = 90
        private const val SEA_LEVEL = -2.9f

        private const val SHEET = 0; private const val SUN_MAP = 1; private const val SKY_MAP = 2; private const val MATCAP = 3; private const val WATER = 4
        private const val CLOUDS_PICTURE = 5; private const val ISLES_PICTURE = 6; private const val INK = 7; private const val DUSK_MAP = 8

        private val HEAD = """#version 300 es
            precision highp float;
            precision highp int;
            precision highp sampler2DArray;
            #define CABIN
            uniform sampler2D u_sunMap;
            uniform sampler2D u_skyMap;
            uniform sampler2D u_duskMap;
            #define BAKED(uv) vec3(mix(texture(u_sunMap, uv).r, texture(u_duskMap, uv).r, u_low), texture(u_skyMap, uv).rg)
        """.trimIndent() + "\n"
        /** The vertex shaders declare it themselves. */
        private const val LOW = "uniform float u_low;\n"

        private val LANTERNS = arrayOf("lantern0", "lantern1")
        private val PANES = arrayOf("pane0", "pane1")
        private val INKS = arrayOf(Ink.CHART, Ink.JOURNAL)
        /** Pieces drawn one by one because they move, or come and go; the rest stands still. */
        val MOVING = setOf("door", "porch", "curtain", "drawer", "journal", "leaf0", "leaf1", "cover", "chart", "flames", "nila", "nilaglass", "tome", "globe", "hour", "minute", "telescope", "treasure", "lid") + LANTERNS + PANES
        private val DEPTH = intArrayOf(0x1801)                      // GL_DEPTH of the window's own framebuffer

        /** Where the two baked suns stood. */
        private val HIGH_SUN = Light.direction(FloatArray(3), 26f, 30f)
        private val LOW_SUN = Light.direction(FloatArray(3), 8f, 6.5f)

        /** 0 while the sun stands high, 1 when it, or the moon, shines in low through the windows. */
        fun lowSun(hour: Float): Float {
            fun step(from: Float, to: Float): Float { val x = ((hour - from) / (to - from)).coerceIn(0f, 1f); return x * x * (3f - 2f * x) }
            return maxOf(1f - step(6.8f, 8.6f), step(15.8f, 17.6f))
        }

        private val CHEST_X = cos(20f * RAD); private val CHEST_Z = -sin(20f * RAD)
        private val TILT_X = sin(23.4f * RAD); private val TILT_Y = cos(23.4f * RAD)
        /** Straight out of the wall on which the clock hangs. */
        private const val WALL_X = -.8944f; private const val WALL_Z = .4472f

        /** The stern windows: middle, width, top. */
        private val WINDOWS = arrayOf(floatArrayOf(-.86f, .70f, 2.32f), floatArrayOf(0f, .88f, 2.50f), floatArrayOf(.86f, .70f, 2.32f))
        /** Degrees from the middle window, height, width, picture, haze. Few and low, to keep sun, moon and stars in sight. */
        private val CLOUDS = arrayOf(
            floatArrayOf(-15f, .5f, 11f, 0f, .10f), floatArrayOf(15.5f, .6f, 12f, 1f, .12f), floatArrayOf(.5f, .2f, 7f, 3f, .16f), floatArrayOf(27f, 1.2f, 24f, 2f, .05f), floatArrayOf(-31f, 1.2f, 26f, 1f, .06f),
            floatArrayOf(47f, .8f, 22f, 3f, .10f), floatArrayOf(-50f, 1f, 26f, 2f, .08f), floatArrayOf(66f, 2f, 30f, 0f, .08f), floatArrayOf(-72f, 2f, 32f, 0f, .08f)
        )
        private val ISLES = arrayOf(floatArrayOf(1.6f, 4.4f, 0f, .30f), floatArrayOf(-13.5f, 6.5f, 1f, .30f), floatArrayOf(21f, 11f, 2f, .16f), floatArrayOf(-24f, 12f, 0f, .20f), floatArrayOf(44f, 9f, 1f, .30f))
    }
}
