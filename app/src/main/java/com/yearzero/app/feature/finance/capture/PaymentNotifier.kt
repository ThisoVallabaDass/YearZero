package com.yearzero.app.feature.finance.capture

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.yearzero.app.R
import com.yearzero.app.core.notifications.Channels
import com.yearzero.app.core.notifications.NotificationIds
import com.yearzero.app.core.notifications.OpenTab
import com.yearzero.app.core.notifications.safeNotify
import com.yearzero.app.core.time.Times
import com.yearzero.app.feature.finance.FinancePreferences
import com.yearzero.app.feature.finance.FinanceRepository
import com.yearzero.app.feature.finance.data.PendingUpiEntity
import com.yearzero.app.feature.finance.data.TransactionType
import com.yearzero.app.feature.finance.domain.MoneyMath
import java.time.LocalDate

/** Alerts about detected payments. Amounts are hidden on the lock screen. */
object PaymentNotifier {
    private const val PREVIEW = "preview"

    fun canShow(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        return manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(Channels.PAYMENTS)?.importance != NotificationManager.IMPORTANCE_NONE
    }

    fun review(context: Context, item: PendingUpiEntity, meal: String?) {
        val amount = item.amountPaise?.let(MoneyMath::format)
        val income = item.type == TransactionType.INCOME
        val body = when {
            income -> "${amount?.plus(" received. ").orEmpty()}Choose an income category, then confirm."
            meal != null -> "${amount?.plus(" payment. ").orEmpty()}Possible ${meal.lowercase()}. Tap to review."
            else -> "${amount?.plus(" payment. ").orEmpty()}Choose a category, then confirm the expense."
        }
        val open = OpenTab.pending(context, OpenTab.review(item.id), item.id.hashCode())
        post(context, item.id, if (income) "Review incoming money" else "What was this payment for?", body, open, NotificationCompat.PRIORITY_HIGH)
    }

    /** Confirms an expense that was categorized and saved without asking. */
    fun saved(context: Context, item: PendingUpiEntity, saved: AutoSaved) {
        val body = "${item.payee?.let { "$it · " }.orEmpty()}Saved to ${saved.categoryLabel}. Tap to change it in History."
        val open = OpenTab.pending(context, OpenTab.VAULT_HISTORY, 7001)
        post(context, "saved-${item.id}", "${item.amountPaise?.let(MoneyMath::format).orEmpty()} logged", body, open, NotificationCompat.PRIORITY_DEFAULT)
    }

    fun preview(context: Context) = post(
        context, PREVIEW, "Test payment reminder", "New payments will ask you to choose a category.",
        OpenTab.pending(context, OpenTab.VAULT_REVIEW, 7002), NotificationCompat.PRIORITY_HIGH
    )

    /** One tag per payment: a new payment alerts, a repeated delivery does not post twice. */
    private fun post(context: Context, tag: String, title: String, body: String, open: PendingIntent, priority: Int) {
        if (!canShow(context)) return
        val notification = NotificationCompat.Builder(context, Channels.PAYMENTS)
            .setSmallIcon(R.drawable.ic_stat_yearzero)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setPriority(priority)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(tag, NotificationIds.PAYMENT, notification)
        } catch (_: SecurityException) {
            // The payment is already in the inbox; the alert is only a convenience.
        }
    }

    fun cancel(context: Context, id: String) = NotificationManagerCompat.from(context).cancel(id, NotificationIds.PAYMENT)
}

/** Once a day, on the first unlock: due bills, and clearing old processed payments. */
object BillReminder {
    suspend fun daily(context: Context, ledger: FinanceRepository, capture: CaptureRepository, prefs: FinancePreferences) {
        val today = LocalDate.now(Times.zone()).toString()
        if (prefs.lastBillCheck == today) return
        prefs.lastBillCheck = today
        capture.purgeOldProcessed()
        val due = ledger.dueBills()
        if (due.isEmpty()) return
        NotificationManagerCompat.from(context).safeNotify(
            NotificationIds.BILLS,
            NotificationCompat.Builder(context, Channels.BILLS)
                .setSmallIcon(R.drawable.ic_stat_yearzero)
                .setContentTitle(if (due.size == 1) "${due.first().name} is due" else "${due.size} bills are due")
                .setContentText("Tap to confirm what you have paid.")
                .setContentIntent(OpenTab.pending(context, OpenTab.VAULT_BILLS, 7003))
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .build()
        )
    }
}
