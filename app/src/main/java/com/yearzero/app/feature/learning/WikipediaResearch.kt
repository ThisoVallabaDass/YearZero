package com.yearzero.app.feature.learning

import com.yearzero.app.core.network.Http
import com.yearzero.app.core.network.LlmJson
import com.yearzero.app.core.network.int
import com.yearzero.app.core.network.text
import java.io.IOException
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject

data class ResearchPage(val title: String, val url: String, val text: String) {
    /** Section names in reading order, without the housekeeping ones. */
    val sections: List<String>
        get() = SECTION.findAll(text).map { it.groupValues[1].trim() }.filter { it.lowercase() !in SKIPPED }.toList()

    /** The article without references, links and other trailing lists. */
    val body: String
        get() {
            val cut = SECTION.findAll(text).firstOrNull { it.groupValues[1].trim().lowercase() in SKIPPED }?.range?.first
            return (if (cut != null) text.substring(0, cut) else text).trim()
        }

    private companion object {
        val SECTION = Regex("""(?m)^==\s*([^=\n]+?)\s*==\s*$""")
        val SKIPPED = setOf("see also", "references", "external links", "further reading", "notes", "bibliography", "citations", "sources", "footnotes")
    }
}

/** The reliable, free research source (Architecture.md 2): Wikipedia's public API. */
class WikipediaResearch {
    suspend fun find(subject: String, limit: Int = 4): List<ResearchPage> = withContext(Dispatchers.IO) {
        val search = LlmJson.extractObject(
            Http.get(
                "$API?action=query&format=json&generator=search&gsrnamespace=0&gsrlimit=$limit" +
                    "&gsrsearch=${encode(subject)}&prop=info&inprop=url"
            )
        )
        parsePages(search).sortedBy { it.int("index") ?: 0 }.mapNotNull { page ->
            val title = page.text("title")
            if (title.endsWith("(disambiguation)")) return@mapNotNull null
            val text = try {
                val article = LlmJson.extractObject(
                    Http.get("$API?action=query&format=json&prop=extracts&explaintext=1&redirects=1&titles=${encode(title)}")
                )
                parsePages(article).firstOrNull()?.text("extract").orEmpty()
            } catch (_: IOException) {
                "" // One missing article shouldn't cost the others.
            }
            if (text.length < MIN_CHARS) null else ResearchPage(title, page.text("fullurl"), text.take(MAX_CHARS))
        }
    }

    companion object {
        private const val API = "https://en.wikipedia.org/w/api.php"
        private const val MIN_CHARS = 400
        private const val MAX_CHARS = 60_000

        private fun encode(text: String) = URLEncoder.encode(text, "UTF-8")

        fun parsePages(response: JsonObject): List<JsonObject> =
            ((response["query"] as? JsonObject)?.get("pages") as? JsonObject)?.values?.filterIsInstance<JsonObject>().orEmpty()
    }
}
