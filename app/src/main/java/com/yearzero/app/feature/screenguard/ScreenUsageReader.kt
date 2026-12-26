package com.yearzero.app.feature.screenguard

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.yearzero.app.core.permissions.ShipPermissions
import com.yearzero.app.core.service.PaymentGuard
import com.yearzero.app.feature.daycycle.ScreenStateEvent

/** Reads Android's own usage log (needs Usage access). Nothing here is stored by YearZero. */
class ScreenUsageReader(private val context: Context) {
    private val usm = context.getSystemService(UsageStatsManager::class.java)

    fun hasAccess(): Boolean = ShipPermissions.hasUsageAccess(context)

    fun events(from: Long, to: Long): List<UsageEventLite> {
        if (!hasAccess() || to <= from) return emptyList()
        val result = ArrayList<UsageEventLite>()
        val events = usm.queryEvents(from, to) ?: return result
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val upiPin = e.className?.startsWith(PaymentGuard.UPI_PIN_SCREENS) == true
            result += UsageEventLite(e.timeStamp, e.eventType, e.packageName ?: "", upiPin)
        }
        result.sortBy { it.timeMillis }
        return result
    }

    fun screenStateEvents(from: Long, to: Long): List<ScreenStateEvent> =
        events(from, to).mapNotNull {
            when (it.type) {
                UsageMath.SCREEN_INTERACTIVE -> ScreenStateEvent(it.timeMillis, true)
                UsageMath.SCREEN_NON_INTERACTIVE -> ScreenStateEvent(it.timeMillis, false)
                else -> null
            }
        }

    fun summary(from: Long, to: Long): ScreenSummary =
        UsageMath.summarize(events(from - LOOKBACK_MILLIS, to), from, to, ignoredPackages())

    fun foregroundMillis(pkg: String, from: Long, to: Long): Long =
        UsageMath.foregroundByPackage(events(from - LOOKBACK_MILLIS, to), from, to)[pkg] ?: 0L

    fun launches(pkg: String, from: Long, to: Long): Int =
        UsageMath.launches(events(from - LOOKBACK_MILLIS, to), pkg, from, to)

    /** Our own app, the home screen and system UI are not "apps you used". */
    fun ignoredPackages(): Set<String> {
        val home = context.packageManager
            .resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
            ?.activityInfo?.packageName
        return setOfNotNull(context.packageName, home, "android", "com.android.systemui")
    }

    private companion object {
        const val LOOKBACK_MILLIS = 3 * 60 * 60 * 1000L
    }
}
