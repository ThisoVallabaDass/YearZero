package com.yearzero.app.core.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.pm.PackageManager
import android.view.accessibility.AccessibilityEvent
import com.yearzero.app.appContainer
import com.yearzero.app.feature.impulse.ImpulseEngine
import com.yearzero.app.feature.screenguard.AppBlockerEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The single AccessibilityService (Architecture.md 3): app blocking plus the Impulse Guardian.
 * It only reacts to events; it stores no text, URLs or keystrokes.
 */
class YearZeroGuardianService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var blocker: AppBlockerEngine? = null
    private var impulse: ImpulseEngine? = null
    private val activityCache = HashMap<String, Boolean>()

    private var connectedAt = 0L
    private var paymentCheck: Job? = null
    private var checkUntil = 0L
    private var pausing = false

    override fun onServiceConnected() {
        super.onServiceConnected()
        val container = appContainer
        connectedAt = System.currentTimeMillis()
        blocker = AppBlockerEngine(this, scope, container)
        impulse = ImpulseEngine(this, scope, container)
        Overlays.attachGuardian(this)
        PaymentPause.clearReminder(this)
        GuardianKeepAliveService.start(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        if (pausing) return
        val type = event.eventType
        if (type == AccessibilityEvent.TYPE_WINDOWS_CHANGED || type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            checkForPaymentApp()
        }
        val pkg = event.packageName?.toString() ?: return
        if (type == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val cls = event.className?.toString()
            // Keyboards, toasts and dialogs also fire this event; only real activities change the foreground app.
            if (cls != null && isActivity(pkg, cls)) blocker?.onForegroundApp(pkg)
        }
        impulse?.onEvent(event, pkg)
    }

    /**
     * Payment apps can hide their windows from accessibility services, so their own events never
     * arrive here. A window change of any kind is the cue to look in Android's usage log instead;
     * it is read a few times because the log can trail the window by a moment.
     */
    private fun checkForPaymentApp() {
        checkUntil = System.currentTimeMillis() + CHECK_FOR_MILLIS
        if (paymentCheck?.isActive == true) return
        paymentCheck = scope.launch {
            do {
                val now = System.currentTimeMillis()
                val from = maxOf(connectedAt, now - CHECK_WINDOW_MILLIS)
                val opened = withContext(Dispatchers.IO) {
                    PaymentPause.openedIn(appContainer.screenUsage.events(from, now))
                }
                if (opened) {
                    pauseForPayment()
                    return@launch
                }
                delay(CHECK_EVERY_MILLIS)
            } while (System.currentTimeMillis() < checkUntil)
        }
    }

    private fun pauseForPayment() {
        if (pausing) return
        pausing = true
        PaymentPause.showReminder(this)
        disableSelf()
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        Overlays.detachGuardian(this)
        scope.cancel()
        super.onDestroy()
    }

    private fun isActivity(pkg: String, cls: String): Boolean = activityCache.getOrPut("$pkg/$cls") {
        try {
            packageManager.getActivityInfo(ComponentName(pkg, cls), 0)
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    private companion object {
        const val CHECK_FOR_MILLIS = 2_000L
        const val CHECK_EVERY_MILLIS = 300L
        const val CHECK_WINDOW_MILLIS = 10_000L
    }
}
