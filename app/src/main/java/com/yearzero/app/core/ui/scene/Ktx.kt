package com.yearzero.app.core.ui.scene

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A KTX 1 texture with ETC2/EAC data, which every OpenGL ES 3 phone reads without unpacking.
 * [layers] is 0 for a plain texture; array textures hold their layers one after another in each level.
 */
class Ktx private constructor(val format: Int, val width: Int, val height: Int, val layers: Int, private val spans: List<IntArray>, private val data: ByteBuffer) {
    val levels: Int get() = spans.size

    fun level(index: Int): ByteBuffer {
        val (offset, bytes) = spans[index]
        return data.duplicate().apply { position(offset); limit(offset + bytes) }.slice().order(ByteOrder.LITTLE_ENDIAN)
    }

    companion object {
        private val MARK = byteArrayOf(0xAB.toByte(), 0x4B, 0x54, 0x58, 0x20, 0x31, 0x31, 0xBB.toByte(), 0x0D, 0x0A, 0x1A, 0x0A)
        private const val HEADER = 64

        fun read(file: ByteBuffer): Ktx {
            val b = file.slice().order(ByteOrder.LITTLE_ENDIAN)
            require(b.remaining() > HEADER && MARK.indices.all { b.get(it) == MARK[it] }) { "not a KTX file" }
            require(b.getInt(12) == 0x04030201) { "KTX byte order" }
            fun field(i: Int) = b.getInt(12 + i * 4)
            val levels = field(11)
            require(field(10) == 1 && levels in 1..16) { "KTX faces ${field(10)}, levels $levels" }
            var at = HEADER + field(12)
            val spans = List(levels) {
                val bytes = b.getInt(at)
                require(bytes > 0 && at + 4 + bytes <= b.limit()) { "KTX level $it is cut off" }
                intArrayOf(at + 4, bytes).also { at += 4 + (bytes + 3) / 4 * 4 }
            }
            return Ktx(format = field(4), width = field(6), height = field(7), layers = field(9), spans = spans, data = b)
        }
    }
}
