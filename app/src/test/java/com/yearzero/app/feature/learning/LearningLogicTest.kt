package com.yearzero.app.feature.learning

import com.yearzero.app.core.network.LlmJson
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningLogicTest {
    private val today = LocalDate.of(2027, 1, 13)

    // --- Chunking and search ---

    @Test
    fun chunksStayUnderTheLimitAndOverlap() {
        val words = (1..1000).map { "w$it" }
        val chunks = TextChunker.chunk(words.joinToString(" "))
        assertTrue(chunks.all { it.split(" ").size <= 350 })
        assertEquals(chunks[0].split(" ").takeLast(45), chunks[1].split(" ").take(45))
        assertEquals("w1000", chunks.last().split(" ").last())
        assertEquals(listOf("short text"), TextChunker.chunk("  short\n\ntext "))
        assertTrue(TextChunker.chunk("   ").isEmpty())
    }

    @Test
    fun searchRanksTheMostRelevantTextAndSurvivesOddInput() {
        val docs = listOf("cooking rice and lentils", "gradient descent minimises a loss function", "a function in cooking")
        assertEquals("gradient descent minimises a loss function", LexicalSearch.rank("What is gradient descent?", docs, 2) { it }.first())
        assertTrue(LexicalSearch.rank("the of and", docs, 2) { it }.isEmpty())
        assertNull(LexicalSearch.matchExpression("is it? \" * -"))
        assertEquals("\"drop\" OR \"near\"", LexicalSearch.matchExpression("drop\" NEAR *"))
    }

    // --- Planning ---

    @Test
    fun aPlanMustHaveEveryDay() {
        val json = LlmJson.extractObject("""{"title":"ML","description":"d","days":[{"title":"One","objective":""},{"title":"Two","objective":"o"},{"title":"Extra"}]}""")
        val plan = RoadmapPlanner.parsePlan(json, 2)
        assertEquals(listOf("One", "Two"), plan.days.map { it.title })
        assertTrue(plan.days[0].objective.isNotEmpty())
        assertThrows(IllegalArgumentException::class.java) { RoadmapPlanner.parsePlan(json, 5) }
    }

    @Test
    fun offlinePlansFillExactlyTheRequestedDays() {
        val page = ResearchPage("Python", "u", "Intro\n== History ==\nx\n== Syntax ==\ny\n== See also ==\nz\n== Libraries ==\n")
        assertEquals(listOf("History", "Syntax", "Libraries"), page.sections)
        assertFalse("See also" in page.body)
        for (days in listOf(1, 2, 4, 7, 30, 90)) {
            assertEquals(days, RoadmapPlanner.offlinePlan("Python", days, listOf(page)).days.size)
            assertEquals(days, RoadmapPlanner.offlinePlan("Python", days, emptyList()).days.size)
        }
    }

    @Test
    fun questionsAreValidatedAndTheAnswerSurvivesShuffling() {
        val good = (1..4).joinToString(",") { """{"question":"Q$it","options":["right$it","b","c","d"],"correct_index":0,"explanation":"e","concept":"k$it"}""" }
        val cards = (1..3).joinToString(",") { """{"question":"c$it","answer":"a"}""" }
        val duplicateOptions = """{"question":"bad","options":["a","a","c","d"],"correct_index":0}"""
        val (_, questions) = RoadmapPlanner.parsePractice(LlmJson.extractObject("""{"flashcards":[$cards],"questions":[$duplicateOptions,$good]}"""))
        assertEquals(4, questions.size)
        questions.forEach { assertTrue(it.options[it.correctIndex].startsWith("right")) }
        assertThrows(IllegalArgumentException::class.java) {
            RoadmapPlanner.parsePractice(LlmJson.extractObject("""{"flashcards":[$cards],"questions":[$duplicateOptions]}"""))
        }
    }

    @Test
    fun clozeQuestionsHideTheAnswerAndHaveOneRightOption() {
        val text = "Photosynthesis converts sunlight into chemical energy inside plant cells. " +
            "The chlorophyll pigment absorbs sunlight and gives leaves their green colour. " +
            "During photosynthesis the plant releases oxygen into the surrounding atmosphere. " +
            "Without chlorophyll the leaves cannot capture enough energy for growth. " +
            "Animals depend on the oxygen that plants add to the atmosphere every day. " +
            "Chemical energy stored as glucose later feeds growth in roots and leaves."
        val questions = ClozeQuiz.build(text)
        assertTrue("got ${questions.size}", questions.size >= 3)
        questions.forEach { q ->
            val answer = q.options[q.correctIndex]
            assertEquals(4, q.options.distinct().size)
            assertTrue("_____" in q.question)
            assertFalse("answer leaked: ${q.question}", Regex("\\b$answer\\b", RegexOption.IGNORE_CASE).containsMatchIn(q.question))
            assertTrue(q.explanation.contains(answer, ignoreCase = true))
            q.options.filter { it != answer }.forEach { wrong -> assertFalse(q.explanation.contains(wrong, ignoreCase = true)) }
        }
        assertTrue(ClozeQuiz.build("Too short.").isEmpty())
    }

    // --- Progress ---

    @Test
    fun reviewsSpreadOutAndResetWhenForgotten() {
        var streak = 0
        val gaps = List(5) {
            val (next, date) = ProgressRules.review(streak, true, today)
            streak = next
            today.until(date).days
        }
        // The first review is scheduled a day after completing the topic, so these follow it.
        assertEquals(listOf(3, 7, 14, 30, 30), gaps)
        assertEquals(0 to today.plusDays(1), ProgressRules.review(streak, false, today))
    }

    @Test
    fun streakSurvivesUntilTodayIsMissed() {
        val days = setOf(today.minusDays(1), today.minusDays(2), today.minusDays(4))
        assertEquals(2, ProgressRules.streak(days, today))
        assertEquals(3, ProgressRules.streak(days + today, today))
        assertEquals(0, ProgressRules.streak(days, today.plusDays(2)))
    }

    @Test
    fun aRecallMustBeRealWriting() {
        assertFalse(LearningRepository.isRealRecall("done ".repeat(40)))
        assertFalse(LearningRepository.isRealRecall("I read it and understood everything."))
        assertTrue(
            LearningRepository.isRealRecall(
                "Supervised learning fits a model from labelled examples, then predicts labels for unseen inputs. Overfitting means " +
                    "memorising noise, so we hold back validation data, compare errors, and prefer simpler models or regularisation."
            )
        )
    }
}
