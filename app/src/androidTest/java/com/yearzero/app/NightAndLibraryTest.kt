package com.yearzero.app

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.yearzero.app.core.database.YearZeroDatabase
import com.yearzero.app.feature.learning.data.*
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class NightAndLibraryTest {
    @get:Rule val migrations = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), YearZeroDatabase::class.java)

    @Test fun oldSleepHistorySurvivesUpgrade() {
        val name = "night-migration-test"
        migrations.createDatabase(name,8).use {
            it.execSQL("INSERT INTO day_cycles (logical_date,wake_at_millis,sleep_source) VALUES ('2026-12-05',123456,'MANUAL')")
        }
        migrations.runMigrationsAndValidate(name,9,true).use {
            it.query("SELECT wake_at_millis,night_checks,night_resets FROM day_cycles").use { row ->
                assertTrue(row.moveToFirst())
                assertEquals(123456L,row.getLong(0))
                assertTrue(row.isNull(1))
                assertTrue(row.isNull(2))
            }
        }
    }

    @Test fun findsLessonBodyAndDeduplicatesSources() = runBlocking {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(ctx, YearZeroDatabase::class.java).build()
        try {
            val dao = db.learningDao()
            val date = LocalDate.now()
            val course = dao.insertRoadmap(LearningRoadmapEntity(subject="Navigation",level="Basic",startDate=date,days=1,title="Coasts",createdAtMillis=1L))
            dao.insertTopics(listOf(RoadmapTopicEntity(roadmapId=course,dayNumber=1,scheduledDate=date,title="Landmarks",objective="Find north",lesson="Use a compass")))
            assertEquals("Landmarks",dao.libraryTopics("COMPASS").first().single().title)
            assertEquals(1,dao.libraryTopics("north").first().size)
            assertTrue(dao.libraryTopics("%").first().isEmpty())
            val source = KnowledgeChunkEntity(roadmapId=course,sourceUrl="https://example.org/",sourceTitle="Wind",content="Crosswind")
            dao.insertChunks(listOf(source,source.copy(content="Headwind")))
            assertEquals(1,dao.librarySources("wind").first().size)
            assertEquals("Headwind",dao.librarySources("head").first().single().content)
        } finally { db.close() }
    }
}
