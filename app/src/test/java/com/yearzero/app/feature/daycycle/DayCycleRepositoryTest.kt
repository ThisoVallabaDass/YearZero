package com.yearzero.app.feature.daycycle

import com.yearzero.app.feature.daycycle.data.DayCycleDao
import com.yearzero.app.feature.daycycle.data.DayCycleEntity
import com.yearzero.app.feature.daycycle.data.DayCycleRepository
import com.yearzero.app.feature.daycycle.data.WakeResult
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DayCycleRepositoryTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(y: Int, m: Int, d: Int, h: Int, min: Int = 0) =
        ZonedDateTime.of(y, m, d, h, min, 0, 0, zone).toInstant().toEpochMilli()

    @Test
    fun wakeUpOpensCycleAndClosesThePreviousOne() = runBlocking {
        val dao = FakeDayCycleDao()
        val repo = DayCycleRepository(dao) { zone }

        val first = repo.wakeUp(at(2027, 1, 1, 7))
        assertTrue(first is WakeResult.Started)
        val second = repo.wakeUp(at(2027, 1, 2, 6, 45))
        assertTrue(second is WakeResult.Started)

        val day1 = dao.rows.value.single { it.logicalDate == LocalDate.of(2027, 1, 1) }
        val day2 = dao.rows.value.single { it.logicalDate == LocalDate.of(2027, 1, 2) }
        assertEquals(at(2027, 1, 2, 6, 45), day1.nextWakeAtMillis)
        assertNull(day2.nextWakeAtMillis)
    }

    @Test
    fun lateNightStaysInTheSameLogicalDayUntilTheNextWakeUp() = runBlocking {
        val dao = FakeDayCycleDao()
        val repo = DayCycleRepository(dao) { zone }
        repo.wakeUp(at(2027, 1, 1, 7))
        // 01:30 on Jan 2 is still the Jan 1 cycle: no wake-up happened yet.
        assertEquals(LocalDate.of(2027, 1, 1), dao.active()?.logicalDate)
    }

    @Test
    fun nightlySummaryUpgradesImplicitDayAndRespectsManualChanges() = runBlocking {
        val dao = FakeDayCycleDao()
        val repo = DayCycleRepository(dao) { zone }
        val wake = at(2027, 1, 2, 8)
        val start = at(2027, 1, 1, 23)
        val report = NightReport(start, wake, 2, 1, 0, 7800000, 31000000)
        repo.wakeUp(at(2027,1,1,7))
        val implicit = repo.ensureActive(wake + 60_000)
        val result = requireNotNull(repo.recordNight(wake,start,report))
        assertEquals(implicit.id,result.id)
        assertEquals(2, result.nightChecks)
        assertEquals(wake, dao.rows.value.first().nextWakeAtMillis)
        repo.adjustSleep(result.id, start, wake + 120_000)
        assertNull(repo.recordNight(wake,start,report))
        assertEquals(wake + 120_000, repo.active()?.wakeAtMillis)
    }

    @Test
    fun secondWakeUpOnSameDateIsIgnored() = runBlocking {
        val dao = FakeDayCycleDao()
        val repo = DayCycleRepository(dao) { zone }
        repo.wakeUp(at(2027, 1, 1, 7))
        val again = repo.wakeUp(at(2027, 1, 1, 9))
        assertTrue(again is WakeResult.AlreadyAwake)
        assertEquals(1, dao.rows.value.size)
    }
}

private class FakeDayCycleDao : DayCycleDao {
    val rows = MutableStateFlow<List<DayCycleEntity>>(emptyList())
    private var nextId = 1L

    override fun observeActive(): Flow<DayCycleEntity?> = rows.map { list ->
        list.filter { it.nextWakeAtMillis == null }.maxByOrNull { it.wakeAtMillis }
    }

    override suspend fun active(): DayCycleEntity? =
        rows.value.filter { it.nextWakeAtMillis == null }.maxByOrNull { it.wakeAtMillis }

    override fun observeRecent(limit: Int): Flow<List<DayCycleEntity>> =
        rows.map { list -> list.sortedByDescending { it.wakeAtMillis }.take(limit) }

    override suspend fun byLogicalDate(isoDate: String): DayCycleEntity? =
        rows.value.firstOrNull { it.logicalDate.toString() == isoDate }

    override suspend fun byId(id: Long): DayCycleEntity? = rows.value.firstOrNull { it.id == id }

    override suspend fun closedAt(wakeAtMillis: Long): DayCycleEntity? =
        rows.value.firstOrNull { it.nextWakeAtMillis == wakeAtMillis }

    override suspend fun insert(cycle: DayCycleEntity): Long {
        val id = nextId++
        rows.value = rows.value + cycle.copy(id = id)
        return id
    }

    override suspend fun update(cycle: DayCycleEntity) {
        rows.value = rows.value.map { if (it.id == cycle.id) cycle else it }
    }
}
