package com.yearzero.app.core.service

import com.yearzero.app.feature.screenguard.UsageEventLite
import com.yearzero.app.feature.screenguard.UsageMath
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentPauseTest {
    private val gpay = "com.google.android.apps.nbu.paisa.user"
    private var clock = 0L
    private fun resumed(pkg: String) = UsageEventLite(clock++, UsageMath.ACTIVITY_RESUMED, pkg)
    private fun paused(pkg: String) = UsageEventLite(clock++, UsageMath.ACTIVITY_PAUSED, pkg)

    @Test
    fun openingGooglePayIsNoticedEvenAfterItsUnlockPromptCoversIt() {
        val events = listOf(resumed("launcher"), paused("launcher"), resumed(gpay), paused(gpay), resumed("com.android.settings"))
        assertTrue(PaymentPause.openedIn(events))
        assertTrue(PaymentPause.isInFront(events))
    }

    @Test
    fun leavingGooglePayEndsThePayment() {
        val events = listOf(resumed(gpay), paused(gpay), resumed("launcher"))
        assertFalse(PaymentPause.isInFront(events))
    }

    @Test
    fun otherAppsNeverPauseTheGuardian() {
        val events = listOf(resumed("launcher"), paused(gpay), resumed("com.instagram.android"))
        assertFalse(PaymentPause.openedIn(events))
        assertFalse(PaymentPause.isInFront(events))
        assertFalse(PaymentPause.isInFront(emptyList()))
    }
}
