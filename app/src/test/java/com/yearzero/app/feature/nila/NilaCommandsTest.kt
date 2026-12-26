package com.yearzero.app.feature.nila

import com.yearzero.app.feature.health.data.MealQuality
import com.yearzero.app.feature.health.data.MealSlot
import com.yearzero.app.feature.learning.DraftCard
import com.yearzero.app.feature.learning.DraftQuestion
import com.yearzero.app.feature.nila.NilaCommand.Cards
import com.yearzero.app.feature.nila.NilaCommand.Learn
import com.yearzero.app.feature.nila.NilaCommand.Meal
import com.yearzero.app.feature.nila.NilaCommand.Note
import com.yearzero.app.feature.nila.NilaCommand.Plan
import com.yearzero.app.feature.nila.NilaCommand.Quiz
import com.yearzero.app.feature.nila.NilaCommand.Slept
import com.yearzero.app.feature.nila.NilaCommand.Water
import com.yearzero.app.feature.nila.NilaCommand.Weight
import com.yearzero.app.feature.nila.data.DailyLifeSummaryEntity
import com.yearzero.app.feature.nila.data.NilaMessageEntity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NilaCommandsTest {
    private val noon = 12 * 60
    private fun parse(text: String, at: Int = noon) = NilaCommands.parse(text, at)

    @Test
    fun drinksAreLogged() {
        mapOf(
            "I drank 500 ml water" to 500, "drank 500ml" to 500, "Drank 250 ml" to 250, "had a glass of water" to 250, "just drank two glasses of water" to 500,
            "log 1.5 litres of water" to 1500, "drank half a litre of water" to 500, "I've had 2 bottles of water" to 1000, "water 300 ml" to 300, "+250 ml" to 250
        ).forEach { (text, ml) -> assertEquals(text, listOf(Water(ml)), parse(text)) }
    }

    @Test
    fun questionsPlansAndDenialsAreNotLogged() {
        listOf(
            "How much water have I had?", "Should I drink 1 litre of water?", "I will drink 500 ml water", "I didn't drink 500 ml of water", "I want to drink 2 litres of water",
            "I haven't slept 8 hours in a week", "Can I eat 2 dosas?", "I ate 3 samosas yesterday", "hi", "How is my day going?", "had a long day", "had a fight with my friend",
            "I need to sleep 8 hours", "drank 250 ml of coke", "What should I do next?", "I'm feeling low today", "I had a great time"
        ).forEach { assertEquals(it, emptyList<NilaCommand>(), parse(it)) }
    }

    @Test
    fun mealsKeepTheirSlotAndCalories() {
        assertEquals(listOf(Meal("2 dosas", MealSlot.LUNCH, null)), parse("ate 2 dosas"))
        assertEquals(listOf(Meal("Thali", MealSlot.DINNER, 700)), parse("I ate thali 700 kcal for dinner"))
        assertEquals(listOf(Meal("Idli and sambar", MealSlot.BREAKFAST, null)), parse("had idli and sambar for breakfast"))
        assertEquals(listOf(Meal("Biryani", MealSlot.DINNER, null)), parse("had biryani", 20 * 60))
    }

    @Test
    fun severalThingsInOneMessage() {
        assertEquals(listOf(Meal("2 idlis", MealSlot.LUNCH, null), Water(500), Slept(450)), parse("ate 2 idlis, drank 500 ml water and slept 7.5 hours"))
        assertEquals(listOf(Slept(6 * 60 + 40)), parse("I slept for 6 hours 40 minutes"))
        assertEquals(listOf(Weight(71.5)), parse("I weigh 71.5 kg"))
        assertEquals(listOf(Note("buy a new charger")), parse("Remember that buy a new charger"))
        assertEquals(listOf(NilaCommand.SaveReply), parse("save that as a note"))
    }

    @Test
    fun learningRequests() {
        assertEquals(listOf(Quiz(null)), parse("Quiz me"))
        assertEquals(listOf(Quiz("photosynthesis")), parse("quiz me on photosynthesis"))
        assertEquals(listOf(Quiz("SQL joins")), parse("Can you make a quiz on SQL joins?"))
        assertEquals(listOf(Cards("black holes")), parse("Flashcards on black holes"))
        assertEquals(listOf(Cards(null)), parse("flashcards"))
        assertEquals(listOf(Plan("machine learning", 14)), parse("make a 2 week plan for machine learning"))
        assertEquals(listOf(Plan("Rust", 7)), parse("7 day plan for Rust"))
        assertEquals(listOf(Plan("SQL", 30)), parse("I want to learn SQL in 30 days"))
        assertEquals(listOf(Learn("black holes")), parse("explain black holes"))
        assertEquals(listOf(Learn("photosynthesis")), parse("What is photosynthesis?"))
        listOf("What is my bedtime?", "tell me about my day", "what is the time", "gym plan for 7 days", "explain that again").forEach { assertEquals(it, emptyList<NilaCommand>(), parse(it)) }
    }

    @Test
    fun theFoodTableAddsUpAndJudges() {
        assertEquals(340, Foods.estimate("2 dosas")!!.calories)
        assertEquals(240, Foods.estimate("2 idlis and sambar")!!.calories)
        assertEquals(650, Foods.estimate("chicken biryani")!!.calories)
        assertEquals(MealQuality.JUNK, Foods.estimate("burger and fries")!!.quality)
        assertEquals(MealQuality.CLEAN, Foods.estimate("3 eggs and a banana")!!.quality)
        assertEquals(334, Foods.estimate("3 eggs and a banana")!!.calories)
        assertNull(Foods.estimate("something my aunt made"))
    }

    @Test
    fun aBlankNeverHidesTheSubjectItself() {
        val text = List(3) { "Photosynthesis turns sunlight into chemical energy inside the chloroplast of plants. The chloroplast captures sunlight with chlorophyll and stores energy as glucose number $it. Plants release oxygen while chlorophyll and glucose move through the leaf number $it." }.joinToString(" ")
        val questions = com.yearzero.app.feature.learning.ClozeQuiz.build(text, about = "photosynthesis")
        assertTrue(questions.isNotEmpty())
        questions.forEach { q -> assertFalse(q.question, q.options.any { it.startsWith("photo") }) }
    }

    @Test
    fun extrasSurviveStorage() {
        val quiz = ChatQuiz("SQL", listOf(DraftQuestion("Q \"1\"?", listOf("a", "b", "c", "d"), 2, "why", "joins")), listOf(2))
        val all = NilaExtras(listOf("Quiz me"), quiz, ChatCards("SQL", listOf(DraftCard("q", "a\nb")), 0, 0), ChatLink("Open", "voyage_roadmap/3"), listOf(ChatUndo("water", 9_000_000_000L)))
        assertEquals(all, NilaExtras.decode(all.encode()))
        assertEquals("", NilaExtras().encode())
        assertEquals(NilaExtras(), NilaExtras.decode("not json"))
        assertTrue(quiz.finished)
        assertEquals(1, quiz.correct)
    }

    @Test
    fun theSuggestionLineBecomesChips() {
        assertEquals("Drink up!" to listOf("Drank 250 ml", "Quiz me on SQL"), NilaExtras.splitSuggestions("Drink up!\n\nNEXT: Drank 250 ml | \"Quiz me on SQL\""))
        assertEquals("Next: take a walk." to emptyList<String>(), NilaExtras.splitSuggestions("Next: take a walk."))
    }

    private fun said(text: String, user: Boolean = true, footer: String = "") = NilaMessageEntity(threadId = 1, fromUser = user, text = text, footer = footer, sentAtMillis = 0)

    @Test
    fun urgesNeverReachACloudAi() {
        val sent = NilaChat.cloudTurns(
            listOf(said("I had an urge again"), said("Change rooms.", false, "Gemini"), said("explain SQL"), said("SQL is...", false, "Gemini"), said("hi"), said("1 urge won today", false, "Offline · x")), "next"
        )
        assertEquals(listOf("explain SQL", "SQL is...", "hi", "(This reply was written on the phone and is not shared.)", "next"), sent.map { it.text })

        val day = NilaChat.describe(
            DailyLifeSummaryEntity(LocalDate.of(2026, 12, 25), impulseEvents = 4, impulseLapses = 3, shieldHits = 7, topApp = "Reddit", limitedAppMinutes = 55, mealsBought = 6, calories = 1800)
        )
        assertTrue("1800 kcal" in day)
        listOf("Reddit", "urge", "impulse", "7", "55", "bought").forEach { assertFalse("$it in $day", it in day.removePrefix("2026-12-25")) }
    }

    @Test
    fun offlineNilaGreetsByTheMomentAndAdmitsWhatSheCantDo() {
        val day = DailyLifeSummaryEntity(LocalDate.of(2026, 12, 25), sleptMinutes = 430)
        val facts = OfflineFacts(day, Verdict("A strong day.", emptyList(), emptyList(), "Hold."), waterBehindMl = 600)
        val morning = OfflineNila.answer("hi", facts, hour = 8)
        val afternoon = OfflineNila.answer("hi", facts, hour = 15)
        assertTrue(morning, "Good morning" in morning && "7h 10m" in morning)
        assertTrue(afternoon, "600 ml behind" in afternoon)
        assertEquals(OfflineNila.UNSURE, OfflineNila.answer("I had a fight with my friend", facts))
    }
}
