package com.yearzero.app.feature.screenguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ForegroundTrackerTest {
    private val tracker = ForegroundTracker()
    private fun opened(at: Long, pkg: String) = UsageEventLite(at, UsageMath.ACTIVITY_RESUMED, pkg)
    private fun screenOff(at: Long) = UsageEventLite(at, UsageMath.SCREEN_NON_INTERACTIVE, "android")

    @Test
    fun theFirstReadReportsTheAppAlreadyInFront() {
        assertTrue(tracker.update(listOf(opened(1, "home"), opened(2, "insta"))))
        assertEquals("insta", tracker.current)
    }

    @Test
    fun overlappingReadsReportAnOpenOnce() {
        val open = opened(5, "insta")
        assertTrue(tracker.update(listOf(opened(1, "home"), open)))
        assertFalse(tracker.update(listOf(open)))
        assertFalse(tracker.update(emptyList()))
        assertFalse(tracker.update(listOf(open)))
        assertEquals("insta", tracker.current)
    }

    @Test
    fun anotherScreenOfTheSameAppIsTheSameVisit() {
        tracker.update(listOf(opened(1, "insta")))
        assertFalse(tracker.update(listOf(opened(1, "insta"), opened(4, "insta"))))
    }

    @Test
    fun comingBackFromAnotherAppIsANewVisit() {
        tracker.update(listOf(opened(1, "insta")))
        assertTrue(tracker.update(listOf(opened(1, "insta"), opened(2, "home"), opened(3, "insta"))))
        assertEquals("insta", tracker.current)
    }

    @Test
    fun nothingIsInFrontWhileTheScreenIsOff() {
        tracker.update(listOf(opened(1, "insta")))
        assertFalse(tracker.update(listOf(opened(1, "insta"), screenOff(2))))
        assertNull(tracker.current)
        assertTrue(tracker.update(listOf(screenOff(2), opened(9, "insta"))))
        assertEquals("insta", tracker.current)
    }
}
