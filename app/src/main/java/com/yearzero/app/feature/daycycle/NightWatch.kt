package com.yearzero.app.feature.daycycle

import com.yearzero.app.feature.screenguard.UsageEventLite
import com.yearzero.app.feature.screenguard.UsageMath

/** Recomputed from the local usage log, even after Doze or a process restart. No app history is saved. */
data class NightReport(
    val bedtime: Long?,
    val wake: Long?,
    val checks: Int,
    val resets: Int,
    val calls: Int,
    val longestQuiet: Long,
    val quietTotal: Long
) {
    val expectedWake get() = bedtime?.plus(9 * 3_600_000L)
}

object NightWatch {
    const val SETTLE = 20 * 60_000L
    const val CHECK = 2 * 60_000L
    /** Rest this long is a night, however short; a look at the phone in the morning no longer undoes it. */
    const val ENOUGH = 3 * 3_600_000L
    /** Up early, the day starts once the phone has been used this long without going back to bed. */
    const val UP = 30 * 60_000L
    const val BACK_TO_BED = 60 * 60_000L
    private const val KEYGUARD_SHOWN = 17
    private val distracting = setOf("com.instagram.android", "com.google.android.youtube",
        "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary")
    private val dialers = setOf("com.android.incallui", "com.android.dialer", "com.google.android.dialer",
        "com.oplus.incallui", "com.coloros.incallui", "com.samsung.android.incallui")

    /** [start] is local 22:00. Include lock context from before then. Never infer a night from an empty log. */
    fun evaluate(events: List<UsageEventLite>, start: Long, morning: Long, now: Long): NightReport? {
        if (now < start) return null
        var lockedAt: Long? = null
        var opened: Long? = null
        var candidate: Long? = null
        var firstRest: Long? = null
        var checks = 0
        var resets = 0
        var calls = 0
        var total = 0L
        var longest = 0L
        var distraction = false
        // Some devices resume the visible app just before KEYGUARD_HIDDEN. A ringing
        // dialer may also be over the lock screen for several seconds before an unlock.
        var pendingApp: String? = null
        var callSince: Long? = null
        var callTime = 0L
        var suspended = false
        // Someone who is up after a short night: when they got up, and how long the phone was used since.
        var early: NightReport? = null
        var used = 0L

        fun report(wake: Long? = null) = NightReport(candidate, wake, checks, resets, calls, longest, total)
        fun quiet(end: Long) {
            val since = lockedAt ?: return
            val span = (end - since).coerceAtLeast(0)
            if (candidate == null && span >= SETTLE) {
                candidate = since
                if (firstRest == null) firstRest = since
            }
            if (early != null && span >= BACK_TO_BED) { // not up after all; the night goes on
                early = null
                used = 0L
                checks++
            }
            if (candidate != null) {
                total += span
                longest = maxOf(longest, span)
            }
        }
        fun endCall(at: Long) {
            callSince?.let { callTime += (at - it).coerceAtLeast(0) }
            callSince = null
        }
        fun finish(at: Long, closed: Boolean): NightReport? {
            val began = opened ?: return null
            endCall(at)
            if (at >= start) {
                val use = at - began - callTime
                val sustained = use > CHECK
                val rested = candidate?.let { began - it } ?: 0L
                // Two hours before the first nine-hour forecast, getting up needs no further proof.
                val late = candidate != null && began >= maxOf(morning, (firstRest ?: start) + 7 * 3_600_000L)
                val slept = began >= morning && rested >= ENOUGH
                if (sustained && early == null && (late || slept)) early = report(began)
                if (early != null) {
                    used += use
                    if ((sustained && late) || used >= UP) return early
                } else if (slept) {
                    if (closed) { if (callTime > 0) calls++ else checks++ }
                } else if (sustained || distraction) {
                    // Awake again before the night had begun: it starts over at the next rest.
                    if (candidate != null) resets++
                    candidate = null
                } else if (closed && candidate != null) {
                    if (callTime > 0) calls++ else checks++
                }
            }
            opened = null
            return null
        }
        for (event in events) {
            val at = event.timeMillis
            if (at > now) break
            when (event.type) {
                UsageMath.KEYGUARD_HIDDEN -> if (opened == null) {
                    quiet(at)
                    lockedAt = null
                    opened = at
                    callSince = if (pendingApp in dialers) at else null
                    callTime = 0
                    distraction = pendingApp in distracting
                    pendingApp = null
                    suspended = false
                }
                UsageMath.SCREEN_NON_INTERACTIVE, KEYGUARD_SHOWN -> {
                    if (event.type == UsageMath.SCREEN_NON_INTERACTIVE) pendingApp = null
                    finish(at, true)?.let { return it }
                    if (lockedAt == null) lockedAt = maxOf(start, at)
                }
                UsageMath.ACTIVITY_RESUMED -> if (opened == null) {
                    pendingApp = event.packageName
                } else {
                    if (event.packageName in dialers) {
                        if (callSince == null) callSince = at
                    } else {
                        endCall(at)
                        if (event.packageName in distracting) distraction = true
                    }
                }
                UsageMath.ACTIVITY_PAUSED -> {
                    if (pendingApp == event.packageName) pendingApp = null
                    if (event.packageName in dialers) endCall(at)
                }
                26, 27 -> { // Device shutdown/startup. Powered-off time is unknown.
                    opened = null
                    lockedAt = null
                    candidate = null
                    early = null
                    used = 0L
                    pendingApp = null
                    suspended = true
                }
            }
        }
        finish(now, false)?.let { return it }
        quiet(now)
        return if (suspended || (candidate == null && resets == 0 && lockedAt == null)) null else report()
    }
}
