package com.yearzero.app.feature.screenguard

/** Follows which app is in front, from batches of usage events that may overlap. Pure, so it is unit-tested. */
class ForegroundTracker {
    /** The app in front, or null while the screen is off or before anything was seen. */
    var current: String? = null
        private set

    private var seen: Set<UsageEventLite> = emptySet()

    /** Takes in [events], sorted by time. Returns true if an app has just come to the front. */
    fun update(events: List<UsageEventLite>): Boolean {
        var opened = false
        for (e in events) {
            if (e in seen) continue
            when (e.type) {
                UsageMath.ACTIVITY_RESUMED -> if (e.packageName != current) {
                    current = e.packageName
                    opened = true
                }
                UsageMath.SCREEN_NON_INTERACTIVE -> current = null
            }
        }
        if (events.isNotEmpty()) seen = events.toHashSet()
        return opened
    }
}
