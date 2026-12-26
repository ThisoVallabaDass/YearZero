package com.yearzero.app.feature.screenguard

/** A copy of one UsageEvents.Event, so the maths below stays pure and unit-testable. */
data class UsageEventLite(
    val timeMillis: Long,
    val type: Int,
    val packageName: String,
    /** The UPI PIN screen, whichever app it opened in. */
    val isUpiPin: Boolean = false
)

data class ScreenSummary(
    val unlocks: Int = 0,
    val screenOns: Int = 0,
    val screenOnMillis: Long = 0,
    /** Foreground time per package, largest first. */
    val appMillis: List<Pair<String, Long>> = emptyList()
)

object UsageMath {
    // UsageEvents.Event type values (stable platform constants).
    const val ACTIVITY_RESUMED = 1
    const val ACTIVITY_PAUSED = 2
    const val SCREEN_INTERACTIVE = 15
    const val SCREEN_NON_INTERACTIVE = 16
    const val KEYGUARD_HIDDEN = 18

    /** Foreground time per package inside [from, to]. Events may start before [from] to give context. */
    fun foregroundByPackage(events: List<UsageEventLite>, from: Long, to: Long): Map<String, Long> {
        val totals = HashMap<String, Long>()
        var current: String? = null
        var since = 0L
        fun close(at: Long) {
            val pkg = current ?: return
            val start = maxOf(since, from)
            val end = minOf(at, to)
            if (end > start) totals[pkg] = (totals[pkg] ?: 0L) + (end - start)
            current = null
        }
        for (e in events) {
            if (e.timeMillis > to) break
            when (e.type) {
                ACTIVITY_RESUMED -> if (current != e.packageName) {
                    close(e.timeMillis)
                    current = e.packageName
                    since = e.timeMillis
                }
                // ACTIVITY_STOPPED is left out on purpose: when an app moves to its next screen, the old
                // screen stops after the new one has opened, and the app is still in front.
                ACTIVITY_PAUSED -> if (current == e.packageName) close(e.timeMillis)
                SCREEN_NON_INTERACTIVE -> close(e.timeMillis)
            }
        }
        close(to)
        return totals
    }

    /** How many separate times [pkg] came to the foreground inside [from, to]. */
    fun launches(events: List<UsageEventLite>, pkg: String, from: Long, to: Long): Int {
        var last: String? = null
        var count = 0
        for (e in events) {
            if (e.timeMillis > to) break
            when (e.type) {
                ACTIVITY_RESUMED -> {
                    if (e.packageName == pkg && last != pkg && e.timeMillis >= from) count++
                    last = e.packageName
                }
                SCREEN_NON_INTERACTIVE -> last = null
            }
        }
        return count
    }

    fun summarize(events: List<UsageEventLite>, from: Long, to: Long, ignore: Set<String>): ScreenSummary {
        var unlocks = 0
        var screenOns = 0
        var onMillis = 0L
        var onSince: Long? = null
        for (e in events) {
            if (e.timeMillis > to) break
            val inside = e.timeMillis >= from
            when (e.type) {
                KEYGUARD_HIDDEN -> if (inside) unlocks++
                SCREEN_INTERACTIVE -> {
                    if (inside) screenOns++
                    if (onSince == null) onSince = e.timeMillis
                }
                SCREEN_NON_INTERACTIVE -> {
                    onSince?.let { start ->
                        val clipped = e.timeMillis - maxOf(start, from)
                        if (clipped > 0) onMillis += clipped
                    }
                    onSince = null
                }
            }
        }
        onSince?.let { start -> onMillis += (to - maxOf(start, from)).coerceAtLeast(0) }
        val apps = foregroundByPackage(events, from, to)
            .filterKeys { it !in ignore }
            .toList()
            .sortedByDescending { it.second }
        return ScreenSummary(unlocks, screenOns, onMillis, apps)
    }
}
