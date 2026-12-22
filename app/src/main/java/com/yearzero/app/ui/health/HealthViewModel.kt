package com.yearzero.app.ui.health

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yearzero.app.AppContainer
import com.yearzero.app.appContainer
import com.yearzero.app.core.network.AiConfig
import com.yearzero.app.feature.health.GymNudge
import com.yearzero.app.feature.health.HealthConfig
import com.yearzero.app.feature.health.HealthRules
import com.yearzero.app.feature.health.MealEstimate
import com.yearzero.app.feature.health.PersonalRecord
import com.yearzero.app.feature.health.data.BodyMetricEntity
import com.yearzero.app.feature.health.data.MealLogEntity
import com.yearzero.app.feature.health.data.MealQuality
import com.yearzero.app.feature.health.data.MealSlot
import com.yearzero.app.feature.health.data.WorkoutSessionEntity
import com.yearzero.app.feature.health.data.WorkoutSplit
import com.yearzero.app.core.time.Times
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class GymWeek(val done: Int = 0, val streakWeeks: Int = 0)

data class BoughtOut(val today: Int = 0, val week: Int = 0)

/** Shared by the Health and Workout screens. */
class HealthViewModel(private val app: Application, private val c: AppContainer) : ViewModel() {
    private val health = c.health
    private fun <T> Flow<T>.state(initial: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    val config = c.healthSettings.config.state(HealthConfig())
    val ai = c.aiSettings.config.state(AiConfig())
    val running = health.dao.observeRunning().state(null as WorkoutSessionEntity?)
    val recent = health.dao.observeFinished(10).state(emptyList<WorkoutSessionEntity>())
    val meals = health.observeMealsToday().state(emptyList<MealLogEntity>())
    val body = health.observeBodyToday().state(null as BodyMetricEntity?)
    val weights = health.dao.observeWeights(30).state(emptyList<BodyMetricEntity>())
    val week = combine(health.dao.observeWorkoutDays(), c.healthSettings.config, c.dayCycleRepository.observeToday()) { days, config, today ->
        GymWeek(HealthRules.workoutsThisWeek(days, today), if (config.workoutsPerWeek == 0) 0 else HealthRules.weekStreak(days, config.workoutsPerWeek, today))
    }.state(GymWeek())

    /** Meals bought out, from the Vault: today (since you woke) and over the last 7 days. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val boughtOut = c.dayCycleRepository.observeActive().flatMapLatest { cycle ->
        val now = System.currentTimeMillis()
        val dayStart = cycle?.wakeAtMillis?.takeIf { now - it < 30 * Times.HOUR } ?: Times.startOfDay(now)
        c.foodSignal.observeMealTimes(now - 7 * 24 * Times.HOUR).map { times -> BoughtOut(times.count { it >= dayStart }, times.size) }
    }.state(BoughtOut())

    val stepsAvailable: Boolean get() = c.stepTracker.available
    fun stepsPermitted(): Boolean = c.stepTracker.permitted()

    fun refreshSteps() {
        c.stepTracker.start()
        c.stepTracker.flush()
    }

    // Workouts
    suspend fun start(split: WorkoutSplit): Long = withContext(Dispatchers.IO) { health.startWorkout(split) }
    fun sets(sessionId: Long) = health.dao.observeSets(sessionId)
    fun recentExercises(split: WorkoutSplit) = health.dao.observeRecentExercises(split)
    suspend fun lastTime(exercise: String, sessionId: Long): String? = withContext(Dispatchers.IO) { health.lastTime(exercise, sessionId) }
    fun addSet(sessionId: Long, exercise: String, reps: Int, weightKg: Double) = io { health.addSet(sessionId, exercise, reps, weightKg) }
    fun deleteSet(id: Long) = io { health.dao.deleteSet(id) }
    fun elapsed(session: WorkoutSessionEntity) = health.elapsedMinutes(session)

    /** Records from the workout just finished; null when there is nothing to show. */
    private val _finished = MutableStateFlow<List<PersonalRecord>?>(null)
    val finished: StateFlow<List<PersonalRecord>?> = _finished.asStateFlow()

    /** Runs in the app scope: saving ends the session, which removes the card that asked for it. */
    fun finish(sessionId: Long, minutes: Int, notes: String) {
        c.appScope.launch { _finished.value = health.finishWorkout(sessionId, minutes, notes) }
    }
    fun discard(sessionId: Long) = io { health.discardWorkout(sessionId) }
    fun restDay() = io { health.logRestDay() }

    // Food
    fun logMeal(slot: MealSlot, quality: MealQuality, description: String, protein: Int?, calories: Int?) =
        io { health.logMeal(slot, quality, description, protein, calories) }
    fun deleteMeal(id: Long) = io { health.dao.deleteMeal(id) }
    suspend fun estimate(description: String): MealEstimate = withContext(Dispatchers.IO) { health.estimate(description) }

    // Body and targets
    fun logWeight(kg: Double) = io { health.logWeight(kg) }
    fun setWorkoutsPerWeek(n: Int) = io { c.healthSettings.setWorkoutsPerWeek(n) }
    fun setTargets(protein: Int?, calories: Int?) = io { c.healthSettings.setTargets(protein, calories) }
    fun setNudge(minute: Int) = io { GymNudge.setMinute(app, minute) }

    private fun io(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { block() }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]!!
                HealthViewModel(app, app.appContainer)
            }
        }
    }
}
