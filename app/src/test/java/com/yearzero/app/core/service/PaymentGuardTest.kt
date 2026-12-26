package com.yearzero.app.core.service

import com.yearzero.app.core.time.Times
import com.yearzero.app.feature.screenguard.UsageEventLite
import com.yearzero.app.feature.screenguard.UsageMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentGuardTest {
    private val now = 1_000 * Times.HOUR
    private val googlePay = "com.google.android.apps.nbu.paisa.user"

    private fun opened(pkg: String, agoMillis: Long, pin: Boolean = false) =
        UsageEventLite(now - agoMillis, UsageMath.ACTIVITY_RESUMED, pkg, pin)

    private fun isPaying(vararg events: UsageEventLite, upiApps: Set<String> = emptySet()) =
        PaymentGuard.isPaying(events.toList(), now, upiApps)

    @Test
    fun googlePayInFrontIsAPayment() {
        assertEquals(true, isPaying(opened("com.instagram.android", 9_000), opened(googlePay, 5_000)))
    }

    @Test
    fun leavingGooglePayEndsIt() {
        assertEquals(false, isPaying(opened(googlePay, 9_000), opened("com.instagram.android", 5_000)))
    }

    @Test
    fun aPromptShownForGooglePayIsStillAPayment() {
        // Google Pay's fingerprint prompt belongs to Settings.
        assertEquals(true, isPaying(opened(googlePay, 9_000), opened("com.android.settings", 5_000)))
    }

    @Test
    fun aUpiPinCountsInsideAnyAppAndForTwoMinutesAfter() {
        assertEquals(true, isPaying(opened("com.whatsapp", 9_000), opened("com.whatsapp", 5_000, pin = true)))
        assertEquals(true, isPaying(opened("com.whatsapp", 60_000, pin = true), opened("com.instagram.android", 5_000)))
        assertEquals(false, isPaying(opened("com.whatsapp", 3 * Times.MINUTE, pin = true), opened("com.instagram.android", 5_000)))
    }

    @Test
    fun aNewlyInstalledUpiAppIsRecognised() {
        val app = "com.example.newupi"
        assertEquals(false, isPaying(opened(app, 5_000)))
        assertEquals(true, isPaying(opened(app, 5_000), upiApps = setOf(app)))
    }

    @Test
    fun anUnknownAppInFrontIsNotTreatedAsClear() {
        assertNull(isPaying())
        assertNull(isPaying(UsageEventLite(now - 5_000, UsageMath.SCREEN_INTERACTIVE, "android")))
        assertNull(isPaying(opened("com.android.settings", 5_000)))
    }

    @Test
    fun bankAppsArePaymentApps() {
        assertTrue(PaymentGuard.isPaymentApp("com.indianbank.indoasis", emptySet()))
        assertFalse(PaymentGuard.isPaymentApp("com.instagram.android", emptySet()))
    }
}
