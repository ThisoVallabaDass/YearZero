package com.yearzero.app.feature.learning

import java.time.LocalDate

/** Ported from Intellora's progress_service.py, with the 1/3/7/14/30-day schedule from Build.md. */
object ProgressRules {
    const val PASS_PERCENT = 60
    const val BERRIES_TOPIC = 50
    const val BERRIES_PER_CORRECT = 10
    const val BERRIES_REVIEW = 2
    private val INTERVALS = intArrayOf(1, 3, 7, 14, 30)

    /** Returns the new streak and the next review date. */
    fun review(streak: Int, remembered: Boolean, today: LocalDate): Pair<Int, LocalDate> {
        val next = if (remembered) streak + 1 else 0
        return next to today.plusDays(INTERVALS[next.coerceAtMost(INTERVALS.lastIndex)].toLong())
    }

    fun scorePercent(correct: Int, total: Int): Int = if (total == 0) 0 else correct * 100 / total

    /**
     * Days in a row with study, ending today. Today not being done yet does not break the streak,
     * it just isn't counted.
     */
    fun streak(studyDays: Set<LocalDate>, today: LocalDate): Int {
        var day = if (today in studyDays) today else today.minusDays(1)
        var count = 0
        while (day in studyDays) {
            count++
            day = day.minusDays(1)
        }
        return count
    }
}
