package com.yearzero.app.feature.nila

import com.yearzero.app.core.network.AI_NOT_SET_UP
import com.yearzero.app.core.network.AI_OFF_BY_CHOICE
import com.yearzero.app.core.time.Times
import com.yearzero.app.feature.nila.OfflineNila.Topic
import com.yearzero.app.feature.nila.data.DailyLifeSummaryEntity
import com.yearzero.app.feature.nila.data.NilaMessageEntity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineNilaTest {
    private val date = LocalDate.of(2026, 12, 23)
    private fun day(block: DailyLifeSummaryEntity.() -> DailyLifeSummaryEntity = { this }) = DailyLifeSummaryEntity(logicalDate = date).block()
    private val verdict = Verdict("More growth than waste.", listOf("Slept 7h 30m."), listOf("Only 2 unlocks."), "Drink 300 ml now.")
    private fun facts(today: DailyLifeSummaryEntity? = day(), verdict: Verdict? = this.verdict, behind: Int = 0, total: Int = 0) =
        OfflineFacts(today, if (today == null) null else verdict, waterBehindMl = behind, totalBerries = total)

    @Test
    fun theFooterOnlyGivesAReasonWhenTheAiFailed() {
        assertEquals("Offline", NilaChat.footerLabel("Offline · $AI_OFF_BY_CHOICE"))
        assertEquals("Offline", NilaChat.footerLabel("Offline · $AI_NOT_SET_UP"))
        assertEquals("Offline · Gemini: quota reached", NilaChat.footerLabel("Offline · Gemini: quota reached"))
        assertEquals("Gemini", NilaChat.footerLabel("Gemini"))
        // The shorter label is only for show: the stored reply still never goes to a provider.
        val reply = NilaMessageEntity(threadId = 1, fromUser = false, text = "Slept 5h", footer = "Offline · $AI_OFF_BY_CHOICE", sentAtMillis = 0)
        assertFalse("Slept" in NilaChat.sendable(reply))
    }

    @Test
    fun questionsAreSortedByWhatTheyAskAbout() {
        mapOf(
            "Help me sleep better tonight" to Topic.SLEEP,
            "How much water have I had?" to Topic.WATER,
            "How is my screen time today?" to Topic.SCREEN,
            "Should I study or go to the gym?" to Topic.STUDY,
            "How many steps did I walk?" to Topic.TRAINING,
            "What are my next steps?" to Topic.DAY,
            "What should I do next?" to Topic.DAY,
            "How is my day going?" to Topic.DAY,
            "I ate junk food again" to Topic.FOOD,
            "Any urges today?" to Topic.URGES,
            "How many berries do I have?" to Topic.BERRIES,
            "thanks!" to Topic.THANKS,
            "Hey Nila" to Topic.GREETING,
            // Words inside other words, and everyday phrases, are not topics.
            "I'm so happy" to Topic.DAY,
            "Of course" to Topic.DAY,
            "What's the point?" to Topic.DAY
        ).forEach { (question, topic) -> assertEquals(question, topic, OfflineNila.topicOf(question)) }
    }

    @Test
    fun beforeTheDayStartsSheSaysHowToStartIt() {
        val reply = OfflineNila.answer("How much water have I had?", facts(today = null))
        assertEquals(OfflineNila.NOT_STARTED, reply)
        assertTrue(OfflineNila.answer("berries?", facts(today = null, total = 40)).startsWith("You've earned 0 berries today and 40 in all."))
    }

    @Test
    fun waterAnswersWithTheCountAndThePace() {
        val reply = OfflineNila.answer("Water check", facts(day { copy(waterMl = 750, waterGoalMl = 2000) }, behind = 600))
        assertTrue(reply, "You've had 750 of 2000 ml since you woke." in reply)
        assertTrue(reply, "drink 500 ml now" in reply)
        val done = OfflineNila.answer("water", facts(day { copy(waterMl = 2100, waterGoalMl = 2000) }))
        assertTrue(done, "Goal reached" in done)
    }

    @Test
    fun sleepUsesLastNightAndTheBedtime() {
        val reply = OfflineNila.answer("I'm tired", facts(day { copy(sleptMinutes = 330, lateMinutes = 45) }))
        assertTrue(reply, "only 5h 30m" in reply)
        assertTrue(reply, "45m on the phone since bedtime" in reply)
        assertTrue(reply, Times.formatMinuteOfDay(23 * 60) in reply)
        val unknown = OfflineNila.answer("how did I sleep", facts(day()))
        assertTrue(unknown, "couldn't tell when you fell asleep" in unknown)
    }

    @Test
    fun screenTimeNeedsUsageAccessThenGivesDetail() {
        assertTrue("usage access" in OfflineNila.answer("screen time?", facts(day())))
        val reply = OfflineNila.answer("screen time?", facts(day { copy(screenMinutes = 135, unlocks = 40, topApp = "YouTube", topAppMinutes = 50) }))
        assertTrue(reply, "2h 15m over 40 unlocks." in reply)
        assertTrue(reply, "Most of it went to YouTube (50m)." in reply)
    }

    @Test
    fun trainingFoodStudyAndUrgesReadTheirOwnRecords() {
        val training = OfflineNila.answer("gym today?", facts(day { copy(steps = 9000) }))
        assertTrue(training, "No training logged today" in training)
        assertTrue(training, "9000 steps so far, past the 8000 mark." in training)
        val food = OfflineNila.answer("what did I eat", facts(day { copy(cleanMeals = 1, junkMeals = 2, mealsBought = 2) }))
        assertTrue(food, "1 clean meal and 2 junk meals." in food)
        assertTrue(food, "Try eating the next one at home." in food)
        val study = OfflineNila.answer("roadmap?", facts(day { copy(topicsDone = 1, topicsOverdue = 2) }))
        assertTrue(study, "finished 1 roadmap topic today" in study)
        assertTrue(study, "2 topics are waiting" in study)
        // Asked for help, she gives some even when nothing is due.
        assertTrue("What helps most" in OfflineNila.answer("any tips for studying", facts()))
        val urges = OfflineNila.answer("urges", facts(day { copy(impulseEvents = 3) }))
        assertTrue(urges, "steered away from 3 urges" in urges)
    }

    @Test
    fun theWholeDayListsTheVerdict() {
        val reply = OfflineNila.answer("How is my day going?", facts())
        assertEquals("More growth than waste.\n+ Slept 7h 30m.\n– Only 2 unlocks.\n\nNext: Drink 300 ml now.", reply)
    }

    @Test
    fun aFailedConnectionIsMentionedAndNotesAreQuoted() {
        val f = facts().copy(passage = "Captain's Log: Gym plan" to "Push day on Monday")
        val reply = OfflineNila.answer("gym plan", f, lead = "I couldn't reach the AI just now.")
        assertTrue(reply.startsWith("I couldn't reach the AI just now.\n\n"))
        assertTrue(reply.endsWith("From Captain's Log: Gym plan:\nPush day on Monday"))
        assertFalse(OfflineNila.answer("hi", facts()).contains("couldn't reach"))
    }
}
