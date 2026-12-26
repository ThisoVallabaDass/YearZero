package com.yearzero.app.feature.screenguard

import android.app.KeyguardManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.yearzero.app.AppContainer
import com.yearzero.app.R
import com.yearzero.app.core.notifications.Channels
import com.yearzero.app.core.notifications.NotificationIds
import com.yearzero.app.core.notifications.OpenTab
import com.yearzero.app.core.notifications.safeNotify
import com.yearzero.app.core.service.Overlays
import com.yearzero.app.core.service.goHome
import com.yearzero.app.core.time.Times
import com.yearzero.app.feature.screenguard.data.AppRestrictionRuleEntity
import com.yearzero.app.feature.screenguard.data.BlockReason
import com.yearzero.app.feature.screenguard.data.ShieldEventEntity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * Enforces app limits (Architecture.md 4.2). While the screen is on and a limit exists, it reads
 * from Android's usage log once a second which app is in front. A limited app is checked when it
 * opens, and again when its limit or bedtime is due.
 */
class AppBlockerEngine(private val context: Context, private val container: AppContainer) {
    private val keyguard = context.getSystemService(KeyguardManager::class.java)

    /** Runs until cancelled; call it off the main thread. */
    suspend fun run(screenOn: Flow<Boolean>) {
        combine(screenOn, container.screenGuard.observeRules()) { on, rules ->
            if (on) rules.filter { it.enabled }.associateBy { it.packageName } else emptyMap()
        }.distinctUntilChanged().collectLatest { rules -> if (rules.isNotEmpty()) watch(rules) }
    }

    private suspend fun watch(rules: Map<String, AppRestrictionRuleEntity>) {
        val tracker = ForegroundTracker()
        var from = System.currentTimeMillis() - LOOKBACK_MILLIS
        var checkAt = NEVER
        while (true) {
            val now = System.currentTimeMillis()
            if (tracker.update(container.screenUsage.events(from, now))) checkAt = now
            // Overlaps the last read, because the log can trail the screen by a moment.
            from = now - OVERLAP_MILLIS
            val rule = tracker.current?.let(rules::get)
            // An alarm or a call shown over the lock screen is left alone.
            if (rule != null && now >= checkAt && !keyguard.isKeyguardLocked) {
                checkAt = if (Overlays.isShowing) now + MIN_RECHECK_MILLIS else check(rule, now)
            }
            delay(POLL_MILLIS)
        }
    }

    /** Blocks the app if it is over its limit. Returns when to look at it again. */
    private suspend fun check(rule: AppRestrictionRuleEntity, now: Long): Long {
        val usage = container.screenUsage
        val dayStart = container.dayCycleRepository.active()?.wakeAtMillis
            ?.takeIf { now - it < MAX_DAY_MILLIS } ?: Times.startOfDay(now)
        val used = if (rule.dailyLimitMinutes != null) usage.foregroundMillis(rule.packageName, dayStart, now) else 0L
        val opens = if (rule.maxOpensPerHour != null) usage.launches(rule.packageName, now - Times.HOUR, now) else 0
        val bedtime = container.routine.current().bedtime
        return when (val decision = AppRules.decide(rule, used, opens, Times.minuteOfDay(now), bedtime)) {
            // Once blocked, home is in front. Looking again soon catches a phone that refused to go home.
            is RuleDecision.Block -> now + if (block(rule, decision.reason, used)) MIN_RECHECK_MILLIS else REMIND_AGAIN_MILLIS
            is RuleDecision.Allow ->
                decision.recheckInMillis?.let { now + it.coerceIn(MIN_RECHECK_MILLIS, MAX_RECHECK_MILLIS) } ?: NEVER
        }
    }

    /** Returns false if the app could not be covered: no permission, or a payment is open. */
    private suspend fun block(rule: AppRestrictionRuleEntity, reason: BlockReason, usedMillis: Long): Boolean {
        val why = AppRules.describe(reason, rule, usedMillis)
        if (!ScreenShield.show(context, rule.appLabel, why)) {
            notifyInstead(rule.appLabel, why)
            return false
        }
        context.goHome() // Underneath the shield, so the blocked app stops playing.
        container.screenGuard.logShield(
            ShieldEventEntity(
                dayCycleId = container.dayCycleRepository.active()?.id,
                occurredAtMillis = System.currentTimeMillis(),
                packageName = rule.packageName,
                reason = reason
            )
        )
        return true
    }

    private fun notifyInstead(appLabel: String, why: String) {
        NotificationManagerCompat.from(context).safeNotify(
            NotificationIds.LIMIT,
            NotificationCompat.Builder(context, Channels.LIMITS)
                .setSmallIcon(R.drawable.ic_stat_yearzero)
                .setContentTitle("Time to leave $appLabel")
                .setContentText(why)
                .setStyle(NotificationCompat.BigTextStyle().bigText(why))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(OpenTab.pending(context, OpenTab.DISCIPLINE, NotificationIds.LIMIT))
                .setAutoCancel(true)
                .build()
        )
    }

    private companion object {
        const val POLL_MILLIS = 1_000L
        const val OVERLAP_MILLIS = 5_000L
        const val LOOKBACK_MILLIS = 3 * Times.HOUR
        const val MIN_RECHECK_MILLIS = 5_000L
        const val MAX_RECHECK_MILLIS = 15 * Times.MINUTE
        const val REMIND_AGAIN_MILLIS = 5 * Times.MINUTE
        const val MAX_DAY_MILLIS = 30 * Times.HOUR
        const val NEVER = Long.MAX_VALUE
    }
}
