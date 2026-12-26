package com.yearzero.app.core.network

import com.yearzero.app.feature.learning.RoadmapPlanner
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Runs the real prompts against Gemini. Skipped unless YEARZERO_GEMINI_KEY is set; the key is never stored here. */
class LiveGeminiTest {
    private val key = System.getenv("YEARZERO_GEMINI_KEY").orEmpty()

    private fun ask(system: String, prompt: String, json: Boolean, maxTokens: Int): String {
        val started = System.currentTimeMillis()
        val (model, text) = kotlinx.coroutines.runBlocking {
            LlmRouter.firstWorking(AiConfig().modelsFor(AiProvider.GEMINI)) { m, _ -> LlmWire.send(AiProvider.GEMINI, "", key, m, system, listOf(LlmMessage(true, prompt)), json, maxTokens) }
        }
        println("-- $model ${System.currentTimeMillis() - started} ms, ${text.length} chars")
        return text
    }

    @Test
    fun planLessonAndPracticeAreUsable() {
        assumeTrue(key.isNotEmpty())
        val days = 30
        val plan = RoadmapPlanner.parsePlan(
            LlmJson.extractObject(
                ask(
                    RoadmapPlanner.PLAN_SYSTEM + "\nReturn ONLY one valid JSON object.",
                    "Subject: Machine Learning\nLearner level: Beginner\nNumber of days: exactly $days\n\nJSON shape:\n${RoadmapPlanner.PLAN_SHAPE}",
                    json = true, maxTokens = 1_000 + days * 90
                )
            ), days
        )
        assertEquals(days, plan.days.size)
        plan.days.forEachIndexed { i, d -> println("${i + 1}. ${d.title}") }

        val day = plan.days.first()
        val lesson = ask(RoadmapPlanner.LESSON_SYSTEM, "Course: ${plan.title}\nDay 1: ${day.title}\nObjective: ${day.objective}\n\nSources:\nnone\n\nWrite the lesson now.", false, 3_500)
        println("lesson words: " + lesson.split(Regex("\\s+")).size + "\n" + lesson.take(500))
        assertTrue(lesson.length > 1_500)

        val (cards, questions) = RoadmapPlanner.parsePractice(
            LlmJson.extractObject(ask(RoadmapPlanner.PRACTICE_SYSTEM + "\nReturn ONLY one valid JSON object.", "Lesson: ${day.title}\n\n$lesson\n\nJSON shape:\n${RoadmapPlanner.PRACTICE_SHAPE}", true, 3_000))
        )
        println("cards ${cards.size}, questions ${questions.size}; e.g. ${questions.first()}")
    }
}
