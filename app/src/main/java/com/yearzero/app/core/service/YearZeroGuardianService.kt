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
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel

/**
 * The single AccessibilityService (Architecture.md 3): app blocking plus the Impulse Guardian.
 * It only reacts to events; it stores no text, URLs or keystrokes.
 */
class YearZeroGuardianService : AccessibilityService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var blocker: AppBlockerEngine? = null
    private var impulse: ImpulseEngine? = null
    private val activityCache = HashMap<String, Boolean>()

    override fun onServiceConnected() {
        super.onServiceConnected()
        val container = appContainer
        blocker = AppBlockerEngine(this, scope, container)
        impulse = ImpulseEngine(this, scope, container)
        Overlays.attachGuardian(this)
        GuardianKeepAliveService.start(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        val pkg = event.packageName?.toString() ?: return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val cls = event.className?.toString()
            // Keyboards, toasts and dialogs also fire this event; only real activities change the foreground app.
            if (cls != null && isActivity(pkg, cls)) blocker?.onForegroundApp(pkg)
        }
        impulse?.onEvent(event, pkg)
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
}
