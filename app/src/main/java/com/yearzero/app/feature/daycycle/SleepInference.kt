package com.yearzero.app.feature.daycycle

data class ScreenStateEvent(val timeMillis: Long, val interactive: Boolean)

data class SleepGuess(val sleepStartMillis: Long, val wakeAtMillis: Long) {
    val durationMillis: Long get() = wakeAtMillis - sleepStartMillis
}

/**
 * Zero-cost sleep detection (Architecture.md 4.1): the longest screen-off stretch in the night
 * window is taken as sleep. A screen-on blip of up to 3 minutes (checking the time) does not
 * split the night.
 */
object SleepInference {
    const val MIN_SLEEP_MILLIS = 3 * 60 * 60 * 1000L
    const val MAX_BLIP_MILLIS = 3 * 60 * 1000L

    fun longestSleep(events: List<ScreenStateEvent>, windowStart: Long, windowEnd: Long): SleepGuess? {
        val sorted = events.filter { it.timeMillis in windowStart..windowEnd }.sortedBy { it.timeMillis }
        if (sorted.isEmpty()) return null

        // Screen-off intervals that ended with the screen turning on again.
        val offIntervals = mutableListOf<Pair<Long, Long>>()
        // If the first event turns the screen on, it was off since the window opened.
        var offSince: Long? = if (sorted.first().interactive) windowStart else null
        for (event in sorted) {
            if (!event.interactive) {
                if (offSince == null) offSince = event.timeMillis
            } else {
                offSince?.let { offIntervals += it to event.timeMillis }
                offSince = null
            }
        }

        val merged = mutableListOf<Pair<Long, Long>>()
        for (interval in offIntervals) {
            val last = merged.lastOrNull()
            if (last != null && interval.first - last.second <= MAX_BLIP_MILLIS) {
                merged[merged.lastIndex] = last.first to interval.second
            } else {
                merged += interval
            }
        }

        val best = merged.maxByOrNull { it.second - it.first } ?: return null
        return if (best.second - best.first >= MIN_SLEEP_MILLIS) SleepGuess(best.first, best.second) else null
    }
}
