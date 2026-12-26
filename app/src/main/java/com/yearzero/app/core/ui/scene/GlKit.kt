package com.yearzero.app.core.ui.scene

import android.content.res.AssetManager
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.Channels

/** Thrown when this phone's graphics driver refuses something; the deck then falls back to its picture. */
class SceneUnsupported(message: String) : Exception(message)

/** A linked shader pair with its uniforms looked up by name. A uniform the driver dropped is simply ignored. */
class ShaderProgram(name: String, vertex: String, fragment: String) {
    val id: Int
    private val places = HashMap<String, Int>()

    init {
        val v = compile(name, GLES30.GL_VERTEX_SHADER, vertex)
        val f = compile(name, GLES30.GL_FRAGMENT_SHADER, fragment)
        id = GLES30.glCreateProgram()
        GLES30.glAttachShader(id, v); GLES30.glAttachShader(id, f)
        GLES30.glLinkProgram(id)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(id, GLES30.GL_LINK_STATUS, ok, 0)
        GLES30.glDeleteShader(v); GLES30.glDeleteShader(f)
        if (ok[0] == 0) throw SceneUnsupported("$name does not link: ${GLES30.glGetProgramInfoLog(id)}")
    }

    private fun compile(name: String, type: Int, source: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, source); GLES30.glCompileShader(shader)
        val ok = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) throw SceneUnsupported("$name does not compile: ${GLES30.glGetShaderInfoLog(shader)}")
        return shader
    }

    private fun place(name: String): Int = places.getOrPut(name) { GLES30.glGetUniformLocation(id, name) }

    fun use() = GLES30.glUseProgram(id)
    fun set(name: String, x: Float) { val l = place(name); if (l >= 0) GLES30.glUniform1f(l, x) }
    fun set(name: String, x: Int) { val l = place(name); if (l >= 0) GLES30.glUniform1i(l, x) }
    fun set(name: String, x: Float, y: Float) { val l = place(name); if (l >= 0) GLES30.glUniform2f(l, x, y) }
    fun set(name: String, x: Float, y: Float, z: Float) { val l = place(name); if (l >= 0) GLES30.glUniform3f(l, x, y, z) }
    fun set(name: String, x: Float, y: Float, z: Float, w: Float) { val l = place(name); if (l >= 0) GLES30.glUniform4f(l, x, y, z, w) }
    fun set3(name: String, v: FloatArray, k: Float = 1f) { val l = place(name); if (l >= 0) GLES30.glUniform3f(l, v[0] * k, v[1] * k, v[2] * k) }
    fun set4(name: String, v: FloatArray, count: Int = 1) { val l = place(name); if (l >= 0) GLES30.glUniform4fv(l, count, v, 0) }
    fun setMatrix(name: String, m: FloatArray) { val l = place(name); if (l >= 0) GLES30.glUniformMatrix4fv(l, 1, false, m, 0) }
    fun setTurn(name: String, m: FloatArray) { val l = place(name); if (l >= 0) GLES30.glUniformMatrix3fv(l, 1, false, m, 0) }
}

/** A mesh on the graphics chip: one draw call. */
class GlMesh(val vao: Int, val count: Int, private val indexType: Int = GLES30.GL_UNSIGNED_SHORT) {
    fun draw() { GLES30.glBindVertexArray(vao); GLES30.glDrawElements(GLES30.GL_TRIANGLES, count, indexType, 0) }
    /** Without indices: triangles, strips or points straight from the vertex list. */
    fun arrays(mode: Int, vertices: Int) { GLES30.glBindVertexArray(vao); GLES30.glDrawArrays(mode, 0, vertices) }
    fun drawMany(times: Int) { GLES30.glBindVertexArray(vao); GLES30.glDrawElementsInstanced(GLES30.GL_TRIANGLES, count, indexType, 0, times) }

    companion object {
        fun upload(glb: Glb, node: GlbNode, slots: Map<String, Int>): GlMesh {
            val vao = newVertexArray()
            buffer(GLES30.GL_ARRAY_BUFFER, glb.vertices(node), node.vertexBytes)
            for (a in node.attributes) {
                val slot = slots[a.name] ?: continue
                GLES30.glEnableVertexAttribArray(slot)
                GLES30.glVertexAttribPointer(slot, a.size, a.type, true, node.stride, a.offset)
            }
            buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, glb.indices(node), node.indexBytes)
            GLES30.glBindVertexArray(0)
            return GlMesh(vao, node.indexCount)
        }

        /** Plain float vertices in slot 0, with or without indices. */
        fun upload(vertices: FloatArray, size: Int, indices: ShortArray? = null): GlMesh {
            val vao = newVertexArray()
            buffer(GLES30.GL_ARRAY_BUFFER, ByteBuffer.allocateDirect(vertices.size * 4).order(ByteOrder.nativeOrder()).also { it.asFloatBuffer().put(vertices) }, vertices.size * 4)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, size, GLES30.GL_FLOAT, false, size * 4, 0)
            if (indices != null) buffer(GLES30.GL_ELEMENT_ARRAY_BUFFER,
                ByteBuffer.allocateDirect(indices.size * 2).order(ByteOrder.nativeOrder()).also { it.asShortBuffer().put(indices) }, indices.size * 2)
            GLES30.glBindVertexArray(0)
            return GlMesh(vao, indices?.size ?: (vertices.size / size))
        }

        /** Plain float vertices of several attributes in slots 0, 1, ...; [sizes] says how many numbers each has. */
        fun upload(vertices: FloatArray, sizes: IntArray): GlMesh {
            val vao = newVertexArray()
            buffer(GLES30.GL_ARRAY_BUFFER, ByteBuffer.allocateDirect(vertices.size * 4).order(ByteOrder.nativeOrder()).also { it.asFloatBuffer().put(vertices) }, vertices.size * 4)
            var at = 0
            for ((slot, size) in sizes.withIndex()) {
                GLES30.glEnableVertexAttribArray(slot)
                GLES30.glVertexAttribPointer(slot, size, GLES30.GL_FLOAT, false, sizes.sum() * 4, at * 4)
                at += size
            }
            GLES30.glBindVertexArray(0)
            return GlMesh(vao, vertices.size / sizes.sum())
        }

        fun empty(): GlMesh = GlMesh(newVertexArray().also { GLES30.glBindVertexArray(0) }, 0)

        private fun newVertexArray(): Int { val n = IntArray(1); GLES30.glGenVertexArrays(1, n, 0); GLES30.glBindVertexArray(n[0]); return n[0] }
        private fun buffer(target: Int, data: ByteBuffer, bytes: Int) {
            val n = IntArray(1); GLES30.glGenBuffers(1, n, 0)
            GLES30.glBindBuffer(target, n[0]); GLES30.glBufferData(target, bytes, data, GLES30.GL_STATIC_DRAW)
        }
    }
}

/** A texture and what it is bound to. */
class GlTexture private constructor(val id: Int, private val target: Int) {
    fun bind(unit: Int) { GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit); GLES30.glBindTexture(target, id) }

    /** New picture, same size as before. */
    fun replace(bitmap: Bitmap) {
        GLES30.glBindTexture(target, id)
        GLUtils.texSubImage2D(target, 0, 0, 0, bitmap)
        GLES30.glGenerateMipmap(target)
    }

    companion object {
        /** [sharp] keeps surfaces seen at a slant crisp, where the phone can. */
        fun compressed(k: Ktx, repeatU: Boolean = false, sharp: Boolean = false): GlTexture {
            val target = if (k.layers > 0) GLES30.GL_TEXTURE_2D_ARRAY else GLES30.GL_TEXTURE_2D
            val t = start(target)
            if (k.layers > 0) {
                GLES30.glTexStorage3D(target, k.levels, k.format, k.width, k.height, k.layers)
                for (l in 0 until k.levels) k.level(l).let {
                    GLES30.glCompressedTexSubImage3D(target, l, 0, 0, 0, size(k.width, l), size(k.height, l), k.layers, k.format, it.remaining(), it)
                }
            } else {
                GLES30.glTexStorage2D(target, k.levels, k.format, k.width, k.height)
                for (l in 0 until k.levels) k.level(l).let {
                    GLES30.glCompressedTexSubImage2D(target, l, 0, 0, size(k.width, l), size(k.height, l), k.format, it.remaining(), it)
                }
            }
            finish(target, repeatU, false)
            if (sharp && GLES30.glGetString(GLES30.GL_EXTENSIONS).orEmpty().contains("texture_filter_anisotropic")) GLES30.glTexParameterf(target, ANISOTROPY, 4f)
            return t
        }

        /** The first layer of one sheet and a single picture of the same size, joined to a sheet of two layers. */
        fun layers(first: Ktx, second: Ktx, repeatU: Boolean, sharp: Boolean): GlTexture {
            if (first.format != second.format || first.width != second.width || first.height != second.height || first.levels != second.levels) throw SceneUnsupported("sheets differ")
            val target = GLES30.GL_TEXTURE_2D_ARRAY
            val t = start(target)
            GLES30.glTexStorage3D(target, first.levels, first.format, first.width, first.height, 2)
            for (l in 0 until first.levels) for ((layer, k) in arrayOf(first, second).withIndex()) {
                val data = k.level(l)
                val bytes = data.remaining() / k.layers.coerceAtLeast(1)
                data.limit(bytes)
                GLES30.glCompressedTexSubImage3D(target, l, 0, 0, layer, size(k.width, l), size(k.height, l), 1, k.format, bytes, data)
            }
            finish(target, repeatU, false)
            if (sharp && GLES30.glGetString(GLES30.GL_EXTENSIONS).orEmpty().contains("texture_filter_anisotropic")) GLES30.glTexParameterf(target, ANISOTROPY, 4f)
            return t
        }

        /** [srgb] for pictures of colour, not for data. The bitmap must not be premultiplied if its colours matter where it is clear. */
        fun picture(bitmap: Bitmap, srgb: Boolean = false, repeat: Boolean = false): GlTexture {
            val t = start(GLES30.GL_TEXTURE_2D)
            var levels = 1
            while ((maxOf(bitmap.width, bitmap.height) shr levels) > 0) levels++
            GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, levels, if (srgb) GLES30.GL_SRGB8_ALPHA8 else GLES30.GL_RGBA8, bitmap.width, bitmap.height)
            val raw = ByteBuffer.allocateDirect(bitmap.byteCount).order(ByteOrder.nativeOrder())
            bitmap.copyPixelsToBuffer(raw); raw.rewind()
            GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 4)
            GLES30.glTexSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, bitmap.width, bitmap.height, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, raw)
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
            finish(GLES30.GL_TEXTURE_2D, repeat, repeat)
            return t
        }

        private const val ANISOTROPY = 0x84FE
        private fun size(full: Int, level: Int) = (full shr level).coerceAtLeast(1)
        private fun start(target: Int): GlTexture {
            val n = IntArray(1); GLES30.glGenTextures(1, n, 0)
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(target, n[0])
            return GlTexture(n[0], target)
        }
        private fun finish(target: Int, repeatU: Boolean, repeatV: Boolean) {
            GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
            GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
            GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_WRAP_S, if (repeatU) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(target, GLES30.GL_TEXTURE_WRAP_T, if (repeatV) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE)
        }
    }
}

/** A whole file from the app's assets, outside the Java heap, ready for the graphics driver. */
fun readAsset(assets: AssetManager, path: String): ByteBuffer = assets.open(path).use { stream ->
    val buffer = ByteBuffer.allocateDirect(stream.available()).order(ByteOrder.nativeOrder())
    val channel = Channels.newChannel(stream)
    while (buffer.hasRemaining()) if (channel.read(buffer) < 0) throw SceneUnsupported("$path is cut off")
    buffer.rewind()
    buffer
}

/** Reports the first pending driver error, or null. */
fun glProblem(): Int? = GLES30.glGetError().takeIf { it != GLES30.GL_NO_ERROR }
