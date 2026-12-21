package com.yearzero.app.feature.finance

import com.yearzero.app.feature.finance.capture.CaptureHealth
import com.yearzero.app.feature.finance.capture.CaptureHealthInput
import com.yearzero.app.feature.finance.capture.CaptureHealthStatus
import com.yearzero.app.feature.finance.capture.CaptureRouteStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptureHealthTest {
    private val configured = CaptureHealthInput(
        enabled = true, selectedNotificationCount = 1, automaticSms = true,
        smsPermissionGranted = true, listenerAccessGranted = true, listenerConnected = true,
        reminderPermissionGranted = true, remindersAllowed = true
    )

    @Test fun masterOffPausesBothSourcesEvenWithPermissions() {
        val health = CaptureHealth.evaluate(configured.copy(enabled = false))
        assertEquals(CaptureHealthStatus.OFF, health.status)
        assertEquals(CaptureRouteStatus.PAUSED, health.notifications)
        assertEquals(CaptureRouteStatus.PAUSED, health.sms)
    }

    @Test fun noConfiguredSourceIsNotReady() {
        val health = CaptureHealth.evaluate(configured.copy(selectedNotificationCount = 0, automaticSms = false))
        assertEquals(CaptureHealthStatus.NO_SOURCES, health.status)
        assertEquals(CaptureRouteStatus.NOT_SELECTED, health.notifications)
        assertEquals(CaptureRouteStatus.NOT_SELECTED, health.sms)
    }

    @Test fun smsAloneDoesNotRequireNotificationListener() {
        val health = CaptureHealth.evaluate(configured.copy(selectedNotificationCount = 0,
            listenerAccessGranted = false, listenerConnected = false))
        assertEquals(CaptureHealthStatus.READY, health.status)
        assertEquals(CaptureRouteStatus.READY, health.sms)
    }

    @Test fun notificationsAloneDoNotRequireSmsPermission() {
        val health = CaptureHealth.evaluate(configured.copy(automaticSms = false, smsPermissionGranted = false))
        assertEquals(CaptureHealthStatus.READY, health.status)
        assertEquals(CaptureRouteStatus.READY, health.notifications)
    }

    @Test fun permissionRevocationOverridesOldConnectionState() {
        val health = CaptureHealth.evaluate(configured.copy(automaticSms = false, listenerAccessGranted = false))
        assertEquals(CaptureHealthStatus.NEEDS_ATTENTION, health.status)
        assertEquals(CaptureRouteStatus.PERMISSION_REQUIRED, health.notifications)
    }

    @Test fun accessGrantIsNotTheSameAsListenerConnection() {
        val health = CaptureHealth.evaluate(configured.copy(automaticSms = false, listenerConnected = false))
        assertEquals(CaptureHealthStatus.NEEDS_ATTENTION, health.status)
        assertEquals(CaptureRouteStatus.WAITING_FOR_CONNECTION, health.notifications)
        assertTrue(health.detail.contains("not connected"))
    }

    @Test fun oneWorkingSourceShowsPartialStatusInsteadOfClaimingCaptureIsOff() {
        val smsWorking = CaptureHealth.evaluate(configured.copy(listenerConnected = false))
        assertEquals(CaptureHealthStatus.PARTIAL, smsWorking.status)
        assertEquals(CaptureRouteStatus.READY, smsWorking.sms)
        assertTrue(smsWorking.detail.contains("Bank SMS setup is ready"))
        val notificationsWorking = CaptureHealth.evaluate(configured.copy(smsPermissionGranted = false))
        assertEquals(CaptureHealthStatus.PARTIAL, notificationsWorking.status)
        assertEquals(CaptureRouteStatus.PERMISSION_REQUIRED, notificationsWorking.sms)
    }

    @Test fun runtimeAndChannelNotificationBlocksDoNotDisableCapture() {
        listOf(configured.copy(reminderPermissionGranted = false), configured.copy(remindersAllowed = false)).forEach { input ->
            val health = CaptureHealth.evaluate(input)
            assertEquals(CaptureHealthStatus.REMINDERS_BLOCKED, health.status)
            assertEquals(CaptureRouteStatus.READY, health.notifications)
            assertEquals(CaptureRouteStatus.READY, health.sms)
        }
    }

    @Test fun partialStatusIncludesBlockedRemindersWithoutHidingSourceFailure() {
        val health = CaptureHealth.evaluate(configured.copy(smsPermissionGranted = false, remindersAllowed = false))
        assertEquals(CaptureHealthStatus.PARTIAL, health.status)
        assertTrue(health.detail.contains("SMS permission is missing"))
        assertTrue(health.detail.contains("reminders are also blocked"))
    }

    @Test fun readyDescribesSetupNotPaymentVerification() {
        val health = CaptureHealth.evaluate(configured)
        assertEquals(CaptureHealthStatus.READY, health.status)
        assertEquals("Capture setup ready", health.title)
        assertTrue(health.detail.contains("need your review"))
    }
}
