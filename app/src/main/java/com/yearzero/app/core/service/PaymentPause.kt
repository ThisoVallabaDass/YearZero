package com.yearzero.app.core.service

import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.yearzero.app.R
import com.yearzero.app.core.notifications.Channels
import com.yearzero.app.core.notifications.NotificationIds
import com.yearzero.app.core.notifications.safeNotify
import com.yearzero.app.core.permissions.ShipPermission
import com.yearzero.app.core.permissions.ShipPermissions
import com.yearzero.app.feature.screenguard.UsageEventLite
import com.yearzero.app.feature.screenguard.UsageMath

/**
 * Google Pay refuses payments while a sideloaded accessibility service is enabled, even one that
 * never reads it, so ignoring its events is not enough. The Guardian really turns itself off when
 * such an app opens. Android gives no way to turn it back on from here, so a reminder stays up
 * until the user does.
 */
object PaymentPause {
    /** Only apps known to block payments: each pause costs the user a manual re-enable. */
    private val PACKAGES = setOf("com.google.android.apps.nbu.paisa.user")

    fun requiresPause(pkg: String): Boolean = pkg in PACKAGES

    /** True if a payment app came to the front inside the window these usage events cover. */
    fun openedIn(events: List<UsageEventLite>): Boolean =
        events.any { it.type == UsageMath.ACTIVITY_RESUMED && requiresPause(it.packageName) }

    /**
     * True if a payment app is what the user is in right now. Its unlock prompt belongs to Android
     * Settings, so a payment app that was left for Settings still counts.
     */
    fun isInFront(events: List<UsageEventLite>): Boolean {
        val resumed = events.filter { it.type == UsageMath.ACTIVITY_RESUMED }.map { it.packageName }
        return resumed.lastOrNull { it != SETTINGS }?.let(::requiresPause) ?: false
    }

    private const val SETTINGS = "com.android.settings"

    fun showReminder(context: Context) {
        Channels.createAll(context)
        val openSettings = PendingIntent.getActivity(
            context, NotificationIds.GUARDIAN_PAUSED,
            ShipPermissions.settingsIntent(context, ShipPermission.ACCESSIBILITY),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val text = "App limits and the Impulse Guardian are off so Google Pay works. When you've paid, tap to turn YearZero Guardian back on."
        NotificationManagerCompat.from(context).safeNotify(
            NotificationIds.GUARDIAN_PAUSED,
            NotificationCompat.Builder(context, Channels.GUARDIAN_PAUSED)
                .setSmallIcon(R.drawable.ic_stat_yearzero)
                .setContentTitle("Guardian paused for payment")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setOngoing(true)
                .setContentIntent(openSettings)
                .build()
        )
    }

    fun clearReminder(context: Context) =
        NotificationManagerCompat.from(context).cancel(NotificationIds.GUARDIAN_PAUSED)
}
