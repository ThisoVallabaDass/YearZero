package com.yearzero.app.core.ui.scene

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** The light of one moment: linear colours and strengths, ready for the shaders. */
class Light {
    val zenith = FloatArray(3); val mid = FloatArray(3); val haze = FloatArray(3)
    val sun = FloatArray(3); val sky = FloatArray(3); val ground = FloatArray(3); val lamp = FloatArray(3)
    val disc = FloatArray(3); val deep = FloatArray(3); val shallow = FloatArray(3); val crest = FloatArray(3)
    val foam = FloatArray(3); val cloudLit = FloatArray(3); val cloudShade = FloatArray(3)
    var stars = 0f; var glow = 1f; var exposure = 1f; var shade = 0f
    var discAzimuth = 0f; var discHeight = 0f; var discSize = 1f

    /** Direction to the visible sun or moon. */
    fun discDirection(out: FloatArray): FloatArray = direction(out, discAzimuth, discHeight)

    companion object {
        /** Degrees from the bow and above the horizon, in scene axes (y up, bow at -z). */
        fun direction(out: FloatArray, azimuth: Float, height: Float): FloatArray {
            val a = azimuth * RADIANS; val h = height * RADIANS
            out[0] = sin(a) * cos(h); out[1] = sin(h); out[2] = -cos(a) * cos(h)
            return out
        }
    }
}

/**
 * The colours of the day, blended between the hand-set hours of assets/deck/light.json.
 * Sun and moon never glide across each other: one fades low before the other rises.
 */
class DayLight private constructor(private val keys: List<Key>) {
    private class Key(val hour: Float, val exposure: Float, val colours: Map<String, FloatArray>, val numbers: Map<String, Float>)

    val hours: List<Float> get() = keys.map { it.hour }

    fun at(hour: Float, out: Light = Light()): Light {
        val h = ((hour % 24f) + 24f) % 24f
        val i = keys.indexOfLast { it.hour <= h }.coerceAtLeast(0)
        val a = keys[i]; val b = keys[(i + 1) % keys.size]
        val end = if (b.hour > a.hour) b.hour else b.hour + 24f
        val raw = ((h - a.hour) / (end - a.hour)).coerceIn(0f, 1f)
        val t = raw * raw * (3f - 2f * raw)
        fun blend(name: String, to: FloatArray) {
            val p = a.colours.getValue(name); val q = b.colours.getValue(name)
            for (c in 0..2) to[c] = mix(p[c], q[c], t)
        }
        fun number(name: String) = mix(a.numbers.getValue(name), b.numbers.getValue(name), t)
        blend("zenith", out.zenith); blend("mid", out.mid); blend("haze", out.haze)
        blend("sun", out.sun); blend("sky", out.sky); blend("ground", out.ground); blend("lamp", out.lamp)
        blend("disc", out.disc); blend("deep", out.deep); blend("shallow", out.shallow); blend("crest", out.crest)
        blend("foam", out.foam); blend("cloudLit", out.cloudLit); blend("cloudShade", out.cloudShade)
        out.stars = number("stars"); out.glow = number("glow"); out.exposure = number("exposure"); out.shade = number("shade")
        out.discAzimuth = number("discAz"); out.discHeight = number("discEl"); out.discSize = number("discSize")
        val sizeA = a.numbers.getValue("discSize"); val sizeB = b.numbers.getValue("discSize")
        if ((sizeA < MOON) != (sizeB < MOON)) {      // sun and moon change places unseen
            val s = if (t < .5f) a else b
            val f = abs(t - .5f) * 2f
            val c = s.colours.getValue("disc")
            for (k in 0..2) out.disc[k] = c[k] * f
            out.discAzimuth = s.numbers.getValue("discAz")
            out.discHeight = s.numbers.getValue("discEl") - (1f - f) * 6f
            out.discSize = s.numbers.getValue("discSize")
        }
        return out
    }

    companion object {
        private const val MOON = 1.5f
        private val SEEN = listOf("zenith", "mid", "haze")
        private val COLOURS = listOf("sun", "sky", "ground", "lamp", "disc", "deep", "shallow", "crest", "foam", "cloudLit", "cloudShade")
        private val NUMBERS = listOf("stars", "glow", "exposure", "discSize", "discAz", "discEl", "shade")

        fun read(json: String): DayLight = DayLight(Json.parseToJsonElement(json).jsonObject.getValue("keys").jsonArray.map { e ->
            val o = e.jsonObject
            val exposure = o.number("exposure")
            Key(
                o.number("h"), exposure,
                SEEN.associateWith { unseen(linear(o.getValue(it).jsonPrimitive.content), exposure) } + COLOURS.associateWith { colour(o.getValue(it)) },
                NUMBERS.associateWith { o.number(it) }
            )
        }.sortedBy { it.hour })

        private fun JsonObject.number(key: String): Float = getValue(key).jsonPrimitive.float

        /** "RRGGBB" or ["RRGGBB", strength]. */
        private fun colour(e: JsonElement): FloatArray = if (e is JsonArray) {
            val k = e[1].jsonPrimitive.float
            linear(e[0].jsonPrimitive.content).also { for (i in 0..2) it[i] *= k }
        } else linear(e.jsonPrimitive.content)

        fun linear(hex: String): FloatArray = FloatArray(3) {
            val c = hex.substring(it * 2, it * 2 + 2).toInt(16) / 255f
            if (c <= .04045f) c / 12.92f else ((c + .055f) / 1.055f).pow(2.4f)
        }

        /** The light that the shaders' tone curve turns into this on-screen colour (the inverse of grade()). */
        private fun unseen(c: FloatArray, exposure: Float): FloatArray = FloatArray(3) {
            val x = c[it]; val m = 1f - .82f * x
            (sqrt(m * m + 4f * x / 5.3f) - m) * 5.3f / 2f / exposure
        }
    }
}
