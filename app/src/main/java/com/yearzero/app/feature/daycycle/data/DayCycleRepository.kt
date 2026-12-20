package com.yearzero.app.feature.daycycle.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow

sealed interface WakeResult {
    data class Started(val cycleId: Long) : WakeResult
    /** A cycle for that logical date already exists; nothing was changed. */
    data class AlreadyAwake(val cycle: DayCycleEntity) : WakeResult
}

class DayCycleRepository(
    private val dao: DayCycleDao,
    private val zone: () -> ZoneId = ZoneId::systemDefault
) {
    fun observeActive(): Flow<DayCycleEntity?> = dao.observeActive()

    fun observeRecent(limit: Int = 14): Flow<List<DayCycleEntity>> = dao.observeRecent(limit)

    /**
     * Records a wake-up. The logical date is the calendar date of the wake-up, so a cycle that
     * starts at 07:00 on Jan 1 stays "Jan 1" until the next wake-up, even after midnight.
     */
    suspend fun wakeUp(
        wakeAtMillis: Long,
        sleepStartMillis: Long? = null,
        source: SleepSource = SleepSource.MANUAL
    ): WakeResult {
        val date = logicalDateFor(wakeAtMillis)
        dao.byLogicalDate(date.toString())?.let { return WakeResult.AlreadyAwake(it) }
        val id = dao.startNewCycle(
            DayCycleEntity(
                logicalDate = date,
                wakeAtMillis = wakeAtMillis,
                sleepStartMillis = sleepStartMillis,
                sleepSource = source
            )
        )
        return WakeResult.Started(id)
    }

    fun logicalDateFor(wakeAtMillis: Long): LocalDate =
        Instant.ofEpochMilli(wakeAtMillis).atZone(zone()).toLocalDate()
}
