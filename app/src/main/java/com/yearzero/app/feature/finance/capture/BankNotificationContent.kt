package com.yearzero.app.feature.finance.capture

import android.app.Notification
import androidx.core.app.NotificationCompat

/** In-memory notification content. Never persist these messages or log their text. */
data class BankNotificationMessage(val sender: String, val text: String, val timestamp: Long)

object BankNotificationContent {
    fun extract(notification: Notification, postedAt: Long): List<BankNotificationMessage> {
        val summary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(notification)
        val structured = style?.let { it.historicMessages + it.messages }.orEmpty()
        val title = notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()

        if (structured.isNotEmpty()) {
            val allowTitleFallback = !summary && style?.isGroupConversation != true
            return structured.map { message ->
                val sender = message.person?.name?.toString()?.takeIf { it.isNotBlank() }
                    ?: if (allowTitleFallback) title else ""
                BankNotificationMessage(sender, message.text?.toString().orEmpty(),
                    message.timestamp.takeIf { it > 0 } ?: postedAt)
            }.distinct()
        }

        // Combined summary text has no reliable association between sender and transaction.
        if (summary) return emptyList()
        val body = notification.extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?.takeIf { it.isNotBlank() }
            ?: notification.extras.getCharSequence(Notification.EXTRA_TEXT)
        if (body.isNullOrBlank()) return emptyList()
        return listOf(BankNotificationMessage(title, body.toString(), postedAt))
    }
}
