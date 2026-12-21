package com.yearzero.app.feature.health

import com.yearzero.app.core.network.LlmJson
import com.yearzero.app.feature.health.data.MealQuality
import com.yearzero.app.feature.health.data.WorkoutSetEntity
import com.yearzero.app.feature.health.data.WorkoutSplit
import com.yearzero.app.feature.learning.SourceText
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthRulesTest {
    /** A Wednesday. */
    private val today = LocalDate.of(2027, 1, 13)
    private fun set(kg: Double, reps: Int, exercise: String = "Bench press") =
        WorkoutSetEntity(sessionId = 1, exercise = exercise, reps = reps, weightKg = kg)

    @Test
    fun aRecordNeedsAnEarlierSessionAndARealImprovement() {
        assertNull("first time is a baseline", HealthRules.record(listOf(set(60.0, 8)), emptyList()))
        assertNull("same again", HealthRules.record(listOf(set(60.0, 8)), listOf(set(60.0, 8))))
        assertNull("more weight, far fewer reps", HealthRules.record(listOf(set(62.5, 3)), listOf(set(60.0, 10))))
        val heavier = HealthRules.record(listOf(set(40.0, 10), set(62.5, 8)), listOf(set(60.0, 8)))
        assertEquals("62.5 kg × 8 (was 60 kg × 8)", heavier?.text)
    }

    @Test
    fun bodyweightRecordsCompareReps() {
        assertNotNull(HealthRules.record(listOf(set(0.0, 12, "Pull-up")), listOf(set(0.0, 10, "Pull-up"))))
        assertNull(HealthRules.record(listOf(set(0.0, 9, "Pull-up")), listOf(set(0.0, 10, "Pull-up"))))
        assertNotNull("added weight", HealthRules.record(listOf(set(5.0, 5, "Pull-up")), listOf(set(0.0, 10, "Pull-up"))))
    }

    @Test
    fun weeksRunMondayToSundayAndTheRunningWeekNeverBreaksTheStreak() {
        val monday = HealthRules.weekStart(today)
        assertEquals(LocalDate.of(2027, 1, 11), monday)
        val lastWeek = listOf(monday.minusDays(7), monday.minusDays(5), monday.minusDays(1))
        val weekBefore = listOf(monday.minusDays(14), monday.minusDays(12), monday.minusDays(8))
        val days = weekBefore + lastWeek + monday
        assertEquals(1, HealthRules.workoutsThisWeek(days, today))
        assertEquals(2, HealthRules.weekStreak(days, 3, today))
        assertEquals(3, HealthRules.weekStreak(days + monday.plusDays(1) + today, 3, today))
        assertEquals("a short week ends it", 0, HealthRules.weekStreak(weekBefore + lastWeek.take(2), 3, today))
        assertEquals("two workouts in one day count once", 1, HealthRules.workoutsThisWeek(listOf(today, today), today))
    }

    @Test
    fun nudgeStaysQuietWhenThereIsNothingToSay() {
        val monday = HealthRules.weekStart(today)
        assertTrue(HealthRules.shouldNudge(listOf(monday), loggedToday = false, target = 3, today = today))
        assertFalse("done or resting today", HealthRules.shouldNudge(emptyList(), loggedToday = true, target = 3, today = today))
        assertFalse("target met", HealthRules.shouldNudge(listOf(monday, monday.plusDays(1)), loggedToday = false, target = 2, today = today))
        assertFalse("turned off", HealthRules.shouldNudge(emptyList(), loggedToday = false, target = 0, today = today))
    }

    @Test
    fun stepsSurviveRestartsWithoutInventingAny() {
        assertEquals(0, HealthRules.stepsSince(null, 48_000))
        assertEquals(250, HealthRules.stepsSince(48_000, 48_250))
        assertEquals("the phone rebooted", 120, HealthRules.stepsSince(48_250, 120))
    }

    @Test
    fun suggestionsPutYourOwnExercisesFirstWithoutRepeats() {
        val list = HealthRules.suggestions(WorkoutSplit.PUSH, listOf("Dips", "bench press"))
        assertEquals(listOf("Dips", "bench press"), list.take(2))
        assertEquals(1, list.count { it.equals("bench press", ignoreCase = true) })
        assertTrue(HealthRules.suggestions(WorkoutSplit.CARDIO, emptyList()).isEmpty())
    }

    @Test
    fun mealEstimatesAreChecked() {
        fun parse(json: String) = HealthRules.parseEstimate(LlmJson.extractObject(json))
        assertEquals(MealEstimate(32, 610, MealQuality.CLEAN), parse("""{"protein_g":32,"calories":610,"quality":"clean"}"""))
        listOf(
            """{"protein_g":200,"calories":300,"quality":"CLEAN"}""",
            """{"protein_g":20,"calories":99999,"quality":"CLEAN"}""",
            """{"protein_g":20,"calories":300,"quality":"GREAT"}""",
            """{"calories":300,"quality":"JUNK"}"""
        ).forEach { bad -> assertThrows(bad, IllegalArgumentException::class.java) { parse(bad) } }
        HealthRules.PRESETS.forEach { assertTrue(it.name, it.proteinG * 4 <= it.calories) }
    }

    @Test
    fun quotedPassagesReadLikeSentences() {
        val chunk = "of plants and algae. === Discovery === It was isolated in 1817. Chlorophyll absorbs blue and red light. It reflects green."
        assertEquals("It was isolated in 1817. Chlorophyll absorbs blue and red light. It reflects green.", SourceText.readable(chunk))
        assertEquals("Chlorophyll absorbs blue and red light. It reflects green.", SourceText.excerpt(chunk, "What is chlorophyll?"))
        assertTrue(SourceText.excerpt("Word ".repeat(300), "nothing", 100).length <= 101)
    }
}
