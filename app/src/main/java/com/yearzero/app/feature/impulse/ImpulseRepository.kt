package com.yearzero.app.feature.impulse

import com.yearzero.app.core.time.Times
import com.yearzero.app.feature.daycycle.data.DayCycleRepository
import com.yearzero.app.feature.impulse.data.ImpulseDao
import com.yearzero.app.feature.impulse.data.ImpulseEventEntity
import com.yearzero.app.feature.impulse.data.ImpulseOutcome
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

class ImpulseRepository(
    private val dao: ImpulseDao,
    private val dayCycles: DayCycleRepository,
    /** App install time; the streak can't predate it. */
    private val installedAt: Long
) {
    suspend fun log(outcome: ImpulseOutcome, now: Long = System.currentTimeMillis()): Long =
        dao.insertEvent(ImpulseEventEntity(dayCycleId = dayCycles.active()?.id, occurredAtMillis = now, outcome = outcome))

    suspend fun delete(id: Long) = dao.deleteEvent(id)

    /** Adult sites refused in the last seven days. */
    fun observeBlockedThisWeek(): Flow<Int> = dao.observeBlockedSince(System.currentTimeMillis() - 7 * 24 * Times.HOUR)

    /** Whole days since the last lapse you logged. */
    fun observeCleanStreakDays(): Flow<Int> =
        combine(dao.observeLastLapse(), Times.ticker(Times.HOUR)) { lastLapse, _ ->
            val since = lastLapse ?: installedAt
            ChronoUnit.DAYS.between(Times.at(since).toLocalDate(), Times.at(System.currentTimeMillis()).toLocalDate())
                .toInt().coerceAtLeast(0)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeTodayCount(): Flow<Int> = dayCycles.observeActive().flatMapLatest { cycle ->
        if (cycle == null) flowOf(0) else dao.observeCountSince(cycle.wakeAtMillis)
    }
}
