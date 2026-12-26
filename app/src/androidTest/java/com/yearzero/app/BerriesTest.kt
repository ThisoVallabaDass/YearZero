package com.yearzero.app

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.yearzero.app.core.database.YearZeroDatabase
import com.yearzero.app.feature.nila.data.*
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class BerriesTest {
    @get:Rule val migrations = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), YearZeroDatabase::class.java)
    private val today = LocalDate.of(2027, 1, 1)

    @Test fun berriesAlreadyEarnedSurviveTheUpgrade() {
        val name = "berries-migration-test"
        migrations.createDatabase(name, 9).use {
            it.execSQL("INSERT INTO bounty_events (source,berries,logical_date,occurred_at_millis,dedupe_key) VALUES ('WATER',20,'2026-12-26',1,'water-2026-12-26')")
        }
        migrations.runMigrationsAndValidate(name, 10, true).use {
            it.query("SELECT SUM(berries) FROM bounty_events").use { row -> assertTrue(row.moveToFirst()); assertEquals(20, row.getInt(0)) }
            it.query("SELECT COUNT(*) FROM treats_taken").use { row -> assertTrue(row.moveToFirst()); assertEquals(0, row.getInt(0)) }
        }
    }

    @Test fun treatsAreTakenOnlyWithBerriesEnoughAndCanBeHandedBack() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, YearZeroDatabase::class.java).build()
        try {
            val dao = db.nilaDao()
            dao.award(BountyEventEntity(source = BountySource.TOPIC, berries = 100, logicalDate = today, occurredAtMillis = 1, dedupeKey = "a"))
            dao.addTreat(TreatEntity(name = "Film night", price = 60, createdAtMillis = 1))
            val film = dao.observeTreats().first().single()
            assertTrue(dao.take(film, today, 2))
            assertEquals(40, dao.bounty())
            assertFalse(dao.take(film, today, 3))
            assertEquals(40, dao.observeBounty().first())
            // Spending never lowers what a day has earned.
            assertEquals(100, dao.observeEarned().first())
            assertEquals(100, dao.berriesOn(today))
            assertEquals(listOf(SourceBerries(BountySource.TOPIC, 100)), dao.observeSources(today).first())
            dao.deleteTreat(film.id)
            // With plenty of berries, a double tap still takes one; a moment later another may follow.
            dao.award(BountyEventEntity(source = BountySource.TOPIC, berries = 500, logicalDate = today, occurredAtMillis = 1, dedupeKey = "b"))
            assertTrue(dao.take(film, today, 10_000))
            assertFalse(dao.take(film, today, 10_150))
            assertEquals(480, dao.bounty())
            dao.returnTreat(dao.observeTaken(1).first().single().id)
            dao.returnTreat(dao.observeTaken(1).first().single().id)
            assertEquals(600, dao.bounty())
            assertTrue(dao.take(film, today, 20_000))
            val taken = dao.observeTaken(5).first().single()
            assertEquals("Film night", taken.name)
            dao.returnTreat(taken.id)
            assertEquals(600, dao.bounty())
        } finally { db.close() }
    }
}
