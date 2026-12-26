package com.yearzero.app.core.ui.scene

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Where one vertex attribute sits inside a vertex. */
class GlbAttribute(val name: String, val type: Int, val size: Int, val offset: Int)

/** One mesh of the file, placed at [at] and scaled by [scale]; [lo] and [hi] are its bounds in the scene. */
class GlbNode(
    val name: String,
    val kind: String,
    val at: FloatArray,
    val scale: Float,
    val lo: FloatArray,
    val hi: FloatArray,
    val attributes: List<GlbAttribute>,
    val stride: Int,
    val vertexCount: Int,
    val vertexOffset: Int,
    val vertexBytes: Int,
    val indexCount: Int,
    val indexOffset: Int,
    /** Names of the pictures on this mesh that the app writes on. */
    val pictures: List<String> = emptyList()
) {
    val indexBytes: Int get() = indexCount * 2
}

/**
 * A binary glTF file with quantised, interleaved vertices and 16-bit indices, as tools/deck3d writes it.
 * Only what the scenes use is read; anything else in a file is an error rather than a silent gap.
 */
class Glb private constructor(val nodes: List<GlbNode>, val lights: List<FloatArray>, private val data: ByteBuffer) {
    private val byName = nodes.associateBy { it.name }
    operator fun get(name: String): GlbNode? = byName[name]

    fun vertices(node: GlbNode): ByteBuffer = slice(node.vertexOffset, node.vertexBytes)
    fun indices(node: GlbNode): ByteBuffer = slice(node.indexOffset, node.indexBytes)

    private fun slice(offset: Int, bytes: Int): ByteBuffer {
        val view = data.duplicate()
        view.position(offset)
        view.limit(offset + bytes)
        return view.slice().order(ByteOrder.LITTLE_ENDIAN)
    }

    /**
     * The scene position of a point in a mesh's picture, so labels can sit exactly on the chart or the
     * journal. [u] and [v] are texture coordinates of the picture sheet; null when no triangle shows them.
     */
    fun locate(node: GlbNode, u: Float, v: Float): FloatArray? {
        val vertices = vertices(node)
        val indices = indices(node).asShortBuffer()
        val pos = node.attributes.first { it.name == "POSITION" }.offset
        val uv = node.attributes.first { it.name == "TEXCOORD_0" }.offset
        val tint = node.attributes.first { it.name == "COLOR_0" }.offset
        val p = Array(3) { FloatArray(5) }
        var i = 0
        while (i + 2 < node.indexCount) {
            var picture = true
            for (k in 0..2) {
                val at = (indices.get(i + k).toInt() and 0xFFFF) * node.stride
                if (vertices.get(at + tint + 3).toInt() and 0xFF < 128) { picture = false; break }
                for (c in 0..2) p[k][c] = vertices.getShort(at + pos + c * 2) / 32767f * node.scale + node.at[c]
                p[k][3] = (vertices.getShort(at + uv).toInt() and 0xFFFF) / 65535f * UV_SCALE
                p[k][4] = (vertices.getShort(at + uv + 2).toInt() and 0xFFFF) / 65535f
            }
            i += 3
            if (!picture) continue
            val (a, b, c) = p
            val det = (b[3] - a[3]) * (c[4] - a[4]) - (c[3] - a[3]) * (b[4] - a[4])
            if (det > -1e-12f && det < 1e-12f) continue
            val s = ((u - a[3]) * (c[4] - a[4]) - (c[3] - a[3]) * (v - a[4])) / det
            val t = ((b[3] - a[3]) * (v - a[4]) - (u - a[3]) * (b[4] - a[4])) / det
            if (s < -.002f || t < -.002f || s + t > 1.002f) continue
            return FloatArray(3) { a[it] + (b[it] - a[it]) * s + (c[it] - a[it]) * t }
        }
        return null
    }

    companion object {
        /** Texture u is stored divided by this, so tiled strips fit into 16 bits. */
        const val UV_SCALE = 4f
        private const val MAGIC = 0x46546C67
        private const val JSON_CHUNK = 0x4E4F534A
        private const val BIN_CHUNK = 0x004E4942
        private val COMPONENTS = mapOf("SCALAR" to 1, "VEC2" to 2, "VEC3" to 3, "VEC4" to 4)

        /** [file] must hold the whole file from its position to its limit. */
        fun read(file: ByteBuffer): Glb {
            val b = file.slice().order(ByteOrder.LITTLE_ENDIAN)
            require(b.remaining() >= 28 && b.getInt(0) == MAGIC) { "not a GLB file" }
            require(b.getInt(4) == 2) { "GLB version ${b.getInt(4)}" }
            val jsonBytes = b.getInt(12)
            require(b.getInt(16) == JSON_CHUNK) { "GLB without a JSON chunk" }
            val text = ByteArray(jsonBytes)
            b.duplicate().apply { position(20) }.get(text)
            val binAt = 20 + jsonBytes
            require(b.getInt(binAt + 4) == BIN_CHUNK) { "GLB without a binary chunk" }
            val bin = b.duplicate().apply { position(binAt + 8); limit(binAt + 8 + b.getInt(binAt)) }.slice().order(ByteOrder.LITTLE_ENDIAN)

            val root = Json.parseToJsonElement(text.decodeToString()).jsonObject
            val views = root.array("bufferViews")
            val accessors = root.array("accessors")
            val meshes = root.array("meshes")
            val nodes = root.array("nodes").map { node(it.jsonObject, meshes, accessors, views) }
            val lights = root["extras"]?.jsonObject?.get("lights")?.jsonArray?.map { it.floats() }.orEmpty()
            return Glb(nodes, lights, bin)
        }

        private fun node(n: JsonObject, meshes: JsonArray, accessors: JsonArray, views: JsonArray): GlbNode {
            val name = n.getValue("name").jsonPrimitive.content
            val part = meshes[n.int("mesh")].jsonObject.array("primitives").single().jsonObject
            val attributes = part.getValue("attributes").jsonObject
            val position = accessors[attributes.int("POSITION")].jsonObject
            val vertexView = views[position.int("bufferView")].jsonObject
            val index = accessors[part.int("indices")].jsonObject
            require(index.int("componentType") == 5123) { "$name: indices must be 16-bit" }
            val at = n.getValue("translation").floats()
            val scale = n.getValue("scale").floats()[0]
            val lo = position.getValue("min").floats()
            val hi = position.getValue("max").floats()
            for (i in 0..2) { lo[i] = lo[i] / 32767f * scale + at[i]; hi[i] = hi[i] / 32767f * scale + at[i] }
            return GlbNode(
                name = name,
                kind = n["extras"]?.jsonObject?.get("kind")?.jsonPrimitive?.content ?: "ship",
                at = at, scale = scale, lo = lo, hi = hi,
                attributes = attributes.map { (key, id) ->
                    val a = accessors[id.jsonPrimitive.int].jsonObject
                    require(a.int("bufferView") == position.int("bufferView")) { "$name: attributes must be interleaved" }
                    GlbAttribute(key, a.int("componentType"), COMPONENTS.getValue(a.getValue("type").jsonPrimitive.content), a.intOr("byteOffset", 0))
                },
                stride = vertexView.int("byteStride"),
                vertexCount = position.int("count"),
                vertexOffset = vertexView.intOr("byteOffset", 0),
                vertexBytes = vertexView.int("byteLength"),
                indexCount = index.int("count"),
                indexOffset = views[index.int("bufferView")].jsonObject.intOr("byteOffset", 0),
                pictures = n["extras"]?.jsonObject?.get("pictures")?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
            )
        }

        private fun JsonObject.array(key: String): JsonArray = getValue(key).jsonArray
        private fun JsonObject.int(key: String): Int = getValue(key).jsonPrimitive.int
        private fun JsonObject.intOr(key: String, other: Int): Int = this[key]?.jsonPrimitive?.intOrNull ?: other
        private fun JsonElement.floats(): FloatArray = jsonArray.map { it.jsonPrimitive.float }.toFloatArray()
    }
}
