package com.yearzero.app.architecture

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Enforces Architecture.md principle 5: YearZero must never make Google Pay refuse a payment.
 * It runs in :app:testDebugUnitTest and fails the build.
 */
class GooglePaySafetyTest {
    private val main = File(System.getProperty("user.dir"), "src/main")
    private val sources = main.walkTopDown().filter { it.extension in setOf("kt", "java", "xml") }.toList()

    private fun filesWith(pattern: Regex): List<String> =
        sources.filter { pattern.containsMatchIn(it.readText()) }.map { it.relativeTo(main).invariantSeparatorsPath }

    /** Google Pay blocks payments, until the phone restarts, once a sideloaded app has one switched on. */
    @Test
    fun thereIsNoAccessibilityService() {
        assertTrue("No sources found in $main", sources.size > 50)
        assertEquals(emptyList<String>(), filesWith(ACCESSIBILITY_SERVICE))
    }

    /** Google Pay refuses to pay under another app's window, so every window has to ask PaymentGuard. */
    @Test
    fun onlyOverlaysDrawsOverOtherApps() {
        assertEquals(
            listOf("java/com/yearzero/app/core/service/Overlays.kt"),
            filesWith(Regex("""\bTYPE_(APPLICATION_OVERLAY|SYSTEM_ALERT|SYSTEM_OVERLAY|SYSTEM_ERROR|PHONE|PRIORITY_PHONE|TOAST)\b"""))
        )
    }

    /**
     * The browsing shield may only name the apps it filters, so a payment app never runs behind a VPN. An empty
     * list would mean every app, so the service has to stop first; and the list has to pass PaymentGuard.
     */
    @Test
    fun theBrowsingShieldLeavesPaymentAppsAlone() {
        val shield = "java/com/yearzero/app/feature/browse/BrowseShieldService.kt"
        assertEquals(listOf(shield), filesWith(Regex("""\bVpnService\(\)""")))
        assertEquals(emptyList<String>(), filesWith(Regex("""addDisallowedApplication|addRoute\("0\.0\.0\.0"|addRoute\("::"""")))
        val code = File(main, shield).readText()
        assertTrue(code.indexOf("if (apps.isEmpty()) return stopSelf()") in 0 until code.indexOf("addAllowedApplication(app)"))
        assertTrue(code.indexOf("if (added == 0) return stopSelf()") in 0 until code.indexOf("builder.establish()"))
        // With a fixed Private DNS a tunnel would cut browsers off the internet.
        assertTrue(code.indexOf("if (destroyed || fixedDns != null) return") in 0 until code.indexOf("builder.establish()"))
        assertTrue("withoutPayments(browsers + feeds" in File(main, "java/com/yearzero/app/feature/browse/BrowseWatch.kt").readText())
    }

    @Test
    fun theScannerCatchesEveryPartOfAnAccessibilityService() {
        listOf(
            "class Guardian : AccessibilityService()",
            "<action android:name=\"android.accessibilityservice.AccessibilityService\" />",
            "android:permission=\"android.permission.BIND_ACCESSIBILITY_SERVICE\"",
            "<accessibility-service android:isAccessibilityTool=\"true\" />",
            "WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY"
        ).forEach { assertTrue(it, ACCESSIBILITY_SERVICE.containsMatchIn(it)) }
    }

    private companion object {
        val ACCESSIBILITY_SERVICE = Regex(
            """AccessibilityService|android\.accessibilityservice|<accessibility-service|(BIND|TYPE)_ACCESSIBILITY_|isAccessibilityTool"""
        )
    }
}
