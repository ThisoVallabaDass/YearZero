package com.yearzero.app.core.ui.scene

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/** Short sounds of things on board. */
enum class DeckSound { STEP, PAPER, COMPASS, WHEEL, DOOR, CHEST, BOOK, DRAWER, LADDER, SLIDE, EMBERS }

/**
 * The sound of a wooden ship at sea, worked out sample by sample: swell, wind in the sails, creaking
 * timber and gulls now and then. Nothing is recorded, so nothing is borrowed and nothing repeats.
 * Plain Kotlin without Android classes; [render] is called from one thread, [play] from any.
 */
class HarborSynth(private val rate: Int = RATE, seed: Int = 20260101) {
    /** What [render] moves toward, so the sea fades in and out; 0..1. */
    @Volatile var volume = 0f
    private var level = 0f
    val silent: Boolean get() = level < .0005f && volume <= 0f

    private var noise = if (seed == 0) 1 else seed
    private var clock = 0.0
    private val left = Channel(0f)
    private val right = Channel(1.9f)
    private val voices = ArrayList<Voice>()
    private val waiting = java.util.concurrent.ConcurrentLinkedQueue<DeckSound>()
    private var nextCreak = 3.5
    private var nextGull = 6.0

    /** Plays [sound] over the sea. */
    fun play(sound: DeckSound) { waiting.add(sound) }

    /** Fills [out] with 16-bit stereo; [out] holds two numbers for each moment. */
    fun render(out: ShortArray) {
        val frames = out.size / 2
        while (true) begin(waiting.poll() ?: break)
        val step = 1.0 / rate
        val glide = 1f - exp(-1f / (rate * .35f))
        for (i in 0 until frames) {
            val t = clock
            clock += step
            level += (volume - level) * glide
            if (t >= nextCreak) { voices.add(creak(.5f + .5f * chance(), .030f + .035f * chance(), -.7f + 1.4f * chance())); nextCreak = t + 5.0 + 9.0 * chance() }
            if (t >= nextGull) { voices.add(Gull(2 + (chance() * 3).toInt(), .9f + .25f * chance(), .012f + .020f * chance(), -.9f + 1.8f * chance())); nextGull = t + 9.0 + 19.0 * chance() }
            var l = left.next(t); var r = right.next(t)
            var k = voices.size - 1
            while (k >= 0) {
                val v = voices[k]
                val x = v.next()
                l += x * (1f - v.pan) * .7f; r += x * (1f + v.pan) * .7f
                if (v.done) voices.removeAt(k)
                k--
            }
            out[i * 2] = shape(l * level); out[i * 2 + 1] = shape(r * level)
        }
    }

    /** A soft ceiling, so sounds that meet never crackle. */
    private fun shape(x: Float): Short { val y = x * 1.9f; return (y / (1f + abs(y)) * 32000f).toInt().toShort() }

    private fun white(): Float { noise = noise xor (noise shl 13); noise = noise xor (noise ushr 17); noise = noise xor (noise shl 5); return noise * 4.656613e-10f }
    private fun chance(): Float = white() * .5f + .5f

    /** Sea and wind for one ear. The swells of both ears run a little apart, which makes the sea wide. */
    private inner class Channel(private val shift: Float) {
        private var rumble = 0f; private var body = 0f; private var body2 = 0f; private var hiss = 0f; private var low = 0f; private var band = 0f

        fun next(t: Double): Float {
            val a = swell(t / 7.7 + shift * .021); val b = swell(t / 11.3 + .37 + shift * .034)
            val s = .62f * a * a + .48f * b * b * b
            val n = white()
            rumble += (n - rumble) * .022f
            val open = .035f + .17f * s
            body += (n - body) * open; body2 += (body - body2) * open
            hiss += (n - hiss) * .55f
            val sea = rumble * .55f + body2 * (.30f + 1.15f * s) + (n - hiss) * .050f * s * s
            // Wind: noise through a narrow window that wanders up and down.
            val f = 2f * sin(PI.toFloat() * (400f + 170f * sin((t * .47 + shift).toFloat()) + 90f * sin((t * .173).toFloat())) / rate)
            low += f * band
            band += f * (n - low - .42f * band)
            val gust = .45f + .35f * sin((t * .31 + 1.0).toFloat()) + .20f * sin((t * .83 + shift).toFloat())
            return sea * .62f + band * .040f * gust * gust
        }
        private fun swell(turns: Double): Float = .5f + .5f * sin((turns * 2.0 * PI).toFloat())
    }

    private abstract inner class Voice(val pan: Float) {
        protected var t = 0f
        var done = false
            protected set
        protected val dt = 1f / rate
        abstract fun next(): Float
    }

    /** A struck body that rings and dies away. */
    private inner class Ring(hertz: Float, seconds: Float, private val gain: Float) {
        private val keep = exp(-1f / (seconds * rate))
        private val turn = 2f * kotlin.math.cos(2f * PI.toFloat() * hertz / rate) * keep
        private val back = keep * keep
        private var a = 0f; private var b = 0f
        fun next(hit: Float): Float { val y = hit + turn * a - back * b; b = a; a = y; return y * gain }
    }

    /** Timber under strain: it sticks and slips many times a second, faster and faster. */
    private inner class Creak(private val seconds: Float, private val loud: Float, pan: Float, private val from: Float, private val to: Float, bodies: FloatArray, private val later: Float = 0f) : Voice(pan) {
        private val rings = Array(bodies.size) { Ring(bodies[it], .016f + .010f / (it + 1), (.09f + .05f * it) / (it + 1)) }
        private var phase = 0f; private var jitter = 1f
        override fun next(): Float {
            t += dt
            val u = (t - later) / seconds
            if (u >= 1.15f) done = true
            var hit = 0f
            if (u in 0f..1f) {
                phase += (from + (to - from) * u * u) * jitter * dt
                if (phase >= 1f) { phase -= 1f; jitter = .72f + .56f * chance(); hit = (.45f + .55f * chance()) * sin(PI.toFloat() * u) }
            }
            var y = 0f
            for (r in rings) y += r.next(hit)
            return y * loud * 9f
        }
    }
    private fun creak(seconds: Float, loud: Float, pan: Float) = Creak(seconds, loud, pan, 22f, 58f, floatArrayOf(196f, 322f, 547f, 905f))

    /** A gull far off: a few falling cries, with the echo of open water. */
    private inner class Gull(private val calls: Int, private val pitch: Float, private val loud: Float, pan: Float) : Voice(pan) {
        private var phase = 0f; private var call = 0; private var start = 0f; private var length = .34f
        private val echo = FloatArray((rate * .13f).toInt()); private var at = 0
        private var soft = 0f
        override fun next(): Float {
            t += dt
            var y = 0f
            if (call < calls) {
                val u = (t - start) / length
                if (u >= 1f) { call++; start = t + .05f + .13f * chance(); length = .24f + .20f * chance() } else if (u >= 0f) {
                    val rise = if (u < .16f) u / .16f else 1f - (u - .16f) * .52f
                    val hertz = (1380f + 980f * rise) * pitch * (1f + .012f * sin(2f * PI.toFloat() * 31f * t))
                    phase += hertz * dt; if (phase > 1f) phase -= 1f
                    val p = 2f * PI.toFloat() * phase
                    val swell = minOf(u * 14f, 1f) * minOf((1f - u) * 3.2f, 1f)
                    y = (sin(p) + .55f * sin(2f * p) + .28f * sin(3f * p)) * swell * (.86f + .14f * white())
                }
            } else if (t - start > 1.2f) done = true
            soft += (y - soft) * .55f
            val mixed = soft + echo[at] * .30f
            echo[at] = mixed; at = (at + 1) % echo.size
            return mixed * loud
        }
    }

    /** Bodies struck one after another: knocks, clicks, coins. Each strike: when, how hard, which body. */
    private inner class Knock(private val strikes: Array<FloatArray>, bodies: Array<FloatArray>, private val loud: Float, private val seconds: Float) : Voice(0f) {
        private val rings = Array(bodies.size) { Ring(bodies[it][0], bodies[it][1], bodies[it][2]) }
        private var next = 0
        override fun next(): Float {
            t += dt
            if (t > seconds) done = true
            val hit = FloatHits
            hit.fill(0f)
            while (next < strikes.size && t >= strikes[next][0]) { val s = strikes[next++]; if (s[2] < 0f) hit.fill(s[1]) else hit[s[2].toInt()] = s[1] }
            var y = 0f
            for (i in rings.indices) y += rings[i].next(hit[i])
            return y * loud
        }
    }
    private val FloatHits = FloatArray(8)

    /** A leaf being turned: a rush of high noise that flutters. */
    private inner class Paper : Voice(0f) {
        private var a = 0f; private var b = 0f
        override fun next(): Float {
            t += dt
            val u = t / .34f
            if (u >= 1f) { done = true; return 0f }
            val n = white()
            a += (n - a) * .62f; b += (a - b) * .20f
            val flutter = .55f + .45f * sin(2f * PI.toFloat() * (13f * t + 34f * t * t))
            return (a - b) * sin(PI.toFloat() * u) * flutter * flutter * .22f
        }
    }

    private fun begin(sound: DeckSound) {
        when (sound) {
            DeckSound.STEP -> voices.add(Knock(arrayOf(floatArrayOf(0f, .8f, -1f), floatArrayOf(.30f, .6f, -1f)), arrayOf(floatArrayOf(92f, .045f, .060f), floatArrayOf(214f, .020f, .030f)), .8f, .8f))
            DeckSound.PAPER -> voices.add(Paper())
            DeckSound.COMPASS -> voices.add(Knock(arrayOf(floatArrayOf(0f, 1f, -1f), floatArrayOf(.085f, .6f, -1f)), arrayOf(floatArrayOf(3150f, .006f, .16f), floatArrayOf(1740f, .010f, .09f)), .7f, .4f))
            DeckSound.WHEEL -> voices.add(Knock(arrayOf(floatArrayOf(0f, 1f, -1f)), arrayOf(floatArrayOf(262f, .026f, .055f), floatArrayOf(655f, .012f, .050f), floatArrayOf(1480f, .005f, .05f)), .8f, .3f))
            DeckSound.DOOR -> {
                voices.add(Knock(arrayOf(floatArrayOf(0f, 1f, -1f), floatArrayOf(.09f, .5f, -1f)), arrayOf(floatArrayOf(1230f, .009f, .09f), floatArrayOf(2650f, .005f, .07f), floatArrayOf(148f, .030f, .05f)), .8f, .5f))
                voices.add(Creak(.85f, .11f, 0f, 34f, 92f, floatArrayOf(243f, 418f, 690f, 1130f), later = .14f))
            }
            DeckSound.BOOK -> {                                 // a leather cover falls open, then a leaf turns
                voices.add(Knock(arrayOf(floatArrayOf(.42f, .7f, -1f)), arrayOf(floatArrayOf(118f, .038f, .055f), floatArrayOf(287f, .018f, .030f)), .8f, .8f))
                voices.add(Paper())
            }
            DeckSound.SLIDE -> {
                voices.add(Creak(.34f,.035f,0f,97f,164f,floatArrayOf(183f,339f,490f)))
                voices.add(Paper())
            }
            DeckSound.LADDER -> {
                voices.add(Creak(.66f,.045f,-.38f,36f,72f,floatArrayOf(177f,295f,510f)))
                val rungs = Array(6) { floatArrayOf(it*.101f,.28f+chance()*.29f,-1f) }
                voices.add(Knock(rungs,arrayOf(floatArrayOf(134f,.021f,.052f),floatArrayOf(465f,.014f,.022f)),.76f,.75f))
            }
            DeckSound.EMBERS -> {
                val pops = Array(5) { floatArrayOf(chance()*.75f,.1f+chance()*.46f,-1f) }.sortedBy { it[0] }.toTypedArray()
                voices.add(Knock(pops,arrayOf(floatArrayOf(1330f,.004f,.02f),floatArrayOf(2370f,.006f,.017f)),.63f,.83f))
            }
            DeckSound.DRAWER -> {                               // wood sliding on wood, and a soft stop
                voices.add(Creak(.50f, .06f, 0f, 70f, 130f, floatArrayOf(174f, 296f, 512f)))
                voices.add(Knock(arrayOf(floatArrayOf(.50f, .8f, -1f)), arrayOf(floatArrayOf(131f, .030f, .050f), floatArrayOf(342f, .014f, .035f)), .8f, .9f))
            }
            DeckSound.CHEST -> {
                voices.add(Creak(.55f, .09f, -.2f, 40f, 96f, floatArrayOf(281f, 466f, 802f)))
                val coins = Array(7) { floatArrayOf(.34f + it * .055f + .03f * chance(), .5f + .5f * chance(), (it % 5).toFloat()) }
                voices.add(Knock(coins, arrayOf(floatArrayOf(3310f, .07f, .035f), floatArrayOf(4270f, .06f, .030f), floatArrayOf(5130f, .05f, .028f), floatArrayOf(3890f, .08f, .030f), floatArrayOf(6050f, .04f, .025f)), .8f, 1.4f))
            }
        }
    }

    companion object { const val RATE = 22_050 }
}
