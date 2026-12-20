package com.yearzero.app.feature.impulse

import com.yearzero.app.core.time.Times
import com.yearzero.app.feature.daycycle.data.DayCycleRepository
import com.yearzero.app.feature.impulse.data.ImpulseDao
import com.yearzero.app.feature.impulse.data.ImpulseEventEntity
import com.yearzero.app.feature.impulse.data.ImpulseOutcome
import com.yearzero.app.feature.impulse.data.TriggerKeywordEntity
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

class ImpulseRepository(
    private val dao: ImpulseDao,
    private val dayCycles: DayCycleRepository,
    /** When the guardian started watching (app install time); the streak can't predate it. */
    private val guardSince: Long
) {
    fun observeKeywords(): Flow<List<TriggerKeywordEntity>> = dao.observeKeywords()

    fun observeMatcher(): Flow<TriggerMatcher> =
        dao.observeKeywords().map { custom -> TriggerMatcher(BuiltInTriggers.PHRASES + custom.map { it.phrase }) }

    suspend fun addKeyword(phrase: String) {
        val clean = phrase.trim().lowercase()
        if (clean.length >= 2) dao.insertKeyword(TriggerKeywordEntity(phrase = clean))
    }

    suspend fun removeKeyword(id: Long) = dao.deleteKeyword(id)

    suspend fun log(outcome: ImpulseOutcome, now: Long = System.currentTimeMillis()) {
        dao.insertEvent(ImpulseEventEntity(dayCycleId = dayCycles.active()?.id, occurredAtMillis = now, outcome = outcome))
    }

    /** Whole days since the last time you continued or were redirected. */
    fun observeCleanStreakDays(): Flow<Int> =
        combine(dao.observeLastLapse(), Times.ticker(Times.HOUR)) { lastLapse, _ ->
            val since = lastLapse ?: guardSince
            ChronoUnit.DAYS.between(Times.at(since).toLocalDate(), Times.at(System.currentTimeMillis()).toLocalDate())
                .toInt().coerceAtLeast(0)
        }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeTodayCount(): Flow<Int> = dayCycles.observeActive().flatMapLatest { cycle ->
        if (cycle == null) flowOf(0) else dao.observeCountSince(cycle.wakeAtMillis)
    }
}
