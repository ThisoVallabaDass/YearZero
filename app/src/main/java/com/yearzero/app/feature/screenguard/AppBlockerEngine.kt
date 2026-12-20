package com.yearzero.app.feature.screenguard

import android.accessibilityservice.AccessibilityService
import com.yearzero.app.AppContainer
import com.yearzero.app.core.time.Times
import com.yearzero.app.feature.screenguard.data.AppRestrictionRuleEntity
import com.yearzero.app.feature.screenguard.data.BlockReason
import com.yearzero.app.feature.screenguard.data.ShieldEventEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Enforces app limits (Architecture.md 4.2). Fed with foreground-app switches by
 * YearZeroGuardianService; while a limited app stays open it re-checks when the limit or
 * bedtime is due.
 */
class AppBlockerEngine(
    private val service: AccessibilityService,
    private val scope: CoroutineScope,
    private val container: AppContainer
) {
    private val rules: StateFlow<Map<String, AppRestrictionRuleEntity>> =
        container.screenGuard.observeRules()
            .map { list -> list.associateBy { it.packageName } }
            .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    @Volatile private var currentPackage: String? = null
    private var watchJob: Job? = null

    fun onForegroundApp(pkg: String) {
        if (pkg == currentPackage) return
        currentPackage = pkg
        watchJob?.cancel()
        if (rules.value[pkg] == null) return
        watchJob = scope.launch { watch(pkg) }
    }

    private suspend fun watch(pkg: String) {
        while (currentPackage == pkg) {
            val rule = rules.value[pkg] ?: return
            val now = System.currentTimeMillis()
            val (decision, used) = withContext(Dispatchers.IO) { evaluate(rule, now) }
            when (decision) {
                is RuleDecision.Block -> {
                    shield(rule, decision.reason, used)
                    return
                }
                is RuleDecision.Allow -> {
                    val wait = decision.recheckInMillis ?: return
                    delay(wait.coerceIn(MIN_RECHECK_MILLIS, MAX_RECHECK_MILLIS))
                }
            }
        }
    }

    private suspend fun evaluate(rule: AppRestrictionRuleEntity, now: Long): Pair<RuleDecision, Long> {
        val usage = container.screenUsage
        val dayStart = container.dayCycleRepository.active()?.wakeAtMillis
            ?.takeIf { now - it < MAX_DAY_MILLIS } ?: Times.startOfDay(now)
        val used = if (rule.dailyLimitMinutes != null) usage.foregroundMillis(rule.packageName, dayStart, now) else 0L
        val opens = if (rule.maxOpensPerHour != null) usage.launches(rule.packageName, now - Times.HOUR, now) else 0
        val decision = AppRules.decide(rule, used, opens, Times.minuteOfDay(now), container.routine.current().bedtime)
        return decision to used
    }

    private fun shield(rule: AppRestrictionRuleEntity, reason: BlockReason, usedMillis: Long) {
        service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        // An overlay sits above the launcher too, so there is no race with HOME and no
        // background-activity-start restriction (an activity launched here was covered and trimmed).
        ScreenShield.show(service, rule.appLabel, AppRules.describe(reason, rule, usedMillis))
        currentPackage = null
        scope.launch(Dispatchers.IO) {
            container.screenGuard.logShield(
                ShieldEventEntity(
                    dayCycleId = container.dayCycleRepository.active()?.id,
                    occurredAtMillis = System.currentTimeMillis(),
                    packageName = rule.packageName,
                    reason = reason
                )
            )
        }
    }

    private companion object {
        const val MIN_RECHECK_MILLIS = 5_000L
        const val MAX_RECHECK_MILLIS = 15 * 60_000L
        const val MAX_DAY_MILLIS = 30 * 60 * 60 * 1000L
    }
}
