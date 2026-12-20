package com.yearzero.app.feature.impulse

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.view.accessibility.AccessibilityNodeInfo

/** Reads the address bar of common browsers, in memory only. */
object BrowserUrls {
    private val KNOWN_URL_BAR_IDS = listOf(
        "com.android.chrome:id/url_bar",
        "com.chrome.beta:id/url_bar",
        "com.chrome.dev:id/url_bar",
        "com.brave.browser:id/url_bar",
        "com.microsoft.emmx:id/url_bar",
        "com.kiwibrowser.browser:id/url_bar",
        "com.vivaldi.browser:id/url_bar",
        "org.mozilla.firefox:id/mozac_browser_toolbar_url_view",
        "org.mozilla.firefox:id/url_bar_title",
        "org.mozilla.focus:id/display_url",
        "com.sec.android.app.sbrowser:id/location_bar_edit_text",
        "com.opera.browser:id/url_field",
        "com.opera.mini.native:id/url_field",
        "com.duckduckgo.mobile.android:id/omnibarTextInput",
        "com.heytap.browser:id/url_bar",
        "com.coloros.browser:id/url_bar"
    )
    private val ID_HINTS = listOf("url", "address", "omnibar", "omnibox", "location_bar", "search_box")
    private const val MAX_NODES = 250

    private val EXTRA_BROWSERS = setOf(
        "com.android.chrome", "com.brave.browser", "com.microsoft.emmx", "org.mozilla.firefox",
        "org.mozilla.focus", "com.opera.browser", "com.opera.mini.native", "com.duckduckgo.mobile.android",
        "com.sec.android.app.sbrowser", "com.heytap.browser", "com.coloros.browser", "com.UCMobile.intl",
        "com.kiwibrowser.browser", "com.vivaldi.browser", "com.mi.globalbrowser"
    )

    /** Every installed app that can open web links, plus well-known browsers. */
    fun browserPackages(context: Context): Set<String> {
        val handlers = context.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com")), PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName }
        return (handlers + EXTRA_BROWSERS).toSet()
    }

    fun read(root: AccessibilityNodeInfo, pkg: String): String? {
        for (id in KNOWN_URL_BAR_IDS) {
            if (!id.startsWith("$pkg:")) continue
            root.findAccessibilityNodeInfosByViewId(id)?.firstOrNull()?.text?.let { return it.toString() }
        }
        // Unknown browser: look for an address-bar-like field, bounded to stay cheap.
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var visited = 0
        while (queue.isNotEmpty() && visited < MAX_NODES) {
            val node = queue.removeFirst()
            visited++
            val id = node.viewIdResourceName?.lowercase()
            val text = node.text
            if (id != null && text != null && ID_HINTS.any { id.contains(it) }) return text.toString()
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        return null
    }
}
