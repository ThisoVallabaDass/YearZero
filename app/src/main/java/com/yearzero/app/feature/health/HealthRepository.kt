package com.yearzero.app.feature.health

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.yearzero.app.core.network.LlmRouter
import com.yearzero.app.core.time.Times
import com.yearzero.app.feature.daycycle.data.DayCycleRepository
import com.yearzero.app.feature.health.data.BodyMetricEntity
import com.yearzero.app.feature.health.data.HealthDao
import com.yearzero.app.feature.health.data.MealLogEntity
import com.yearzero.app.feature.health.data.MealQuality
import com.yearzero.app.feature.health.data.MealSlot
import com.yearzero.app.feature.health.data.WorkoutSessionEntity
import com.yearzero.app.feature.health.data.WorkoutSetEntity
import com.yearzero.app.feature.health.data.WorkoutSplit
import com.yearzero.app.feature.nila.data.BountyEventEntity
import com.yearzero.app.feature.nila.data.BountySource
import com.yearzero.app.feature.nila.data.NilaDao
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.healthDataStore: DataStore<Preferences> by preferencesDataStore(name = "health")

data class HealthConfig(
    val workoutsPerWeek: Int = 4,
    val nudgeMinute: Int = 17 * 60 + 30,
    /** Null = no target. */
    val proteinTargetG: Int? = null,
    val calorieTarget: Int? = null,
    val lastStepReading: Long? = null,
    val nextNudgeAt: Long = 0
)

class HealthSettings(context: Context) {
    private val store = context.applicationContext.healthDataStore

    val config: Flow<HealthConfig> = store.data.map { p ->
        HealthConfig(p[PER_WEEK] ?: 4, p[NUDGE] ?: (17 * 60 + 30), p[PROTEIN], p[CALORIES], p[STEP_READING], p[NEXT] ?: 0L)
    }

    suspend fun current(): HealthConfig = config.first()

    suspend fun setWorkoutsPerWeek(count: Int) {
        store.edit { it[PER_WEEK] = count.coerceIn(0, 7) }
    }

    suspend fun setNudgeMinute(minute: Int) {
        store.edit { it[NUDGE] = minute }
    }

    suspend fun setTargets(proteinG: Int?, calories: Int?) {
        store.edit {
            if (proteinG == null) it.remove(PROTEIN) else it[PROTEIN] = proteinG
            if (calories == null) it.remove(CALORIES) else it[CALORIES] = calories
        }
    }

    suspend fun setLastStepReading(reading: Long) {
        store.edit { it[STEP_READING] = reading }
    }

    suspend fun setNextNudgeAt(millis: Long) {
        store.edit { it[NEXT] = millis }
    }

    private companion object {
        val PER_WEEK = intPreferencesKey("workouts_per_week")
        val NUDGE = intPreferencesKey("nudge_minute")
        val PROTEIN = intPreferencesKey("protein_target_g")
        val CALORIES = intPreferencesKey("calorie_target")
        val STEP_READING = longPreferencesKey("last_step_reading")
        val NEXT = longPreferencesKey("next_nudge_at")
    }
}

/** Gym, food and body logs (Architecture.md 4.6). */
class HealthRepository(
    val dao: HealthDao,
    private val nilaDao: NilaDao,
    private val dayCycles: DayCycleRepository,
    val settings: HealthSettings,
    private val llm: LlmRouter
) {
    private val stepLock = Mutex()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeMealsToday(): Flow<List<MealLogEntity>> = dayCycles.observeToday().flatMapLatest { dao.observeMeals(it) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeBodyToday(): Flow<BodyMetricEntity?> = dayCycles.observeToday().flatMapLatest { dao.observeMetric(it) }

    // --- Workouts ---

    /** Starts a workout, or returns the one already running. */
    suspend fun startWorkout(split: WorkoutSplit): Long {
        dao.running()?.let { return it.id }
        val now = System.currentTimeMillis()
        return dao.insertSession(WorkoutSessionEntity(logicalDate = dayCycles.today(now), split = split, startedAtMillis = now))
    }

    suspend fun addSet(sessionId: Long, exercise: String, reps: Int, weightKg: Double) {
        val name = exercise.trim().replaceFirstChar(Char::uppercase)
        if (name.isEmpty() || reps !in 1..500 || weightKg !in 0.0..700.0) return
        dao.insertSet(WorkoutSetEntity(sessionId = sessionId, exercise = name, reps = reps, weightKg = weightKg))
    }

    /** "Last time" hint for progressive overload. */
    suspend fun lastTime(exercise: String, sessionId: Long): String? {
        val earlier = dao.earlierSets(exercise.trim(), sessionId)
        val last = earlier.firstOrNull()?.sessionId ?: return null
        val sets = earlier.filter { it.sessionId == last }.reversed()
        return "Last time: " + sets.joinToString(", ", transform = HealthRules::describe) +
            (HealthRules.best(earlier)?.let { ". Best: ${HealthRules.describe(it)}" } ?: "")
    }

    /** Ends the workout, pays its berries once, and returns any personal records. */
    suspend fun finishWorkout(sessionId: Long, minutes: Int, notes: String): List<PersonalRecord> {
        val session = dao.session(sessionId)?.takeIf { it.durationMinutes == null } ?: return emptyList()
        val sets = dao.sets(sessionId)
        dao.updateSession(session.copy(durationMinutes = minutes.coerceIn(1, 600), notes = notes.trim()))
        val records = sets.groupBy { it.exercise.lowercase() }.values
            .mapNotNull { HealthRules.record(it, dao.earlierSets(it.first().exercise, sessionId)) }
        if (sets.isNotEmpty() || minutes >= HealthRules.MIN_MINUTES) {
            val paid = minOf(records.size, HealthRules.MAX_PAID_RECORDS)
            award(BountySource.WORKOUT, HealthRules.BERRIES_WORKOUT + paid * HealthRules.BERRIES_RECORD, session.logicalDate.toString(), session.logicalDate)
        }
        return records
    }

    suspend fun discardWorkout(sessionId: Long) = dao.deleteSession(sessionId)

    suspend fun logRestDay() {
        val now = System.currentTimeMillis()
        val today = dayCycles.today(now)
        if (dao.finishedOn(today).isNotEmpty()) return
        dao.insertSession(WorkoutSessionEntity(logicalDate = today, split = WorkoutSplit.REST, startedAtMillis = now, durationMinutes = 0))
    }

    // --- Food ---

    /** Returns the meal's id. */
    suspend fun logMeal(slot: MealSlot, quality: MealQuality, description: String, proteinG: Int?, calories: Int?): Long {
        val now = System.currentTimeMillis()
        val today = dayCycles.today(now)
        val id = dao.insertMeal(
            MealLogEntity(
                logicalDate = today, eatenAtMillis = now, slot = slot, quality = quality, description = description.trim(),
                proteinG = proteinG?.coerceIn(0, 500), calories = calories?.coerceIn(0, 10_000)
            )
        )
        if (quality == MealQuality.CLEAN) award(BountySource.MEAL, HealthRules.BERRIES_CLEAN_MEAL, "$today-${slot.name.lowercase()}", today)
        return id
    }

    /** Throws LlmException when no AI can answer. */
    suspend fun estimate(description: String): MealEstimate = llm.generateObject(
        HealthRules.ESTIMATE_SYSTEM, "Meal: ${description.trim().take(500)}", HealthRules.ESTIMATE_SHAPE, 300, 2, HealthRules::parseEstimate
    )

    // --- Body ---

    suspend fun logWeight(weightKg: Double) {
        if (weightKg in 25.0..350.0) dao.setWeight(dayCycles.today(), weightKg)
    }

    suspend fun onStepReading(reading: Long) = stepLock.withLock {
        val last = settings.current().lastStepReading
        if (last == reading) return@withLock
        val steps = HealthRules.stepsSince(last, reading)
        // The reading is saved first: a crash in between may lose a few steps but never doubles them.
        settings.setLastStepReading(reading)
        if (steps > 0) dao.addSteps(dayCycles.today(), steps)
    }

    private suspend fun award(source: BountySource, berries: Int, key: String, date: java.time.LocalDate) {
        nilaDao.award(
            BountyEventEntity(
                source = source, berries = berries, logicalDate = date, occurredAtMillis = System.currentTimeMillis(),
                dedupeKey = "${source.name.lowercase()}-$key"
            )
        )
    }

    fun elapsedMinutes(session: WorkoutSessionEntity, now: Long = System.currentTimeMillis()): Int =
        ((now - session.startedAtMillis) / Times.MINUTE).toInt().coerceIn(1, 180)
}
