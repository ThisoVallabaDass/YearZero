package com.yearzero.app.core.permissions

import android.app.AlarmManager
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat

/** Everything the "Ship Readiness" screen checks (Architecture.md section 7). */
enum class ShipPermission(val title: String, val why: String) {
    NOTIFICATIONS("Notifications", "Water reminders, sleep check-ins and the status card."),
    USAGE_ACCESS("Usage access", "Counts unlocks and screen time, enforces app limits, infers your sleep and keeps popups off payment apps."),
    OVERLAY("Display over other apps", "Lets app limits and the water takeover cover the app you're in. They never cover a payment app."),
    FULL_SCREEN("Full-screen alerts", "Shows the water takeover even when the phone is locked."),
    EXACT_ALARMS("Exact alarms", "Fires water reminders on time."),
    BATTERY("Ignore battery optimisation", "Stops ColorOS from closing YearZero in the background, which would switch off app limits and reminders.")
}

object ShipPermissions {

    fun isGranted(context: Context, permission: ShipPermission): Boolean = when (permission) {
        ShipPermission.NOTIFICATIONS -> NotificationManagerCompat.from(context).areNotificationsEnabled()
        ShipPermission.USAGE_ACCESS -> hasUsageAccess(context)
        ShipPermission.OVERLAY -> Settings.canDrawOverlays(context)
        ShipPermission.FULL_SCREEN ->
            Build.VERSION.SDK_INT < 34 || context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
        ShipPermission.EXACT_ALARMS ->
            Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
        ShipPermission.BATTERY ->
            context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
    }

    fun settingsIntent(context: Context, permission: ShipPermission): Intent {
        val pkg = Uri.parse("package:" + context.packageName)
        val intent = when (permission) {
            ShipPermission.NOTIFICATIONS -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            ShipPermission.USAGE_ACCESS -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
            ShipPermission.OVERLAY -> Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, pkg)
            ShipPermission.FULL_SCREEN ->
                if (Build.VERSION.SDK_INT >= 34) Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, pkg)
                else appDetails(context)
            ShipPermission.EXACT_ALARMS ->
                if (Build.VERSION.SDK_INT >= 31) Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, pkg)
                else appDetails(context)
            ShipPermission.BATTERY -> Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, pkg)
        }
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun appDetails(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun hasUsageAccess(context: Context): Boolean {
        val appOps = context.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
