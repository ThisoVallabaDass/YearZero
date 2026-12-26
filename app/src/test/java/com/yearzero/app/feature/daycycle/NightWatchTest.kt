package com.yearzero.app.feature.daycycle

import com.yearzero.app.feature.screenguard.UsageEventLite
import org.junit.Assert.*
import org.junit.Test

class NightWatchTest {
    private val min = 60_000L
    private fun at(m: Int, type: Int, pkg: String = "") = UsageEventLite(m * min, type, pkg)
    private fun night(now: Int, vararg e: UsageEventLite) = NightWatch.evaluate(
        listOf(at(-5, 16)) + e, 0L, 360 * min, now * min)!!

    @Test fun noDataNoEstimate() {
        assertNull(NightWatch.evaluate(emptyList(), 0, 360 * min, 545 * min))
    }
    @Test fun backdatesAndShiftsForecast() {
        assertNull(night(19).bedtime)
        assertEquals(0L, night(20).bedtime)
        for (hours in 0..3) {
            val report = night(hours * 60 + 20, at(-2, 18), at(hours * 60, 16))
            assertEquals((9 + hours) * 60 * min, report.expectedWake)
        }
    }
    @Test fun notificationAndTwoMinuteCheckDoNotReset() {
        val r = night(50, at(25,15), at(26,16), at(37,18), at(37,18), at(39,16))
        assertEquals(1, r.checks)
        assertEquals(0, r.resets)
        assertEquals(0L, r.bedtime)
        assertEquals(37 * min, r.longestQuiet)
        assertEquals(48 * min, r.quietTotal)
    }
    @Test fun longerUnlockResetsAtNextLock() {
        val e = at(37, 18)
        assertNull(night(40, e).bedtime)
        val r = night(60, e, at(40,16))
        assertEquals(40 * min, r.bedtime)
        assertEquals(1, r.resets)
    }
    @Test fun shortDistractionsRestartImmediately() {
        for (pkg in listOf("com.instagram.android", "com.android.chrome", "com.google.android.youtube")) {
            val r = night(40, at(37,18), at(37,1,pkg), at(38,16))
            assertNull(r.bedtime)
            assertEquals(1, r.resets)
            assertEquals(0, r.checks)
        }
    }
    @Test fun callThenShortCheckThenWake() {
        val r = night(543, at(37,18), at(38,1,"com.google.android.dialer"), at(75,16),
            at(360,18), at(361,16), at(540,18))
        assertEquals(1, r.calls)
        assertEquals(1, r.checks)
        assertEquals(0, r.resets)
        assertEquals(540 * min, r.wake)
        assertEquals(0L, r.bedtime)
    }
    @Test fun appCanResumeBeforeUnlockWithoutCountingLockScreenAlone() {
        val r = night(85, at(35,1,"com.android.incallui"), at(37,18), at(55,16),
            at(59,1,"com.android.chrome"), at(60,16))
        assertEquals(1, r.calls)
        assertEquals(0, r.resets)
        val app = night(60, at(36,1,"com.android.chrome"), at(37,18), at(38,16))
        assertEquals(1, app.resets)
        assertEquals(38 * min, app.bedtime)
    }
    @Test fun noWakeFromForecastOrShortMorningCheck() {
        assertNull(night(600).wake)
        assertNull(night(600, at(540,18), at(541,16)).wake)
        assertNull(night(542, at(540,18)).wake)
        assertNull(night(370, at(360,18)).wake)
    }

    /** 26 December 2026: locked 00:28, two glances at six, up at 07:27 after 6 h 59 min. It was thrown away. */
    @Test fun aNightJustUnderSevenHoursCounts() {
        val e = arrayOf(at(-2,18), at(149,16), at(478,18), at(479,16), at(499,18), at(500,16), at(567,18))
        assertNull(night(590, *e).wake)
        val r = night(600, *e)
        assertEquals(149 * min, r.bedtime)
        assertEquals(567 * min, r.wake)
        assertEquals(2, r.checks)
        assertEquals(0, r.resets)
    }
    @Test fun aShortNightStartsTheDayAfterHalfAnHourOfUseInAll() {
        // Bed at midnight, up at five; a shower in between does not move the time of waking.
        val e = arrayOf(at(-2,18), at(120,16), at(420,18), at(435,16), at(465,18))
        assertNull(night(475, *e).wake)
        val r = night(480, *e)
        assertEquals(120 * min, r.bedtime)
        assertEquals(420 * min, r.wake)
    }
    @Test fun goingBackToBedKeepsTheNightGoing() {
        val e = arrayOf(at(-2,18), at(120,16), at(420,18), at(430,16), at(530,18))
        assertNull(night(500, *e).wake)
        val r = night(565, *e)
        assertEquals(120 * min, r.bedtime)
        assertEquals(530 * min, r.wake)
    }
    @Test fun aMorningGlanceAtAnAppDoesNotUndoTheNight() {
        val r = night(600, at(-2,18), at(120,16), at(400,18), at(400,1,"com.instagram.android"), at(401,16), at(550,18))
        assertEquals(120 * min, r.bedtime)
        assertEquals(550 * min, r.wake)
        assertEquals(0, r.resets)
    }
    @Test fun beforeFourTheClockStillRestarts() {
        val r = night(400, at(0,16), at(200,18), at(210,16))
        assertEquals(210 * min, r.bedtime)
        assertEquals(1, r.resets)
    }
}
