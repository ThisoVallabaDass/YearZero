package com.yearzero.app.core.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.app.Notification
import androidx.core.app.NotificationManagerCompat
import com.yearzero.app.MainActivity

object Channels {
    const val GUARDIAN = "guardian_status"
    const val HYDRATION = "hydration_reminders"
    const val TAKEOVER = "hydration_takeover"
    const val SLEEP = "sleep_prompts"
    const val GUARDIAN_PAUSED = "guardian_paused"
    const val STUDY = "study_ping"
    const val GYM = "gym_nudge"
    const val PAYMENTS = "payment_review"
    const val BILLS = "bills_due"

    fun createAll(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannels(
            listOf(
                NotificationChannel(GUARDIAN, "Guardian status", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "Silent always-on card with today's water and unlocks."
                    setShowBadge(false)
                },
                NotificationChannel(HYDRATION, "Water reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Reminders to reach 2 litres, with one-tap logging."
                },
                NotificationChannel(TAKEOVER, "Water takeover", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Full-screen water alert when you fall far behind."
                },
                NotificationChannel(SLEEP, "Sleep check-in", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Morning prompt to confirm how long you slept."
                },
                NotificationChannel(GUARDIAN_PAUSED, "Guardian paused", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "Reminder to turn the Guardian back on after a payment."
                },
                NotificationChannel(STUDY, "Daily topic", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Today's roadmap topic and cards due for review."
                },
                NotificationChannel(GYM, "Gym nudge", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "One reminder a day while your weekly workouts are unfinished."
                },
                NotificationChannel(PAYMENTS, "Payments to review", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Asks what a newly detected payment was for."
                    lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                },
                NotificationChannel(BILLS, "Bills due", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "One reminder a day while a recurring bill is waiting."
                    lockscreenVisibility = Notification.VISIBILITY_PRIVATE
                }
            )
        )
    }
}

object NotificationIds {
    const val GUARDIAN = 1001
    const val HYDRATION = 1002
    const val TAKEOVER = 1003
    const val SLEEP = 1004
    const val GUARDIAN_PAUSED = 1005
    const val STUDY = 1006
    const val GYM = 1007
    /** Payments use one tag each. */
    const val PAYMENT = 1008
    const val BILLS = 1009
}

/** Tabs that notifications and popups can open. */
object OpenTab {
    const val EXTRA = "com.yearzero.app.OPEN_TAB"
    const val DECK = "deck"
    const val VOYAGE = "voyage"
    const val DISCIPLINE = "discipline"
    /** Gym & food, a sub-screen of Discipline. */
    const val HEALTH = "discipline_health"
    /** Sub-screens of the Vault. */
    const val VAULT_REVIEW = "vault_review"
    const val VAULT_HISTORY = "vault_history"
    const val VAULT_BILLS = "vault_bills"

    /** Opens the review inbox at one payment. */
    fun review(paymentId: String): String = "$VAULT_REVIEW?payment=$paymentId"
    private val REVIEW = Regex("$VAULT_REVIEW(\\?payment=[0-9a-fA-F-]{1,100})?")

    /** Any app may start MainActivity, so only known screens are accepted. */
    fun isVaultScreen(tab: String): Boolean = tab == VAULT_HISTORY || tab == VAULT_BILLS || REVIEW.matches(tab)

    fun intent(context: Context, tab: String): Intent =
        Intent(context, MainActivity::class.java)
            .putExtra(EXTRA, tab)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    fun pending(context: Context, tab: String, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(
            context, requestCode, intent(context, tab),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
}

/** Posts only when the user allows notifications; never throws. */
fun NotificationManagerCompat.safeNotify(id: Int, notification: Notification) {
    if (!areNotificationsEnabled()) return
    try {
        notify(id, notification)
    } catch (_: SecurityException) {
    }
}
