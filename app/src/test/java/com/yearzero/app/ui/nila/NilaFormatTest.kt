package com.yearzero.app.ui.nila

import com.yearzero.app.feature.nila.Verdict
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NilaFormatTest {
    private fun verdict(good: Int, bad: Int) = Verdict("Headline.", List(good) { "good $it" }, List(bad) { "bad $it" }, "Hold this course.")

    @Test
    fun nilaSleepsUntilTheDayStartsThenFollowsTheVerdict() {
        assertEquals(NilaMood.SLEEPY, moodOf(null))
        assertEquals(NilaMood.CALM, moodOf(verdict(0, 0)))
        assertEquals(NilaMood.HAPPY, moodOf(verdict(2, 0)))
        assertEquals(NilaMood.CONTENT, moodOf(verdict(2, 2)))
        assertEquals(NilaMood.WORRIED, moodOf(verdict(1, 2)))
        assertEquals(NilaMood.WORRIED, moodOf(verdict(0, 1)))
    }

    @Test
    fun headlinesAreCheeredUnlessTheDayIsGoingBadly() {
        assertEquals("A strong day!", spoken("A strong day.", NilaMood.HAPPY))
        assertEquals("More growth than waste!", spoken("More growth than waste.", NilaMood.CONTENT))
        assertEquals("More waste than growth.", spoken("More waste than growth.", NilaMood.WORRIED))
        assertEquals("No full stop", spoken("No full stop", NilaMood.HAPPY))
    }

    @Test
    fun daysAreNamedFriendly() {
        val today = LocalDate.of(2026, 12, 23)
        assertEquals("Today", dayLabel(today, today, Locale.UK))
        assertEquals("Yesterday", dayLabel(today.minusDays(1), today, Locale.UK))
        assertEquals("Mon 21 Dec", dayLabel(today.minusDays(2), today, Locale.UK))
    }

    @Test
    fun agoIsShortAndCountsCalendarDays() {
        val zone = ZoneOffset.UTC
        fun at(day: Int, hour: Int, minute: Int = 0) = ZonedDateTime.of(2026, 12, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli()
        val now = at(23, 15)
        fun ago(then: Long) = ago(then, now, zone, Locale.UK)
        assertEquals("Just now", ago(now - 30_000))
        assertEquals("Just now", ago(now + 60_000))
        assertEquals("5m ago", ago(at(23, 14, 55)))
        assertEquals("14h ago", ago(at(23, 0, 30)))
        assertEquals("Yesterday", ago(at(22, 23, 30)))
        assertEquals("Sat", ago(at(19, 10)))
        assertEquals("10 Dec", ago(at(10, 10)))
        assertEquals("Edited just now", edited(now, now, zone, Locale.UK))
        assertEquals("Edited yesterday", edited(at(22, 9), now, zone, Locale.UK))
        assertEquals("Edited 3h ago", edited(at(23, 12), now, zone, Locale.UK))
    }

    @Test
    fun notePreviewsReadAsPlainText() {
        val body = """
            # Gym plan

            - **Push** day on Monday
            ```kotlin
            val secret = "not shown"
            ```
            > Remember water
        """.trimIndent()
        assertEquals("Gym plan Push day on Monday Remember water", notePreview(body))
        val long = notePreview("word ".repeat(100), maxLength = 20)
        assertTrue(long.endsWith("…"))
        assertTrue(long.length <= 21)
        assertEquals("", notePreview("   \n\n"))
    }
}
