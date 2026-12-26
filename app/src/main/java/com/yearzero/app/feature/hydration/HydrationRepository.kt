package com.yearzero.app.feature.hydration

import com.yearzero.app.core.time.Times
import com.yearzero.app.feature.daycycle.RoutineSettings
import com.yearzero.app.feature.daycycle.data.DayCycleEntity
import com.yearzero.app.feature.daycycle.data.DayCycleRepository
import com.yearzero.app.feature.hydration.data.WaterDao
import com.yearzero.app.feature.hydration.data.WaterIntakeEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class HydrationRepository(
    private val dao: WaterDao,
    private val dayCycles: DayCycleRepository,
    private val settings: HydrationSettings,
    private val routine: RoutineSettings
) {
    /** Live status for the active day, re-paced every minute. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeStatus(): Flow<HydrationStatus> {
        val cycleAndTotal: Flow<Pair<DayCycleEntity?, Int>> = dayCycles.observeActive().flatMapLatest { cycle ->
            if (cycle == null) flowOf(null to 0) else dao.observeTotal(cycle.id).map { cycle to it }
        }
        return combine(cycleAndTotal, settings.config, routine.routine, Times.ticker(Times.MINUTE)) { (cycle, total), cfg, r, _ ->
            buildStatus(cycle, total, cfg.goalMl, r.bedtimeMinute, System.currentTimeMillis())
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeEntries(): Flow<List<WaterIntakeEntity>> = dayCycles.observeActive().flatMapLatest { cycle ->
        if (cycle == null) flowOf(emptyList()) else dao.observeEntries(cycle.id)
    }

    /** Current status; opens today's cycle if none is active, so the day always has a home. */
    suspend fun status(now: Long = System.currentTimeMillis()): HydrationStatus {
        val cycle = dayCycles.ensureActive(now)
        return buildStatus(cycle, dao.total(cycle.id), settings.current().goalMl, routine.current().bedtimeMinute, now)
    }

    suspend fun log(amountMl: Int, now: Long = System.currentTimeMillis()): HydrationStatus {
        logEntry(amountMl, now)
        return status(now)
    }

    /** Logs a drink and returns its id, so it can be taken back. */
    suspend fun logEntry(amountMl: Int, now: Long = System.currentTimeMillis()): Long {
        val cycle = dayCycles.ensureActive(now)
        val id = dao.insert(WaterIntakeEntity(dayCycleId = cycle.id, loggedAtMillis = now, amountMl = amountMl))
        settings.onLogged()
        return id
    }

    suspend fun delete(entryId: Long) = dao.delete(entryId)

    private fun buildStatus(cycle: DayCycleEntity?, total: Int, goal: Int, bedtimeMinute: Int, now: Long): HydrationStatus {
        if (cycle == null) return HydrationStatus(null, 0, goal, 0)
        val bedtimeAt = HydrationPacer.bedtimeAfter(cycle.wakeAtMillis, bedtimeMinute, Times.zone())
        val expected = HydrationPacer.expectedByNow(goal, cycle.wakeAtMillis, bedtimeAt, now)
        return HydrationStatus(cycle.id, total, goal, expected)
    }
}
