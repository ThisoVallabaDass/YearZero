package com.yearzero.app.feature.nila

import com.yearzero.app.feature.nila.data.DailyLifeSummaryEntity
import com.yearzero.app.feature.nila.data.DayBerries
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NilaRulesTest {
    private val date = LocalDate.of(2027, 1, 10)
    private val normal = DailyLifeSummaryEntity(date, sleptMinutes = 430, unlocks = 40, screenMinutes = 180, lateMinutes = 0, waterMl = 2000)
    private val history = (1L..7L).map { normal.copy(logicalDate = date.minusDays(it)) }

    @Test
    fun aGoodDayIsPraisedAndCountsTheWaterStreak() {
        val v = NilaRules.judge(normal.copy(topicsDone = 1), history, live = false)
        assertEquals("A strong day.", v.headline)
        assertTrue(v.helping.any { "8 days running" in it })
        assertTrue(v.hurting.isEmpty())
    }

    @Test
    fun aBadDayNamesWhatWentWrong() {
        val v = NilaRules.judge(
            normal.copy(sleptMinutes = 300, unlocks = 94, screenMinutes = 400, lateMinutes = 135, waterMl = 500, impulseEvents = 2, impulseLapses = 2),
            history, live = false
        )
        assertEquals("This day is drifting off course.", v.headline)
        listOf("5h of sleep", "2h 15m on the phone after bedtime", "94 times; your usual is 40", "500 of 2000 ml", "2 urges won").forEach { part ->
            assertTrue("missing: $part in ${v.hurting}", v.hurting.any { part in it })
        }
    }

    @Test
    fun aRunningDayIsNotBlamedForUnfinishedGoals() {
        val morning = DailyLifeSummaryEntity(date, sleptMinutes = 430, unlocks = 3, screenMinutes = 10, waterMl = 250, topicsOverdue = 1)
        val v = NilaRules.judge(morning, history, live = true, waterBehindMl = 0)
        assertTrue(v.hurting.isEmpty())
        // Few unlocks at 8 am is not an achievement yet.
        assertFalse(v.helping.any { "unlocks" in it })
        assertTrue("roadmap topic" in v.nextStep)
    }

    @Test
    fun nothingIsCalledUsualWithoutEnoughHistory() {
        val v = NilaRules.judge(normal.copy(unlocks = 300, screenMinutes = 900), history.take(2), live = false)
        assertFalse(v.hurting.any { "usual" in it })
    }

    @Test
    fun missingMeasurementsAreNotInvented() {
        val v = NilaRules.judge(DailyLifeSummaryEntity(date), emptyList(), live = true)
        assertEquals("The day is still young.", v.headline)
    }

    @Test
    fun trainingAndFoodCountButAnUnloggedDayIsNotBlamed() {
        val strong = NilaRules.judge(normal.copy(workoutMinutes = 45, cleanMeals = 3, junkMeals = 0, steps = 9_000), history, live = false)
        listOf("Trained for 45m", "9000 steps", "3 clean meals").forEach { part -> assertTrue(part, strong.helping.any { part in it }) }
        val junk = NilaRules.judge(normal.copy(cleanMeals = 1, junkMeals = 2), history, live = false)
        assertTrue(junk.hurting.any { "2 junk meals" in it })
        assertTrue(NilaRules.judge(normal, history, live = false).hurting.isEmpty())
    }

    @Test
    fun chatContextNeverMentionsPrivateRecords() {
        val day = normal.copy(
            impulseEvents = 7, impulseLapses = 6, shieldHits = 9, workoutMinutes = 45, cleanMeals = 1, junkMeals = 2, steps = 9_000,
            mealsBought = 3
        )
        // Food, training and steps are named on the card that asks before anything is shared; the rest never is.
        val shareable = normal.copy(workoutMinutes = 45, cleanMeals = 1, junkMeals = 2, steps = 9_000)
        assertEquals(NilaChat.describe(shareable), NilaChat.describe(day))
        val text = NilaChat.describe(day).lowercase()
        listOf("impulse", "urge", "block", "shield", "bought").forEach { assertFalse(it in text) }
    }

    @Test
    fun mealsBoughtOutCountOnlyFromTwoAndOnlyWhenTheVaultIsUsed() {
        val twice = NilaRules.judge(normal.copy(mealsBought = 2), history, live = true)
        assertTrue(twice.hurting.any { "Bought 2 meals out" in it })
        assertEquals("Eat the next meal at home.", twice.nextStep)
        assertTrue(NilaRules.judge(normal.copy(mealsBought = 1), history, live = false).hurting.isEmpty())
        assertTrue(NilaRules.judge(normal.copy(mealsBought = null), history, live = false).hurting.isEmpty())
    }

    @Test
    fun berryWeekFillsQuietDaysWithZero() {
        val week = NilaRules.berryWeek(date, listOf(DayBerries(date.minusDays(2), 35), DayBerries(date, 10), DayBerries(date.minusDays(9), 99)))
        assertEquals((6L downTo 0L).map { date.minusDays(it) }, week.map { it.date })
        assertEquals(listOf(0, 0, 0, 0, 35, 0, 10), week.map { it.berries })
    }
}
