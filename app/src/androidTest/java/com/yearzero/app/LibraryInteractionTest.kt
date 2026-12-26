package com.yearzero.app

import androidx.activity.compose.setContent
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import com.yearzero.app.core.ui.motion.LocalVoyageEffects
import com.yearzero.app.core.ui.motion.VoyageEffects
import com.yearzero.app.feature.library.*
import com.yearzero.app.ui.voyage.KnowledgeSearchScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class LibraryInteractionTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()

    @Test fun reducedMotionSearchesWithoutTheRoom() {
        var prompt:Int?=null
        ui.runOnUiThread {
            ui.activity.setContent {
                CompositionLocalProvider(LocalVoyageEffects provides VoyageEffects(motion=false,sound=false)) {
                    KnowledgeSearchScreen({}, {}, {}, {prompt=it})
                }
            }
        }
        ui.onNodeWithText("Skip entrance").assertDoesNotExist()
        ui.onNode(hasText("Lessons") and hasClickAction()).performClick()
        ui.onNode(hasSetTextAction()).performTextInput("xzy-no-match")
        ui.waitUntil(8000) { ui.onAllNodesWithText("Nothing found").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithContentDescription("Clear search").performClick()
        ui.onNode(hasText("Notes") and hasClickAction()).performClick()
        ui.waitUntil(8000) { ui.onAllNodesWithText("Evening reflection").fetchSemanticsNodes().isNotEmpty() }
        ui.onNodeWithText("Evening reflection").performClick()
        ui.runOnIdle {assertEquals(0,prompt)}
    }

    @Test fun readerStartsOnMatchingChapterAndOpensOriginal() {
        var opened=false
        val book=Volume("test",1,"Sailing","## One\nRigging\n## Two\nHarbor","Edit note") { opened=true }
        ui.runOnUiThread {
            ui.activity.setContent {
                VolumeReader(book,"Harbor",false,{}, {},book.open)
            }
        }
        ui.onNodeWithText("PAGE 2   /   2").assertExists()
        ui.onNodeWithContentDescription("Previous page").performClick()
        ui.onNodeWithText("PAGE 1   /   2").assertExists()
        ui.onNodeWithContentDescription("Contents and text size").performClick()
        ui.onNodeWithText("2   Two").performScrollTo().performClick()
        ui.onNodeWithText("PAGE 2   /   2").assertExists()
        ui.onNodeWithText("Edit note").performClick()
        ui.runOnIdle {assertEquals(true,opened)}
    }
}
