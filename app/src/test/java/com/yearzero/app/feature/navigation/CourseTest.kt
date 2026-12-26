package com.yearzero.app.feature.navigation

import com.yearzero.app.feature.learning.data.LearningRoadmapEntity
import com.yearzero.app.feature.learning.data.RoadmapStatus
import com.yearzero.app.feature.learning.data.RoadmapTopicEntity
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class CourseTest {
    private val start = LocalDate.of(2027, 1, 1)
    private fun topics(days: Int, done: Int = 0) = List(days) { i ->
        RoadmapTopicEntity(id = i + 1L, roadmapId = 1, dayNumber = i + 1, scheduledDate = start.plusDays(i.toLong()), title = "Day ${i + 1}", objective = "", completedAtMillis = if (i < done) 1L else null)
    }

    @Test fun everyDayStandsOnExactlyOneIslandInOrder() {
        for (days in 1..60) {
            val legs = legs(topics(days).shuffled())
            assertEquals(minOf(days, 5), legs.size)
            assertEquals((1..days).toList(), legs.flatMap { leg -> leg.topics.map { it.dayNumber } })
            val sizes = legs.map { it.topics.size }
            assertTrue("$days days: $sizes", sizes.max() - sizes.min() <= 1)
            assertEquals(legs.size, legs.map { it.isle }.distinct().size)
        }
        assertTrue(legs(emptyList()).isEmpty())
    }

    @Test fun theShipLiesAtTheFirstUnfinishedLeg() {
        assertEquals(0, legs(topics(30)).here())
        assertEquals(0, legs(topics(30, done = 5)).here())
        assertEquals(1, legs(topics(30, done = 6)).here())
        assertEquals(4, legs(topics(30, done = 30)).here())
        val first = legs(topics(30, done = 6)).first()
        assertTrue(first.done)
        assertEquals("Days 1–6", first.days)
        assertEquals("Day 1", legs(topics(3)).first().days)
    }

    @Test fun progressSaysWhenDaysAreWaiting() {
        val t = topics(10, done = 2)
        assertEquals("2 of 10 days done · on course", progressLine(t, start.plusDays(2)))
        assertEquals("2 of 10 days done · 3 behind", progressLine(t, start.plusDays(5)))
        assertEquals("Course complete", progressLine(topics(4, done = 4), start.plusDays(9)))
    }

    @Test fun coursesUnderWayComeBeforeFinishedOnesAndFailedOnesAreLeftOut() {
        fun course(id: Long, status: RoadmapStatus) = LearningRoadmapEntity(id, "C$id", "Beginner", start, 10, "C$id", status = status, createdAtMillis = 0)
        val list = listOf(course(1, RoadmapStatus.COMPLETED), course(2, RoadmapStatus.FAILED), course(3, RoadmapStatus.BUILDING), course(4, RoadmapStatus.ACTIVE))
        assertEquals(listOf(3L, 4L, 1L), list.charted().map { it.id })
    }
}
