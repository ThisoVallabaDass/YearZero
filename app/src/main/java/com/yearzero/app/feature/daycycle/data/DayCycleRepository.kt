package com.yearzero.app.feature.daycycle.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

sealed interface WakeResult {
    data class Started(val cycleId: Long) : WakeResult
    /** A cycle for that logical date already exists; nothing was changed. */
    data class AlreadyAwake(val cycle: DayCycleEntity) : WakeResult
}

class DayCycleRepository(
    private val dao: DayCycleDao,
    private val zone: () -> ZoneId = ZoneId::systemDefault
) {
    // Wake-ups come from the UI, alarms and the unlock receiver; serialise them.
    private val lock = Mutex()

    fun observeActive(): Flow<DayCycleEntity?> = dao.observeActive()

    fun observeRecent(limit: Int = 14): Flow<List<DayCycleEntity>> = dao.observeRecent(limit)

    suspend fun active(): DayCycleEntity? = dao.active()

    suspend fun byLogicalDate(date: LocalDate): DayCycleEntity? = dao.byLogicalDate(date.toString())

    /** The logical day: at 00:30, before you've slept, it is still "today". Creates nothing. */
    suspend fun today(now: Long = System.currentTimeMillis()): LocalDate =
        dao.active()?.takeIf { !isStale(it, now) }?.logicalDate ?: logicalDateFor(now)

    fun observeToday(): Flow<LocalDate> = dao.observeActive().map { today() }.distinctUntilChanged()

    /**
     * Records a wake-up. The logical date is the calendar date of the wake-up, so a cycle that
     * starts at 07:00 on Jan 1 stays "Jan 1" until the next wake-up, even after midnight.
     */
    suspend fun wakeUp(
        wakeAtMillis: Long,
        sleepStartMillis: Long? = null,
        source: SleepSource = SleepSource.MANUAL
    ): WakeResult = lock.withLock {
        val date = logicalDateFor(wakeAtMillis)
        dao.byLogicalDate(date.toString())?.let { return@withLock WakeResult.AlreadyAwake(it) }
        val id = dao.startNewCycle(
            DayCycleEntity(
                logicalDate = date,
                wakeAtMillis = wakeAtMillis,
                sleepStartMillis = sleepStartMillis,
                sleepSource = source
            )
        )
        WakeResult.Started(id)
    }

    /**
     * The user tapped "I woke up". An implicit (AUTO) cycle for today is corrected to now;
     * a cycle that was already recorded or inferred is left alone.
     */
    suspend fun manualWake(now: Long, sleepStartMillis: Long?): WakeResult {
        val existing = lock.withLock { dao.byLogicalDate(logicalDateFor(now).toString()) }
        if (existing != null) {
            if (existing.sleepSource != SleepSource.AUTO) return WakeResult.AlreadyAwake(existing)
            lock.withLock {
                dao.moveWake(existing, now, sleepStartMillis ?: existing.sleepStartMillis, SleepSource.CONFIRMED)
            }
            return WakeResult.Started(existing.id)
        }
        return wakeUp(now, sleepStartMillis, SleepSource.MANUAL)
    }

    /** A delayed background check must never move a manual or confirmed wake. */
    suspend fun recordNight(wake: Long, start: Long, report: com.yearzero.app.feature.daycycle.NightReport): DayCycleEntity? =
        lock.withLock {
            val date = logicalDateFor(wake)
            val existing = dao.byLogicalDate(date.toString())
            if (existing != null && existing.sleepSource != SleepSource.AUTO) return@withLock null
            if ((dao.active()?.logicalDate ?: date) > date) return@withLock null
            val cycle = (existing ?: DayCycleEntity(logicalDate = date, wakeAtMillis = wake)).copy(
                nightChecks = report.checks, nightResets = report.resets, nightCalls = report.calls,
                longestQuiet = report.longestQuiet, quietTotal = report.quietTotal
            )
            val id = if (existing != null) {
                dao.moveWake(cycle, wake, start, SleepSource.INFERRED)
                existing.id
            } else dao.startNewCycle(cycle.copy(sleepStartMillis = start, sleepSource = SleepSource.INFERRED))
            dao.byId(id)
        }

    /** Edits a cycle's sleep window (from the Adjust dialog). */
    suspend fun adjustSleep(cycleId: Long, sleepStartMillis: Long?, wakeAtMillis: Long) = lock.withLock {
        val cycle = dao.byId(cycleId) ?: return@withLock
        dao.moveWake(cycle, wakeAtMillis, sleepStartMillis, SleepSource.CONFIRMED)
    }

    suspend fun confirm(cycleId: Long) = lock.withLock {
        val cycle = dao.byId(cycleId) ?: return@withLock
        dao.update(cycle.copy(sleepSource = SleepSource.CONFIRMED))
    }

    /**
     * The cycle that today's data belongs to. If no wake-up was recorded for a new day yet, an
     * AUTO cycle starts now so water, unlocks and other logs always have a home.
     */
    suspend fun ensureActive(now: Long): DayCycleEntity = lock.withLock {
        val active = dao.active()
        if (active != null && !isStale(active, now)) return@withLock active
        val date = logicalDateFor(now)
        dao.byLogicalDate(date.toString())?.let { return@withLock it }
        val id = dao.startNewCycle(DayCycleEntity(logicalDate = date, wakeAtMillis = now, sleepSource = SleepSource.AUTO))
        dao.byId(id)!!
    }

    /** A cycle is stale once a new calendar day has begun (after 04:00) and 20 hours have passed. */
    fun isStale(cycle: DayCycleEntity, now: Long): Boolean {
        val here = Instant.ofEpochMilli(now).atZone(zone())
        return now - cycle.wakeAtMillis > STALE_AFTER_MILLIS &&
            here.hour >= NEW_DAY_HOUR &&
            here.toLocalDate() != cycle.logicalDate
    }

    fun logicalDateFor(wakeAtMillis: Long): LocalDate =
        Instant.ofEpochMilli(wakeAtMillis).atZone(zone()).toLocalDate()

    private companion object {
        const val STALE_AFTER_MILLIS = 20 * 60 * 60 * 1000L
        const val NEW_DAY_HOUR = 4
    }
}
