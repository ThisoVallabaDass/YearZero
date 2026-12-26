package com.yearzero.app

import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.yearzero.app.core.ui.motion.LocalVoyageEffects
import com.yearzero.app.core.ui.motion.VoyageEffects
import com.yearzero.app.feature.learning.data.*
import com.yearzero.app.feature.navigation.CourseMap
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NavigationRoomTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val start: LocalDate = LocalDate.now().minusDays(3)
    private val course = LearningRoadmapEntity(1, "Sailing", "Beginner", start, 10, "Learn to sail", status = RoadmapStatus.ACTIVE, createdAtMillis = 0)
    private val topics = List(10) { i ->
        RoadmapTopicEntity(i + 1L, 1, i + 1, start.plusDays(i.toLong()), "Lesson ${i + 1}", "", completedAtMillis = if (i < 3) 1L else null)
    }

    private fun show(courses: List<LearningRoadmapEntity>, topics: List<RoadmapTopicEntity>, back: () -> Unit = {}, open: (Long) -> Unit = {}, create: (String) -> Unit = {}) = ui.runOnUiThread {
        ui.activity.setContent {
            CompositionLocalProvider(LocalVoyageEffects provides VoyageEffects(motion = false, sound = false)) {
                CourseMap(courses, courses.firstOrNull(), topics, back, open, {}, { subject, _, _, _ -> create(subject) })
            }
        }
    }

    @Test fun islandsHoldTheDaysOfTheCourse() {
        var opened = 0L
        var back = false
        show(listOf(course), topics, { back = true }, { opened = it })
        ui.onNodeWithText("3 of 10 days done · on course").assertExists()
        // Days 3-4 are where the ship lies, so they are open at first.
        ui.onNodeWithContentDescription("Days 3–4, 1 of 2 done, you are here").assertIsSelected()
        ui.onNodeWithText("Lesson 4").performClick()
        ui.runOnIdle { assertEquals(4L, opened) }
        ui.onNodeWithContentDescription("Days 9–10, 0 of 2 done").performClick()
        ui.onNodeWithText("Lesson 9").assertExists()
        ui.onNodeWithContentDescription("Back").performClick()
        ui.runOnIdle { assertEquals(true, back) }
    }

    @Test fun withoutACourseThereIsOneThingToDo() {
        var planned = ""
        show(emptyList(), emptyList(), create = { planned = it })
        ui.onNodeWithText("Plan a course").performClick()
        ui.onNodeWithText("What do you want to learn?").performTextInput("Tides")
        ui.onNodeWithText("Create").performClick()
        ui.runOnIdle { assertEquals("Tides", planned) }
    }
}
