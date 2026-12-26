package com.yearzero.app.feature.nila

import com.yearzero.app.feature.nila.data.DailyLifeSummaryEntity
import com.yearzero.app.feature.nila.data.DayBerries
import java.time.LocalDate

data class Verdict(
    val headline: String,
    /** Good for your development. */
    val helping: List<String>,
    /** Wasting your time or wearing you down. */
    val hurting: List<String>,
    /** The one thing to do next. */
    val nextStep: String
)

/** Always-free, offline judgement of one day against your own recent days (Architecture.md 4.8). */
object NilaRules {
    /** What a finished day pays; lessons, cards, training and meals pay at once and keep their own rates. */
    const val BERRIES_WATER = 20
    const val BERRIES_SLEEP = 20
    const val BERRIES_CLEAN_DAY = 15

    private const val SLEEP_GOOD = 7 * 60
    private const val SLEEP_POOR = 6 * 60
    private const val LATE_LIMIT = 30
    private const val MIN_HISTORY = 3
    private const val STEPS_GOOD = 8_000
    private const val MEALS_BOUGHT_LIMIT = 2

    /**
     * [history] is earlier finished days, newest first. While the day is still running ([live]),
     * unfinished goals are not held against you; [waterBehindMl] says whether you're off pace.
     */
    fun judge(day: DailyLifeSummaryEntity, history: List<DailyLifeSummaryEntity>, live: Boolean, waterBehindMl: Int = 0): Verdict {
        val good = ArrayList<String>()
        val bad = ArrayList<String>()
        val steps = ArrayList<Pair<Int, String>>()

        day.sleptMinutes?.let { slept ->
            when {
                slept >= SLEEP_GOOD -> good += "Slept ${duration(slept)}."
                slept < SLEEP_POOR -> {
                    bad += "Only ${duration(slept)} of sleep."
                    steps += 70 to "Be in bed 30 minutes earlier tonight."
                }
            }
        }

        val waterDone = day.waterMl >= day.waterGoalMl
        when {
            waterDone -> {
                val streak = 1 + history.takeWhile { it.waterMl >= it.waterGoalMl }.size
                good += if (streak > 1) "Water goal reached, $streak days running." else "Water goal reached."
            }
            !live -> bad += "Water stopped at ${day.waterMl} of ${day.waterGoalMl} ml."
            waterBehindMl > 250 -> steps += 60 to "Drink ${minOf(500, waterBehindMl / 50 * 50)} ml now; you're $waterBehindMl ml behind pace."
        }

        if (day.topicsDone > 0) good += "Finished ${count(day.topicsDone, "roadmap topic")}."
        if (day.topicsOverdue > 0) {
            if (!live) bad += "${count(day.topicsOverdue, "roadmap topic")} left undone."
            steps += 90 to "Do today's roadmap topic; ${count(day.topicsOverdue, "topic")} waiting."
        }

        // A day without training may be planned rest, so only what was logged is judged.
        day.workoutMinutes?.let { good += "Trained for ${duration(it)}." }
        day.steps?.takeIf { it >= STEPS_GOOD }?.let { good += "Walked $it steps." }
        val clean = day.cleanMeals ?: 0
        val junk = day.junkMeals ?: 0
        when {
            junk >= 2 -> {
                bad += "$junk junk meals."
                steps += 55 to "Make the next meal a clean, high-protein one."
            }
            clean >= 2 && junk == 0 -> good += "$clean clean meals and no junk."
        }
        // From the Vault's Food category: a count only, never what it cost.
        day.mealsBought?.takeIf { it >= MEALS_BOUGHT_LIMIT }?.let {
            bad += "Bought ${count(it, "meal")} out."
            steps += 54 to "Eat the next meal at home."
        }

        day.lateMinutes?.takeIf { it >= LATE_LIMIT }?.let {
            bad += "${duration(it)} on the phone after bedtime."
            steps += 65 to "Put the phone away at bedtime tonight."
        }

        val usualUnlocks = average(history) { it.unlocks }
        day.unlocks?.let { unlocks ->
            if (usualUnlocks != null && usualUnlocks >= 10) {
                when {
                    unlocks > usualUnlocks * 1.25 -> bad += "Unlocked the phone $unlocks times; your usual is $usualUnlocks."
                    !live && unlocks < usualUnlocks * 0.75 -> good += "Only $unlocks unlocks; your usual is $usualUnlocks."
                }
            }
        }
        val usualScreen = average(history) { it.screenMinutes }
        day.screenMinutes?.let { screen ->
            if (usualScreen != null && usualScreen >= 30) {
                when {
                    screen > usualScreen * 1.25 -> {
                        bad += "${duration(screen)} of screen time; your usual is ${duration(usualScreen)}."
                        steps += 50 to "Leave the phone in another room for the next hour."
                    }
                    !live && screen < usualScreen * 0.75 -> good += "${duration(screen)} of screen time, well under your usual ${duration(usualScreen)}."
                }
            }
        }

        day.limitedAppMinutes?.takeIf { it >= 60 }?.let {
            bad += "${duration(it)} went to apps you chose to limit" + (day.topApp?.let { app -> " (most used overall: $app)." } ?: ".")
        }
        if (day.shieldHits >= 3) bad += "Tried to open blocked apps ${day.shieldHits} times."

        when {
            day.impulseLapses > 0 -> {
                bad += "${count(day.impulseLapses, "urge")} won today."
                steps += 80 to "Change rooms, drink water, and start a 10-minute task."
            }
            day.impulseEvents > 0 -> good += "Steered away from ${count(day.impulseEvents, "urge")}."
        }

        val headline = when {
            good.isEmpty() && bad.isEmpty() -> if (live) "The day is still young." else "Too little recorded to judge."
            bad.isEmpty() -> "A strong day."
            good.isEmpty() -> "This day is drifting off course."
            good.size >= bad.size -> "More growth than waste."
            else -> "More waste than growth."
        }
        return Verdict(headline, good, bad, steps.maxByOrNull { it.first }?.second ?: "Hold this course.")
    }

    /** Null until there are enough days to call something "usual". */
    private fun average(history: List<DailyLifeSummaryEntity>, pick: (DailyLifeSummaryEntity) -> Int?): Int? =
        history.take(7).mapNotNull(pick).takeIf { it.size >= MIN_HISTORY }?.average()?.toInt()

    /** The seven logical days ending [today], oldest first, with 0 for days that earned nothing. */
    fun berryWeek(today: LocalDate, rows: List<DayBerries>): List<DayBerries> {
        val byDate = rows.associate { it.date to it.berries }
        return (6L downTo 0L).map { back -> today.minusDays(back).let { DayBerries(it, byDate[it] ?: 0) } }
    }

    fun duration(minutes: Int): String = when {
        minutes < 60 -> "${minutes}m"
        minutes % 60 == 0 -> "${minutes / 60}h"
        else -> "${minutes / 60}h ${minutes % 60}m"
    }

    private fun count(n: Int, noun: String) = "$n $noun${if (n == 1) "" else "s"}"
}
