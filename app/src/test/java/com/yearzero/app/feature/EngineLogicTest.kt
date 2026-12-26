package com.yearzero.app.feature

import com.yearzero.app.feature.daycycle.BedtimeWindow
import com.yearzero.app.feature.daycycle.ScreenStateEvent
import com.yearzero.app.feature.daycycle.SleepInference
import com.yearzero.app.feature.hydration.HydrationPacer
import com.yearzero.app.feature.screenguard.AppRules
import com.yearzero.app.feature.screenguard.RuleDecision
import com.yearzero.app.feature.screenguard.UsageEventLite
import com.yearzero.app.feature.screenguard.UsageMath
import com.yearzero.app.feature.screenguard.data.AppRestrictionRuleEntity
import com.yearzero.app.feature.screenguard.data.BlockReason
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineLogicTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(d: Int, h: Int, m: Int = 0) = ZonedDateTime.of(2027, 1, d, h, m, 0, 0, zone).toInstant().toEpochMilli()
    private val min = 60_000L

    // --- Sleep inference ---

    @Test
    fun sleepIsTheLongestScreenOffGapAndIgnoresShortBlips() {
        val events = listOf(
            ScreenStateEvent(at(1, 21), true),
            ScreenStateEvent(at(1, 23, 50), false),   // lights out
            ScreenStateEvent(at(2, 3, 0), true),      // checks the time
            ScreenStateEvent(at(2, 3, 1), false),
            ScreenStateEvent(at(2, 7, 0), true),      // wakes
            ScreenStateEvent(at(2, 7, 30), false),
            ScreenStateEvent(at(2, 8, 0), true)
        )
        val guess = SleepInference.longestSleep(events, at(1, 20), at(2, 8, 5))
        assertNotNull(guess)
        assertEquals(at(1, 23, 50), guess!!.sleepStartMillis)
        assertEquals(at(2, 7, 0), guess.wakeAtMillis)
    }

    @Test
    fun noSleepGuessForShortNights() {
        val events = listOf(ScreenStateEvent(at(2, 2), false), ScreenStateEvent(at(2, 3), true))
        assertNull(SleepInference.longestSleep(events, at(1, 20), at(2, 9)))
    }

    // --- Usage maths ---

    @Test
    fun foregroundTimeIsClippedAndClosedByScreenOff() {
        val events = listOf(
            UsageEventLite(at(2, 9, 50), UsageMath.ACTIVITY_RESUMED, "insta"),   // before window
            UsageEventLite(at(2, 10, 10), UsageMath.ACTIVITY_PAUSED, "insta"),
            UsageEventLite(at(2, 10, 10), UsageMath.ACTIVITY_RESUMED, "yt"),
            UsageEventLite(at(2, 10, 30), UsageMath.SCREEN_NON_INTERACTIVE, "android"),
            UsageEventLite(at(2, 11, 0), UsageMath.ACTIVITY_RESUMED, "insta")     // still open at "now"
        )
        val totals = UsageMath.foregroundByPackage(events, at(2, 10), at(2, 11, 5))
        assertEquals(15 * min, totals["insta"])   // 10:00–10:10 + 11:00–11:05
        assertEquals(20 * min, totals["yt"])
    }

    @Test
    fun movingBetweenScreensOfOneAppKeepsCounting() {
        val stopped = 23   // UsageEvents.Event.ACTIVITY_STOPPED
        val events = listOf(
            UsageEventLite(at(2, 10, 0), UsageMath.ACTIVITY_RESUMED, "insta"),
            UsageEventLite(at(2, 10, 1), UsageMath.ACTIVITY_PAUSED, "insta"),
            UsageEventLite(at(2, 10, 1), UsageMath.ACTIVITY_RESUMED, "insta"),   // its next screen
            UsageEventLite(at(2, 10, 1) + 500, stopped, "insta"),                // the first screen, late
            UsageEventLite(at(2, 10, 20), UsageMath.ACTIVITY_PAUSED, "insta"),
            UsageEventLite(at(2, 10, 20), UsageMath.ACTIVITY_RESUMED, "home"),
            UsageEventLite(at(2, 10, 20) + 500, stopped, "insta")
        )
        assertEquals(20 * min, UsageMath.foregroundByPackage(events, at(2, 10), at(2, 11))["insta"])
    }

    @Test
    fun launchesCountReturnsAfterOtherAppsOrScreenOff() {
        val events = listOf(
            UsageEventLite(at(2, 10, 0), UsageMath.ACTIVITY_RESUMED, "insta"),
            UsageEventLite(at(2, 10, 1), UsageMath.ACTIVITY_RESUMED, "insta"),    // second activity, same visit
            UsageEventLite(at(2, 10, 2), UsageMath.ACTIVITY_RESUMED, "chat"),
            UsageEventLite(at(2, 10, 3), UsageMath.ACTIVITY_RESUMED, "insta"),
            UsageEventLite(at(2, 10, 4), UsageMath.SCREEN_NON_INTERACTIVE, "android"),
            UsageEventLite(at(2, 10, 9), UsageMath.ACTIVITY_RESUMED, "insta")
        )
        assertEquals(3, UsageMath.launches(events, "insta", at(2, 10), at(2, 11)))
    }

    @Test
    fun summaryCountsUnlocksAndScreenTime() {
        val events = listOf(
            UsageEventLite(at(2, 10, 0), UsageMath.SCREEN_INTERACTIVE, "android"),
            UsageEventLite(at(2, 10, 0), UsageMath.KEYGUARD_HIDDEN, "android"),
            UsageEventLite(at(2, 10, 20), UsageMath.SCREEN_NON_INTERACTIVE, "android"),
            UsageEventLite(at(2, 11, 0), UsageMath.SCREEN_INTERACTIVE, "android"),
            UsageEventLite(at(2, 11, 0), UsageMath.KEYGUARD_HIDDEN, "android")
        )
        val s = UsageMath.summarize(events, at(2, 9), at(2, 11, 10), ignore = setOf("android"))
        assertEquals(2, s.unlocks)
        assertEquals(2, s.screenOns)
        assertEquals(30 * min, s.screenOnMillis)
    }

    // --- App rules ---

    private val bedtime = BedtimeWindow(23 * 60, 6 * 60)
    private val insta = AppRestrictionRuleEntity("insta", "Instagram", dailyLimitMinutes = 30, maxOpensPerHour = 5, blockDuringBedtime = true)

    @Test
    fun bedtimeLockBlocksAcrossMidnight() {
        assertTrue(bedtime.contains(23 * 60 + 30))
        assertTrue(bedtime.contains(2 * 60))
        assertFalse(bedtime.contains(12 * 60))
        assertEquals(RuleDecision.Block(BlockReason.BEDTIME), AppRules.decide(insta, 0, 0, 1 * 60, bedtime))
    }

    @Test
    fun dailyLimitBlocksAndOtherwiseRechecksWhenDue() {
        assertEquals(RuleDecision.Block(BlockReason.DAILY_LIMIT), AppRules.decide(insta, 30 * min, 0, 12 * 60, bedtime))
        val allow = AppRules.decide(insta, 20 * min, 0, 12 * 60, bedtime)
        assertEquals(RuleDecision.Allow(10 * min), allow)
    }

    @Test
    fun openBurstBlocks() {
        assertEquals(RuleDecision.Block(BlockReason.OPEN_BURST), AppRules.decide(insta, 0, 6, 12 * 60, bedtime))
        assertTrue(AppRules.decide(insta, 0, 5, 12 * 60, bedtime) is RuleDecision.Allow)
    }

    @Test
    fun theFourthOpenIsBlockedAsSoonAsItIsInTheLog() {
        val rule = insta.copy(maxOpensPerHour = 3)
        val log = listOf(0, 10, 20, 30).flatMap { minute ->
            listOf(
                UsageEventLite(at(2, 10, minute), UsageMath.ACTIVITY_RESUMED, "insta"),
                UsageEventLite(at(2, 10, minute + 5), UsageMath.ACTIVITY_RESUMED, "home")
            )
        }
        fun decideAt(now: Long) =
            AppRules.decide(rule, 0, UsageMath.launches(log, "insta", now - 60 * min, now), 10 * 60, bedtime)
        assertTrue(decideAt(at(2, 10, 20)) is RuleDecision.Allow)
        assertEquals(RuleDecision.Block(BlockReason.OPEN_BURST), decideAt(at(2, 10, 30)))
    }

    // --- Hydration pacing ---

    @Test
    fun waterPaceIsLinearUntilAnHourBeforeBed() {
        val wake = at(2, 7)
        val bed = HydrationPacer.bedtimeAfter(wake, 23 * 60, zone)
        assertEquals(at(2, 23), bed)
        // Drinking window 07:00–22:00 (15 h); at 14:30 half the goal is due.
        assertEquals(1000, HydrationPacer.expectedByNow(2000, wake, bed, at(2, 14, 30)))
        assertEquals(2000, HydrationPacer.expectedByNow(2000, wake, bed, at(2, 22, 30)))
        assertEquals(0, HydrationPacer.expectedByNow(2000, wake, bed, wake))
    }

    @Test
    fun bedtimeAfterMidnightRollsToNextDay() {
        assertEquals(at(3, 0, 30), HydrationPacer.bedtimeAfter(at(2, 7), 30, zone))
    }

    @Test
    fun takeoverRules() {
        assertFalse(HydrationPacer.shouldTakeover(300, 1))
        assertTrue(HydrationPacer.shouldTakeover(450, 0))
        assertTrue(HydrationPacer.shouldTakeover(150, 2))
    }
}
