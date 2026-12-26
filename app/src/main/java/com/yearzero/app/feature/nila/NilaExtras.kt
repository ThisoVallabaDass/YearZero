package com.yearzero.app.feature.nila

import com.yearzero.app.core.network.LlmJson
import com.yearzero.app.core.network.array
import com.yearzero.app.core.network.int
import com.yearzero.app.core.network.objects
import com.yearzero.app.core.network.strings
import com.yearzero.app.core.network.text
import com.yearzero.app.feature.learning.DraftCard
import com.yearzero.app.feature.learning.DraftQuestion
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** A quiz played inside the chat. [answers] holds the picks so far, in question order. */
data class ChatQuiz(val subject: String, val questions: List<DraftQuestion>, val answers: List<Int> = emptyList()) {
    val finished: Boolean get() = answers.size >= questions.size
    val correct: Int get() = answers.indices.count { answers[it] == questions.getOrNull(it)?.correctIndex }
}

/** Flashcards flipped inside the chat. */
data class ChatCards(val subject: String, val cards: List<DraftCard>, val index: Int = 0, val known: Int = 0) {
    val finished: Boolean get() = index >= cards.size
}

/** A button that opens another page of the app. */
data class ChatLink(val label: String, val route: String)

/** One thing Nila logged, so a misheard message can be taken back. */
data class ChatUndo(val kind: String, val id: Long)

/** The interactive part of a reply, stored with the message so it survives closing the app. */
data class NilaExtras(
    /** Tapping one sends it as your next message. */
    val chips: List<String> = emptyList(),
    val quiz: ChatQuiz? = null,
    val cards: ChatCards? = null,
    val link: ChatLink? = null,
    val undo: List<ChatUndo> = emptyList()
) {
    fun encode(): String = if (this == NilaExtras()) "" else buildJsonObject {
        if (chips.isNotEmpty()) put("chips", strings(chips))
        quiz?.let { q ->
            put("quiz", buildJsonObject {
                put("subject", q.subject)
                put("answers", buildJsonArray { q.answers.forEach { add(JsonPrimitive(it)) } })
                put("questions", buildJsonArray {
                    q.questions.forEach { d ->
                        add(buildJsonObject {
                            put("question", d.question); put("options", strings(d.options)); put("correct", d.correctIndex)
                            put("explanation", d.explanation); put("concept", d.concept)
                        })
                    }
                })
            })
        }
        cards?.let { c ->
            put("cards", buildJsonObject {
                put("subject", c.subject); put("index", c.index); put("known", c.known)
                put("cards", buildJsonArray { c.cards.forEach { add(buildJsonObject { put("question", it.question); put("answer", it.answer) }) } })
            })
        }
        link?.let { put("link", buildJsonObject { put("label", it.label); put("route", it.route) }) }
        if (undo.isNotEmpty()) put("undo", buildJsonArray { undo.forEach { add(buildJsonObject { put("kind", it.kind); put("id", it.id.toString()) }) } })
    }.toString()

    companion object {
        private fun strings(values: List<String>) = buildJsonArray { values.forEach { add(JsonPrimitive(it)) } }

        /** Anything unreadable becomes a plain message rather than an error. */
        fun decode(raw: String): NilaExtras {
            if (raw.isBlank()) return NilaExtras()
            val json = try {
                LlmJson.extractObject(raw)
            } catch (_: IllegalArgumentException) {
                return NilaExtras()
            }
            return NilaExtras(
                chips = json.strings("chips"),
                quiz = (json["quiz"] as? JsonObject)?.let { q ->
                    val questions = q.objects("questions").map {
                        DraftQuestion(it.text("question"), it.strings("options"), it.int("correct") ?: 0, it.text("explanation"), it.text("concept"))
                    }
                    ChatQuiz(q.text("subject"), questions, q.array("answers").mapNotNull { (it as? JsonPrimitive)?.intOrNull }).takeIf { questions.isNotEmpty() }
                },
                cards = (json["cards"] as? JsonObject)?.let { c ->
                    val cards = c.objects("cards").map { DraftCard(it.text("question"), it.text("answer")) }
                    ChatCards(c.text("subject"), cards, c.int("index") ?: 0, c.int("known") ?: 0).takeIf { cards.isNotEmpty() }
                },
                link = (json["link"] as? JsonObject)?.let { ChatLink(it.text("label"), it.text("route")) },
                undo = json.objects("undo").mapNotNull { u -> u.text("id").toLongOrNull()?.let { ChatUndo(u.text("kind"), it) } }
            )
        }

        private val NEXT = Regex("""(?im)^[\s*_#-]*next\s*:[\s*_]*(.+)$""")

        /** Splits the "NEXT: a | b | c" line the AI is asked for from the reply itself. */
        fun splitSuggestions(reply: String): Pair<String, List<String>> {
            val line = NEXT.findAll(reply).lastOrNull { "|" in it.value } ?: return reply.trim() to emptyList()
            val text = reply.removeRange(line.range).trim()
            if (text.isEmpty()) return reply.trim() to emptyList()
            val chips = line.groupValues[1].split('|').map { it.trim().trim('"', '*', '[', ']', '_').trim() }.filter { it.length in 2..60 }.distinct().take(3)
            return text to chips
        }
    }
}
