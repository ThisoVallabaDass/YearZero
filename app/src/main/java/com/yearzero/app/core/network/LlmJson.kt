package com.yearzero.app.core.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** Ported from Intellora's extract_json: models wrap, fence and mis-escape their JSON. */
object LlmJson {
    fun extractObject(raw: String): JsonObject {
        var text = raw.trim()
        if (text.startsWith("```")) text = text.substringAfter('\n', "").substringBeforeLast("```").trim()
        val candidates = buildList {
            add(text)
            val start = text.indexOf('{')
            val end = text.lastIndexOf('}')
            if (start in 0 until end) add(text.substring(start, end + 1))
        }
        for (candidate in candidates) {
            for (version in listOf(candidate, escapeControlCharacters(candidate))) {
                runCatching { Json.parseToJsonElement(version) }.getOrNull()?.let { if (it is JsonObject) return it }
            }
        }
        throw IllegalArgumentException("No valid JSON object was found in the reply.")
    }

    /** Some models put raw newlines and tabs inside JSON strings. */
    fun escapeControlCharacters(text: String): String = buildString(text.length + 32) {
        var inString = false
        var escaped = false
        for (c in text) {
            if (inString && !escaped && c.code < 0x20) {
                append(
                    when (c) {
                        '\n' -> "\\n"
                        '\r' -> "\\r"
                        '\t' -> "\\t"
                        else -> "\\u%04x".format(c.code)
                    }
                )
                continue
            }
            append(c)
            when {
                escaped -> escaped = false
                inString && c == '\\' -> escaped = true
                c == '"' -> inString = !inString
            }
        }
    }
}

fun JsonObject.text(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
fun JsonObject.int(key: String): Int? = (this[key] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.trim()?.toIntOrNull() }
fun JsonObject.array(key: String): List<JsonElement> = (this[key] as? JsonArray).orEmpty()
fun JsonObject.objects(key: String): List<JsonObject> = array(key).filterIsInstance<JsonObject>()
fun JsonObject.strings(key: String): List<String> =
    array(key).mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }.filter { it.isNotEmpty() }
