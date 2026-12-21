package com.yearzero.app.feature.finance.capture

import android.Manifest
import android.app.Notification
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.os.Handler
import android.os.SystemClock
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.content.ContextCompat
import com.yearzero.app.appContainer
import com.yearzero.app.feature.finance.FinancePreferences
import com.yearzero.app.feature.finance.data.PendingUpiEntity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Reads payment notifications from the apps chosen in capture settings. The package and the opt-in
 * are checked before any content is looked at; message text is never stored or logged.
 * It only listens: it never touches, clicks or covers a payment app.
 */
class PaymentListener : NotificationListenerService() {
    private var connected = false
    private val prefs: FinancePreferences by lazy { appContainer.financePreferences }
    private val preferenceListener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (FinancePreferences.startsScan(key)) Handler(mainLooper).post { scanVisibleNotifications() }
    }

    override fun onCreate() {
        super.onCreate()
        prefs.register(preferenceListener)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        connection.value = true
        scanVisibleNotifications()
    }

    override fun onListenerDisconnected() {
        connected = false
        connection.value = false
        super.onListenerDisconnected()
        requestReconnect(this)
    }

    override fun onDestroy() {
        connected = false
        connection.value = false
        prefs.unregister(preferenceListener)
        super.onDestroy()
    }

    private fun scanVisibleNotifications() {
        if (!connected || !prefs.enabled) return
        try {
            activeNotifications?.forEach { onNotificationPosted(it) }
        } catch (_: SecurityException) {
            // Access was revoked while scanning.
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        val source = sbn.packageName
        if (!prefs.enabled || !prefs.isSelected(source)) return
        if (sbn.isOngoing) return prefs.recordAttempt(source, CaptureOutcome.ONGOING)
        if (source == BankSmsIdentity.SOURCE) return captureBankMessages(sbn)

        // A group summary combines several payments without their identities; the individual
        // notifications are captured instead, so no phantom payment is created.
        if (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = sbn.notification.extras
        val title = listOfNotNull(
            extras.getCharSequence(Notification.EXTRA_TITLE), extras.getCharSequence(Notification.EXTRA_TITLE_BIG)
        ).map { it.toString() }.distinct().joinToString(" ")
        val body = buildList {
            add(extras.getCharSequence(Notification.EXTRA_TEXT))
            add(extras.getCharSequence(Notification.EXTRA_BIG_TEXT))
            add(extras.getCharSequence(Notification.EXTRA_SUB_TEXT))
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.forEach { add(it) }
        }.filterNotNull().map { it.toString() }.filter { it.isNotBlank() }.distinct().joinToString(" ")
        if (title.isBlank() && body.isBlank()) return prefs.recordAttempt(source, CaptureOutcome.NO_READABLE_TEXT)

        val parsed = (if (CaptureSources.isMail(source)) BankNotificationParser.parseAxisEmail(title, body)
        else UpiNotificationParser.parse(title, body)) ?: return prefs.recordAttempt(source, CaptureOutcome.NOT_RECOGNIZED)

        val occurredAt = sbn.notification.`when`.takeIf { it > 0 && it <= sbn.postTime + 60_000L } ?: sbn.postTime
        val item = PendingUpiEntity(
            id = UpiNotificationParser.fingerprint(source, sbn.key, occurredAt, title, body), sourcePackage = source,
            amountPaise = parsed.amountPaise, payee = parsed.payee, occurredAtEpochMillis = occurredAt
        )
        capture(source) { it.payment(item) }
    }

    private fun captureBankMessages(sbn: StatusBarNotification) {
        val messages = BankNotificationContent.extract(sbn.notification, sbn.postTime)
        capture(sbn.packageName) { processor ->
            val outcomes = messages.mapNotNull { processor.bankMessage(it.sender, it.text, it.timestamp) }
            when {
                CaptureOutcome.CAPTURED in outcomes -> CaptureOutcome.CAPTURED
                outcomes.isNotEmpty() -> CaptureOutcome.ALREADY_IN_REVIEW
                else -> CaptureOutcome.NOT_RECOGNIZED
            }
        }
    }

    private fun capture(source: String, work: suspend (CaptureProcessor) -> CaptureOutcome) {
        val container = appContainer
        container.appScope.launch {
            // Capture may have been switched off while this was waiting to run.
            if (!prefs.enabled || !prefs.isSelected(source)) return@launch
            val outcome = try {
                work(container.captureProcessor)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                CaptureOutcome.SAVE_FAILED
            }
            prefs.recordAttempt(source, outcome)
        }
    }

    companion object {
        private val connection = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = connection.asStateFlow()
        private var lastReconnectAt: Long? = null

        /** Asks Android to bind the listener again. It cannot change the access you granted. */
        fun requestReconnect(context: Context): Boolean {
            val prefs = context.appContainer.financePreferences
            if (connection.value || !prefs.enabled || prefs.selectedPackages().isEmpty() || !CaptureHealth.hasListenerAccess(context)) return false
            val now = SystemClock.elapsedRealtime()
            if (lastReconnectAt?.let { now - it < 15_000L } == true) return false
            return try {
                requestRebind(ComponentName(context, PaymentListener::class.java))
                lastReconnectAt = now
                true
            } catch (_: SecurityException) {
                false
            }
        }
    }
}

/** Detects opted-in bank alerts from incoming SMS without storing the text or the sender. */
class BankSmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val container = context.appContainer
        val prefs = container.financePreferences
        if (!prefs.enabled || !prefs.automaticSms) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECEIVE_SMS) != PackageManager.PERMISSION_GRANTED) return
        val pending = goAsync()
        container.appScope.launch {
            try {
                val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)
                val sender = parts?.firstOrNull()?.originatingAddress?.takeIf { it.isNotBlank() } ?: return@launch
                // One broadcast is one SMS, possibly in ordered parts. Never combine different senders.
                if (parts.any { it.originatingAddress != sender || it.messageBody == null }) return@launch
                val text = parts.joinToString("") { it.messageBody.orEmpty() }
                val outcome = container.captureProcessor.bankMessage(sender, text, parts.first().timestampMillis) ?: return@launch
                prefs.recordAttempt(BankSmsIdentity.SOURCE, outcome)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                prefs.recordAttempt(BankSmsIdentity.SOURCE, CaptureOutcome.SAVE_FAILED)
            } finally {
                pending.finish()
            }
        }
    }
}
