package com.yearzero.app.feature.finance.capture

import android.Manifest
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.yearzero.app.feature.finance.FinancePreferences

enum class CaptureRouteStatus { NOT_SELECTED, PAUSED, PERMISSION_REQUIRED, WAITING_FOR_CONNECTION, READY }
enum class CaptureHealthStatus { OFF, NO_SOURCES, NEEDS_ATTENTION, PARTIAL, REMINDERS_BLOCKED, READY }

data class CaptureHealthInput(
    val enabled: Boolean,
    val selectedNotificationCount: Int,
    val automaticSms: Boolean,
    val smsPermissionGranted: Boolean,
    val listenerAccessGranted: Boolean,
    val listenerConnected: Boolean,
    val reminderPermissionGranted: Boolean,
    val remindersAllowed: Boolean
)

data class CaptureHealthSnapshot(
    val input: CaptureHealthInput,
    val status: CaptureHealthStatus,
    val notifications: CaptureRouteStatus,
    val sms: CaptureRouteStatus,
    val title: String,
    val detail: String
) {
    val actionLabel: String get() = when (status) {
        CaptureHealthStatus.OFF -> "Enable capture"
        CaptureHealthStatus.NO_SOURCES -> "Choose sources"
        CaptureHealthStatus.REMINDERS_BLOCKED -> "Enable reminders"
        CaptureHealthStatus.READY -> "Capture settings"
        else -> "Check capture settings"
    }
    val notificationDetail: String get() = when (notifications) {
        CaptureRouteStatus.NOT_SELECTED -> "No notification apps selected"
        CaptureRouteStatus.PAUSED -> "Paused by the capture switch"
        CaptureRouteStatus.PERMISSION_REQUIRED -> "Allow Android notification access"
        CaptureRouteStatus.WAITING_FOR_CONNECTION -> "Access allowed; waiting for Android to connect"
        CaptureRouteStatus.READY -> "Connected · ${input.selectedNotificationCount} selected ${if (input.selectedNotificationCount == 1) "app" else "apps"}"
    }
    val smsDetail: String get() = when (sms) {
        CaptureRouteStatus.NOT_SELECTED -> "Automatic SMS detection is off"
        CaptureRouteStatus.PAUSED -> "Paused by the capture switch"
        CaptureRouteStatus.PERMISSION_REQUIRED -> "Allow SMS permission to detect new bank messages"
        CaptureRouteStatus.WAITING_FOR_CONNECTION -> "Waiting for Android"
        CaptureRouteStatus.READY -> "SMS permission allowed · ready for new bank messages"
    }
}

/** Reports configuration and the live listener connection, never proof that a payment was captured. */
object CaptureHealth {
    fun hasListenerAccess(context: Context): Boolean = if (Build.VERSION.SDK_INT >= 27) {
        context.getSystemService(NotificationManager::class.java)
            ?.isNotificationListenerAccessGranted(ComponentName(context, PaymentListener::class.java)) == true
    } else NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun read(context: Context, prefs: FinancePreferences, listenerConnected: Boolean): CaptureHealthSnapshot {
        val reminderPermission = Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(
            context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        return evaluate(CaptureHealthInput(
            enabled = prefs.enabled,
            selectedNotificationCount = prefs.selectedPackages().size,
            automaticSms = prefs.automaticSms,
            smsPermissionGranted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) == PackageManager.PERMISSION_GRANTED,
            listenerAccessGranted = hasListenerAccess(context),
            listenerConnected = listenerConnected,
            reminderPermissionGranted = reminderPermission,
            remindersAllowed = PaymentNotifier.canShow(context)
        ))
    }

    fun evaluate(input: CaptureHealthInput): CaptureHealthSnapshot {
        val notifications = when {
            input.selectedNotificationCount <= 0 -> CaptureRouteStatus.NOT_SELECTED
            !input.enabled -> CaptureRouteStatus.PAUSED
            !input.listenerAccessGranted -> CaptureRouteStatus.PERMISSION_REQUIRED
            !input.listenerConnected -> CaptureRouteStatus.WAITING_FOR_CONNECTION
            else -> CaptureRouteStatus.READY
        }
        val sms = when {
            !input.automaticSms -> CaptureRouteStatus.NOT_SELECTED
            !input.enabled -> CaptureRouteStatus.PAUSED
            !input.smsPermissionGranted -> CaptureRouteStatus.PERMISSION_REQUIRED
            else -> CaptureRouteStatus.READY
        }
        val routes = listOf(notifications, sms)
        val ready = routes.any { it == CaptureRouteStatus.READY }
        val broken = routes.any { it == CaptureRouteStatus.PERMISSION_REQUIRED || it == CaptureRouteStatus.WAITING_FOR_CONNECTION }
        val reminders = input.reminderPermissionGranted && input.remindersAllowed
        val status = when {
            !input.enabled -> CaptureHealthStatus.OFF
            input.selectedNotificationCount <= 0 && !input.automaticSms -> CaptureHealthStatus.NO_SOURCES
            !ready -> CaptureHealthStatus.NEEDS_ATTENTION
            broken -> CaptureHealthStatus.PARTIAL
            !reminders -> CaptureHealthStatus.REMINDERS_BLOCKED
            else -> CaptureHealthStatus.READY
        }
        val title = when (status) {
            CaptureHealthStatus.OFF -> "Payment capture is off"
            CaptureHealthStatus.NO_SOURCES -> "Choose a capture source"
            CaptureHealthStatus.NEEDS_ATTENTION -> "Capture needs attention"
            CaptureHealthStatus.PARTIAL -> "One capture source needs attention"
            CaptureHealthStatus.REMINDERS_BLOCKED -> "Review reminders are blocked"
            CaptureHealthStatus.READY -> "Capture setup ready"
        }
        val problems = buildList {
            if (sms == CaptureRouteStatus.PERMISSION_REQUIRED) add("SMS permission is missing.")
            if (notifications == CaptureRouteStatus.PERMISSION_REQUIRED) add("Notification access is missing.")
            if (notifications == CaptureRouteStatus.WAITING_FOR_CONNECTION) add("Android has not connected the notification listener.")
        }.joinToString(" ")
        val detail = when (status) {
            CaptureHealthStatus.OFF -> "New payments will not be detected automatically. Your review inbox is still available."
            CaptureHealthStatus.NO_SOURCES -> "Select a notification app or turn on automatic bank SMS detection."
            CaptureHealthStatus.NEEDS_ATTENTION -> problems
            CaptureHealthStatus.PARTIAL -> {
                val working = if (sms == CaptureRouteStatus.READY) "Bank SMS setup is ready." else "Selected notification apps are connected."
                "$working $problems" + if (!reminders) " Review reminders are also blocked." else ""
            }
            CaptureHealthStatus.REMINDERS_BLOCKED -> "Capture is configured, but Android will not show expense prompts. Detected payments can still appear here."
            CaptureHealthStatus.READY -> "Ready to check supported debit messages. Amounts and categories still need your review."
        }
        return CaptureHealthSnapshot(input, status, notifications, sms, title, detail)
    }
}
