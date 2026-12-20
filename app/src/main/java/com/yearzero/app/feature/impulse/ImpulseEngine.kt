package com.yearzero.app.feature.impulse

import android.accessibilityservice.AccessibilityService
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.yearzero.app.AppContainer
import com.yearzero.app.feature.impulse.data.ImpulseOutcome
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Shared between the popup (which arms it) and the engine (which acts on it). In memory only. */
object ImpulseWatch {
    const val WATCH_MILLIS = 60_000L

    @Volatile private var packageName: String? = null
    @Volatile private var untilMillis: Long = 0

    fun arm(pkg: String, now: Long = System.currentTimeMillis()) {
        packageName = pkg
        untilMillis = now + WATCH_MILLIS
    }

    fun isWatching(pkg: String, now: Long = System.currentTimeMillis()): Boolean =
        pkg == packageName && now < untilMillis

    fun clear() {
        packageName = null
        untilMillis = 0
    }
}

/**
 * Two-stage interruption (Architecture.md 4.4), driven by YearZeroGuardianService.
 * Stage 1: a trigger opens the intervention popup.
 * Stage 2: a trigger in the same app within 60 s of "continue anyway" sends you home and to YouTube.
 * Text is checked and dropped immediately; nothing typed or visited is ever stored.
 */
class ImpulseEngine(
    private val service: AccessibilityService,
    private val scope: CoroutineScope,
    private val container: AppContainer
) {
    private val config: StateFlow<ImpulseConfig> =
        container.impulseSettings.config.stateIn(scope, SharingStarted.Eagerly, ImpulseConfig())
    private val matcher: StateFlow<TriggerMatcher> =
        container.impulse.observeMatcher().stateIn(scope, SharingStarted.Eagerly, TriggerMatcher(BuiltInTriggers.PHRASES))

    private val browsers: Set<String> = BrowserUrls.browserPackages(service)
    private val lastScan = HashMap<String, Long>()
    private var lastPopupAt = 0L

    fun onEvent(event: AccessibilityEvent, pkg: String) {
        if (!config.value.enabled || Exclusions.isExcluded(service, pkg)) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> {
                if (event.isPassword) return
                val source = event.source
                if (source?.isPassword == true) return
                check(pkg, event.text.joinToString(" "))
            }
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                check(pkg, event.text.joinToString(" "))
                if (pkg in browsers) scanBrowser(pkg, force = true)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> if (pkg in browsers) scanBrowser(pkg, force = false)
        }
    }

    private fun scanBrowser(pkg: String, force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - (lastScan[pkg] ?: 0L) < SCAN_THROTTLE_MILLIS) return
        lastScan[pkg] = now
        val root: AccessibilityNodeInfo = service.rootInActiveWindow ?: return
        if (root.packageName?.toString() != pkg) return
        check(pkg, BrowserUrls.read(root, pkg))
    }

    private fun check(pkg: String, text: String?) {
        if (text.isNullOrBlank() || !matcher.value.matches(text)) return
        onTrigger(pkg)
    }

    private fun onTrigger(pkg: String) {
        val now = System.currentTimeMillis()
        if (ImpulseWatch.isWatching(pkg, now)) {
            redirect()
            return
        }
        if (now - lastPopupAt < POPUP_COOLDOWN_MILLIS) return
        lastPopupAt = now
        ImpulsePopupActivity.launch(service, pkg)
    }

    private fun redirect() {
        ImpulseWatch.clear()
        lastPopupAt = System.currentTimeMillis()
        // Back out of the page, then open YouTube in the same event callback: Android only lets the
        // Guardian start another app right after an event, and a HOME action here would race it.
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
        YouTubeRedirect.open(service, config.value.youtubeTarget)
        scope.launch(Dispatchers.IO) { container.impulse.log(ImpulseOutcome.REDIRECTED) }
    }

    private companion object {
        const val SCAN_THROTTLE_MILLIS = 800L
        const val POPUP_COOLDOWN_MILLIS = 4_000L
    }
}

object YouTubeRedirect {
    private const val YOUTUBE_PACKAGE = "com.google.android.youtube"

    fun urlFor(target: String): String {
        val t = target.trim()
        return if (t.startsWith("http://") || t.startsWith("https://")) t
        else "https://www.youtube.com/results?search_query=" + Uri.encode(t.ifBlank { ImpulseConfig.DEFAULT_TARGET })
    }

    fun open(context: Context, target: String) {
        val view = Intent(Intent.ACTION_VIEW, Uri.parse(urlFor(target))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(Intent(view).setPackage(YOUTUBE_PACKAGE))
        } catch (_: ActivityNotFoundException) {
            try {
                context.startActivity(view)
            } catch (_: ActivityNotFoundException) {
            }
        }
    }
}

/** Apps the guardian never reads: YearZero itself, system UI, banking and UPI apps. */
object Exclusions {
    private val FINANCE = setOf(
        "com.google.android.apps.nbu.paisa.user", "com.phonepe.app", "net.one97.paytm", "in.org.npci.upiapp",
        "in.amazon.mShop.android.shopping", "com.csam.icici.bank.imobile", "com.sbi.lotusintouch", "com.sbi.SBIFreedomPlus",
        "com.snapwork.hdfc", "com.hdfcbank.payzapp", "com.axis.mobile", "com.msf.kbank.mobile", "com.dreamplug.androidapp",
        "com.mobikwik_new", "com.freecharge.android"
    )

    fun isExcluded(context: Context, pkg: String): Boolean =
        pkg == context.packageName ||
            pkg == "com.android.systemui" ||
            pkg in FINANCE ||
            pkg.contains("bank", ignoreCase = true)
}
