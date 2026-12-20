package com.yearzero.app.feature.screenguard

import com.yearzero.app.feature.daycycle.BedtimeWindow
import com.yearzero.app.feature.screenguard.data.AppRestrictionRuleEntity
import com.yearzero.app.feature.screenguard.data.BlockReason

sealed interface RuleDecision {
    data class Block(val reason: BlockReason) : RuleDecision
    /** Allowed for now; check again after [recheckInMillis] (null = nothing will change on its own). */
    data class Allow(val recheckInMillis: Long?) : RuleDecision
}

object AppRules {
    fun decide(
        rule: AppRestrictionRuleEntity,
        usedTodayMillis: Long,
        opensLastHour: Int,
        minuteOfDay: Int,
        bedtime: BedtimeWindow
    ): RuleDecision {
        if (!rule.enabled) return RuleDecision.Allow(null)
        if (rule.blockDuringBedtime && bedtime.contains(minuteOfDay)) return RuleDecision.Block(BlockReason.BEDTIME)
        rule.dailyLimitMinutes?.let { limit ->
            if (usedTodayMillis >= limit * MINUTE) return RuleDecision.Block(BlockReason.DAILY_LIMIT)
        }
        rule.maxOpensPerHour?.let { max ->
            if (opensLastHour > max) return RuleDecision.Block(BlockReason.OPEN_BURST)
        }
        val rechecks = listOfNotNull(
            rule.dailyLimitMinutes?.let { it * MINUTE - usedTodayMillis },
            if (rule.blockDuringBedtime) bedtime.minutesUntilStart(minuteOfDay) * MINUTE else null
        ).filter { it > 0 }
        return RuleDecision.Allow(rechecks.minOrNull())
    }

    fun describe(reason: BlockReason, rule: AppRestrictionRuleEntity, usedTodayMillis: Long): String = when (reason) {
        BlockReason.DAILY_LIMIT ->
            "You've spent ${usedTodayMillis / MINUTE} min on ${rule.appLabel} today. Your limit is ${rule.dailyLimitMinutes} min."
        BlockReason.OPEN_BURST ->
            "You opened ${rule.appLabel} more than ${rule.maxOpensPerHour} times in the last hour. Cool down for a while."
        BlockReason.BEDTIME ->
            "Bedtime lock is on. ${rule.appLabel} opens again in the morning."
    }

    private const val MINUTE = 60_000L
}
