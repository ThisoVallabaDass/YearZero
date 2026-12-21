package com.yearzero.app.feature.finance

import com.yearzero.app.feature.finance.capture.BankNotificationContent
import com.yearzero.app.feature.finance.capture.BankNotificationMessage
import android.app.Notification
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BankNotificationContentTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val self = Person.Builder().setName("Me").build()
    private val debitSender = Person.Builder().setName("AX-AXISBK-S").build()
    private val creditSender = Person.Builder().setName("VM-INDBNK-S").build()

    @Test fun structuredSummaryKeepsDebitAndCreditSeparate() {
        val style = NotificationCompat.MessagingStyle(self)
            .setGroupConversation(true)
            .setConversationTitle("Bank alerts")
            .addMessage("INR 1.00 debited", 1_000L, debitSender)
            .addMessage("Rs.1.00 credited", 2_000L, creditSender)
        val notification = builder().setStyle(style).setGroup("banks").setGroupSummary(true).build()

        val messages = BankNotificationContent.extract(notification, 3_000L)

        assertEquals(listOf(
            BankNotificationMessage("AX-AXISBK-S", "INR 1.00 debited", 1_000L),
            BankNotificationMessage("VM-INDBNK-S", "Rs.1.00 credited", 2_000L)
        ), messages)
    }

    @Test fun retainsHistoricDebitWhenLatestMessageIsCredit() {
        val style = NotificationCompat.MessagingStyle(self)
            .setGroupConversation(true)
            .setConversationTitle("Bank alerts")
            .addHistoricMessage(NotificationCompat.MessagingStyle.Message("INR 1.00 debited", 1_000L, debitSender))
            .addMessage("Rs.1.00 credited", 2_000L, creditSender)

        val messages = BankNotificationContent.extract(builder().setStyle(style).build(), 3_000L)

        assertEquals(2, messages.size)
        assertEquals(BankNotificationMessage("AX-AXISBK-S", "INR 1.00 debited", 1_000L), messages.first())
        assertEquals("VM-INDBNK-S", messages.last().sender)
    }

    @Test fun skipsUnstructuredSummary() {
        val notification = builder()
            .setContentTitle("Messages")
            .setContentText("AX-AXISBK-S: INR 1.00 debited; VM-INDBNK-S: Rs.1.00 credited")
            .setGroup("banks").setGroupSummary(true).build()

        assertTrue(BankNotificationContent.extract(notification, 3_000L).isEmpty())
    }

    @Test fun groupConversationDoesNotBorrowTitleAsSender() {
        val style = NotificationCompat.MessagingStyle(self)
            .setGroupConversation(true)
            .addMessage(NotificationCompat.MessagingStyle.Message("INR 1.00 debited", 1_000L, null as Person?))
        val notification = builder().setStyle(style).build()
        notification.extras.putCharSequence(Notification.EXTRA_TITLE, "AX-AXISBK-S")

        assertEquals("", BankNotificationContent.extract(notification, 2_000L).single().sender)
    }

    @Test fun individualConversationCanUseTitleWhenSenderIsMissing() {
        val style = NotificationCompat.MessagingStyle(self)
            .setGroupConversation(false)
            .addMessage(NotificationCompat.MessagingStyle.Message("INR 1.00 debited", 1_000L, null as Person?))
        val notification = builder().setStyle(style).build()
        notification.extras.putCharSequence(Notification.EXTRA_TITLE, "AX-AXISBK-S")

        assertEquals("AX-AXISBK-S", BankNotificationContent.extract(notification, 2_000L).single().sender)
    }

    @Test fun missingMessageTimeUsesNotificationTime() {
        val style = NotificationCompat.MessagingStyle(self)
            .addMessage("INR 1.00 debited", 0L, debitSender)
        val notification = builder().setStyle(style).build()
        assertEquals(3_000L, BankNotificationContent.extract(notification, 3_000L).single().timestamp)
    }

    private fun builder() = NotificationCompat.Builder(context, "capture_test")
        .setSmallIcon(android.R.drawable.ic_dialog_info)
}
