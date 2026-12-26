package com.yearzero.app.core.ui.scene

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

internal const val RADIANS = 0.017453292f

/**
 * Column-major 4x4 matrices in FloatArray(16), the layout OpenGL reads. Plain Kotlin, so camera and
 * picking maths can be unit-tested; every call writes into [out] and allocates nothing.
 */
object Mat4 {
    fun identity(out: FloatArray = FloatArray(16)): FloatArray {
        out.fill(0f)
        out[0] = 1f; out[5] = 1f; out[10] = 1f; out[15] = 1f
        return out
    }

    /** out = a * b. [out] must not be [a] or [b]. */
    fun multiply(out: FloatArray, a: FloatArray, b: FloatArray): FloatArray {
        for (c in 0..3) {
            val b0 = b[c * 4]; val b1 = b[c * 4 + 1]; val b2 = b[c * 4 + 2]; val b3 = b[c * 4 + 3]
            for (r in 0..3) out[c * 4 + r] = a[r] * b0 + a[4 + r] * b1 + a[8 + r] * b2 + a[12 + r] * b3
        }
        return out
    }

    fun translation(out: FloatArray, x: Float, y: Float, z: Float): FloatArray {
        identity(out)
        out[12] = x; out[13] = y; out[14] = z
        return out
    }

    /** Turn by [radians] around an axis; the axis is normalised here. */
    fun rotation(out: FloatArray, ax: Float, ay: Float, az: Float, radians: Float): FloatArray {
        val l = sqrt(ax * ax + ay * ay + az * az).let { if (it > 1e-9f) it else 1f }
        val x = ax / l; val y = ay / l; val z = az / l
        val c = cos(radians); val s = sin(radians); val t = 1f - c
        out[0] = t * x * x + c; out[1] = t * x * y + s * z; out[2] = t * x * z - s * y; out[3] = 0f
        out[4] = t * x * y - s * z; out[5] = t * y * y + c; out[6] = t * y * z + s * x; out[7] = 0f
        out[8] = t * x * z + s * y; out[9] = t * y * z - s * x; out[10] = t * z * z + c; out[11] = 0f
        out[12] = 0f; out[13] = 0f; out[14] = 0f; out[15] = 1f
        return out
    }

    /** [fovY] in radians, looking down -z. */
    fun perspective(out: FloatArray, fovY: Float, aspect: Float, near: Float, far: Float): FloatArray {
        val k = 1f / tan(fovY / 2f)
        out.fill(0f)
        out[0] = k / aspect
        out[5] = k
        out[10] = (far + near) / (near - far)
        out[11] = -1f
        out[14] = 2f * far * near / (near - far)
        return out
    }

    /** World to camera, from the camera's place and its axes. */
    fun view(out: FloatArray, eye: FloatArray, right: FloatArray, up: FloatArray, forward: FloatArray): FloatArray {
        for (i in 0..2) {
            out[i * 4] = right[i]; out[i * 4 + 1] = up[i]; out[i * 4 + 2] = -forward[i]; out[i * 4 + 3] = 0f
        }
        out[12] = -dot(right, eye); out[13] = -dot(up, eye); out[14] = dot(forward, eye); out[15] = 1f
        return out
    }

    /** out = m * (x, y, z, w). */
    fun transform(out: FloatArray, m: FloatArray, x: Float, y: Float, z: Float, w: Float): FloatArray {
        for (r in 0..3) out[r] = m[r] * x + m[4 + r] * y + m[8 + r] * z + m[12 + r] * w
        return out
    }

    /** False, leaving [out] as it was, when [m] cannot be inverted. */
    fun invert(out: FloatArray, m: FloatArray): Boolean {
        val a = Array(4) { r -> DoubleArray(8) { c -> if (c < 4) m[c * 4 + r].toDouble() else if (c - 4 == r) 1.0 else 0.0 } }
        for (c in 0..3) {
            var p = c
            for (r in c..3) if (abs(a[r][c]) > abs(a[p][c])) p = r
            if (abs(a[p][c]) < 1e-14) return false
            val row = a[c]; a[c] = a[p]; a[p] = row
            val d = a[c][c]
            for (i in 0..7) a[c][i] = a[c][i] / d
            for (r in 0..3) if (r != c) {
                val k = a[r][c]
                if (k != 0.0) for (i in 0..7) a[r][i] = a[r][i] - k * a[c][i]
            }
        }
        for (c in 0..3) for (r in 0..3) out[c * 4 + r] = a[r][4 + c].toFloat()
        return true
    }

    /** The turning part, for normals. */
    fun upper3(out: FloatArray, m: FloatArray): FloatArray {
        for (c in 0..2) for (r in 0..2) out[c * 3 + r] = m[c * 4 + r]
        return out
    }

    fun dot(a: FloatArray, b: FloatArray): Float = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    fun length(a: FloatArray): Float = sqrt(dot(a, a))
}

/** Six-sided test with the clip-space corners of a box: false only when the box is surely out of view. */
fun boxInView(viewProj: FloatArray, lo: FloatArray, hi: FloatArray, scratch: FloatArray = FloatArray(4)): Boolean {
    var outside = 0x1F
    for (k in 0..7) {
        Mat4.transform(scratch, viewProj, if (k and 1 != 0) hi[0] else lo[0], if (k and 2 != 0) hi[1] else lo[1], if (k and 4 != 0) hi[2] else lo[2], 1f)
        val w = scratch[3]
        var bits = 0
        if (scratch[0] < -w) bits = bits or 1
        if (scratch[0] > w) bits = bits or 2
        if (scratch[1] < -w) bits = bits or 4
        if (scratch[1] > w) bits = bits or 8
        if (scratch[2] < -w) bits = bits or 16
        outside = outside and bits
        if (outside == 0) return true
    }
    return false
}

/** 0..1 with a gentle start and stop. */
internal fun ease(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * x * (x * (x * 6f - 15f) + 10f) }
internal fun mix(a: Float, b: Float, t: Float): Float = a + (b - a) * t
