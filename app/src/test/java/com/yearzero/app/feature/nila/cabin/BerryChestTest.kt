package com.yearzero.app.feature.nila.cabin

import com.yearzero.app.feature.nila.data.BountySource
import com.yearzero.app.feature.nila.data.DailyLifeSummaryEntity
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class BerryChestTest {
    private val day = DailyLifeSummaryEntity(LocalDate.of(2027, 1, 1), waterMl = 750, waterGoalMl = 2000, sleptMinutes = 430)

    @Test fun everyWayToEarnIsListedOnce() {
        val all = efforts(emptyMap(), null)
        assertEquals(BountySource.entries.toSet(), all.map { it.source }.toSet())
        assertEquals(all.size, all.map { it.source }.distinct().size)
        assertTrue(all.all { it.today == 0 && it.pays.startsWith("+") })
    }

    @Test fun showsWhatTodayHasPaidAndWhatIsStillOpen() {
        val rows = efforts(mapOf(BountySource.TOPIC to 80), day).associateBy { it.source }
        assertEquals(80, rows.getValue(BountySource.TOPIC).today)
        assertEquals("750 of 2000 ml so far", rows.getValue(BountySource.WATER).note)
        assertEquals("Slept 7h 10m, paid when the day ends", rows.getValue(BountySource.SLEEP).note)
        val reached = efforts(emptyMap(), day.copy(waterMl = 2000)).first { it.source == BountySource.WATER }
        assertEquals("Goal reached, paid when the day ends", reached.note)
    }

    @Test fun anUrgeGivenInToIsNotPromisedAPayment() {
        fun note(events: Int, lapses: Int) = efforts(emptyMap(), day.copy(impulseEvents = events, impulseLapses = lapses)).first { it.source == BountySource.CLEAN_DAY }.note
        assertEquals("Holding so far, paid when the day ends", note(2, 0))
        assertEquals("Tomorrow is a new day", note(2, 1))
    }

    @Test fun theJournalLeavesOutWhatWasNotMeasured() {
        assertEquals(listOf(Measure.SLEEP, Measure.WATER), readings(day).map { it.measure })
        assertEquals(1f, readings(day).first().filled)
        assertEquals(.375f, readings(day)[1].filled!!, .001f)
        // A goal of nothing must not divide by zero.
        assertNull(readings(day.copy(waterGoalMl = 0))[1].filled)
        assertEquals(Measure.entries, readings(day.copy(steps = 9000, workoutMinutes = 40, calories = 1800, topicsDone = 1, screenMinutes = 90, unlocks = 30)).map { it.measure })
    }
}
