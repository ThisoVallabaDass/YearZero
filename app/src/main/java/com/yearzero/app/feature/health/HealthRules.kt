package com.yearzero.app.feature.health

import com.yearzero.app.core.network.int
import com.yearzero.app.core.network.text
import com.yearzero.app.feature.health.data.MealQuality
import com.yearzero.app.feature.health.data.WorkoutSetEntity
import com.yearzero.app.feature.health.data.WorkoutSplit
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlinx.serialization.json.JsonObject

data class PersonalRecord(val exercise: String, val text: String)

data class FoodPreset(val name: String, val quality: MealQuality, val proteinG: Int, val calories: Int)

data class MealEstimate(val proteinG: Int, val calories: Int, val quality: MealQuality)

/** Pure health maths, so it can be unit-tested. */
object HealthRules {
    const val BERRIES_WORKOUT = 40
    const val BERRIES_RECORD = 10
    const val MAX_PAID_RECORDS = 3
    const val BERRIES_CLEAN_MEAL = 5
    /** A check-in with no sets must last at least this long to earn berries. */
    const val MIN_MINUTES = 10

    // --- Training ---

    /** Epley estimate, so 60 kg x 8 can be compared with 70 kg x 3. */
    fun oneRepMax(weightKg: Double, reps: Int): Double = if (reps <= 1) weightKg else weightKg * (1 + reps / 30.0)

    fun best(sets: List<WorkoutSetEntity>): WorkoutSetEntity? =
        sets.maxWithOrNull(compareBy({ oneRepMax(it.weightKg, it.reps) }, { it.reps }))

    /** What improved on every earlier session. A first-ever exercise is a baseline, not a record. */
    fun record(today: List<WorkoutSetEntity>, earlier: List<WorkoutSetEntity>): PersonalRecord? {
        val now = best(today) ?: return null
        val before = best(earlier) ?: return null
        val better = if (now.weightKg > 0 || before.weightKg > 0) {
            oneRepMax(now.weightKg, now.reps) > oneRepMax(before.weightKg, before.reps) + 0.01
        } else {
            now.reps > before.reps
        }
        return if (better) PersonalRecord(now.exercise, "${describe(now)} (was ${describe(before)})") else null
    }

    fun describe(set: WorkoutSetEntity): String = if (set.weightKg > 0) "${kg(set.weightKg)} kg × ${set.reps}" else "${set.reps} reps"

    fun kg(value: Double): String = if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(java.util.Locale.US, value)

    fun weekStart(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun workoutsThisWeek(days: Collection<LocalDate>, today: LocalDate): Int =
        days.toSet().count { it >= weekStart(today) && it <= today }

    /** Weeks in a row that met [target]. The running week counts once it is met and never breaks the streak. */
    fun weekStreak(days: Collection<LocalDate>, target: Int, today: LocalDate): Int {
        val perWeek = days.toSet().groupingBy(::weekStart).eachCount()
        var week = weekStart(today)
        var streak = if ((perWeek[week] ?: 0) >= target) 1 else 0
        week = week.minusWeeks(1)
        while ((perWeek[week] ?: 0) >= target) {
            streak++
            week = week.minusWeeks(1)
        }
        return streak
    }

    /** Nudge only while the weekly target is still open and today has no workout or rest day. */
    fun shouldNudge(workoutDays: Collection<LocalDate>, loggedToday: Boolean, target: Int, today: LocalDate): Boolean =
        !loggedToday && target > 0 && workoutsThisWeek(workoutDays, today) < target

    val STARTERS: Map<WorkoutSplit, List<String>> = mapOf(
        WorkoutSplit.PUSH to listOf("Bench press", "Overhead press", "Incline dumbbell press", "Triceps pushdown", "Push-up"),
        WorkoutSplit.PULL to listOf("Deadlift", "Lat pulldown", "Barbell row", "Pull-up", "Biceps curl"),
        WorkoutSplit.LEGS to listOf("Squat", "Leg press", "Romanian deadlift", "Leg curl", "Calf raise"),
        WorkoutSplit.CUSTOM to listOf("Squat", "Bench press", "Deadlift", "Plank")
    )

    /** The user's own recent exercises first, then the usual ones. */
    fun suggestions(split: WorkoutSplit, recent: List<String>): List<String> =
        (recent + STARTERS[split].orEmpty()).distinctBy { it.lowercase() }.take(10)

    // --- Food ---

    /** Typical home portions; approximate on purpose. */
    val PRESETS = listOf(
        FoodPreset("3 eggs", MealQuality.CLEAN, 18, 230),
        FoodPreset("Chicken breast 150 g", MealQuality.CLEAN, 45, 250),
        FoodPreset("Whey scoop", MealQuality.CLEAN, 24, 120),
        FoodPreset("Oats, milk and banana", MealQuality.CLEAN, 14, 380),
        FoodPreset("Paneer 100 g", MealQuality.CLEAN, 18, 290),
        FoodPreset("Curd bowl", MealQuality.CLEAN, 7, 130),
        FoodPreset("Dal and rice", MealQuality.BALANCED, 15, 450),
        FoodPreset("2 rotis and sabzi", MealQuality.BALANCED, 10, 350),
        FoodPreset("Idli and sambar", MealQuality.BALANCED, 9, 300),
        FoodPreset("Chicken biryani plate", MealQuality.BALANCED, 30, 700),
        FoodPreset("Burger and fries", MealQuality.JUNK, 22, 850),
        FoodPreset("2 pizza slices", MealQuality.JUNK, 22, 570),
        FoodPreset("Samosa", MealQuality.JUNK, 4, 260)
    )

    const val ESTIMATE_SYSTEM =
        "You estimate nutrition for one meal from a short description, assuming typical portions where none are given (Indian " +
            "home portions for Indian food). quality is CLEAN for whole or high-protein food, BALANCED for ordinary home-cooked " +
            "or mixed food, JUNK for fried, sugary or highly processed food."
    const val ESTIMATE_SHAPE = """{"protein_g":0,"calories":0,"quality":"CLEAN|BALANCED|JUNK"}"""

    fun parseEstimate(json: JsonObject): MealEstimate {
        val protein = json.int("protein_g")
        val calories = json.int("calories")
        val quality = MealQuality.entries.firstOrNull { it.name == json.text("quality").uppercase() }
        require(protein != null && protein in 0..300) { "protein_g must be a whole number from 0 to 300" }
        require(calories != null && calories in 0..5_000) { "calories must be a whole number from 0 to 5000" }
        require(protein * 4 <= calories + 40) { "protein_g is too high for that many calories" }
        requireNotNull(quality) { "quality must be CLEAN, BALANCED or JUNK" }
        return MealEstimate(protein, calories, quality)
    }

    // --- Steps ---

    /**
     * Android's step counter only grows, and restarts at zero on reboot. Returns the steps taken
     * since [last], or 0 for the very first reading (those steps can't be dated).
     */
    fun stepsSince(last: Long?, reading: Long): Int = when {
        last == null -> 0
        reading < last -> reading.toInt()
        else -> (reading - last).toInt()
    }
}
