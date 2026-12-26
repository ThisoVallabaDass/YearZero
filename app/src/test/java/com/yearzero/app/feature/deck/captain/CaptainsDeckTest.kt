package com.yearzero.app.feature.deck.captain

import com.yearzero.app.core.ui.scene.*
import com.yearzero.app.feature.hydration.HydrationStatus
import com.yearzero.app.feature.learning.data.LearningRoadmapEntity
import com.yearzero.app.feature.learning.data.RoadmapStatus
import com.yearzero.app.feature.learning.data.RoadmapTopicEntity
import java.io.File
import java.nio.ByteBuffer
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class CaptainsDeckTest {
    private val assets = File("src/main/assets/deck")
    private val date = LocalDate.of(2026, 12, 25)

    @Test fun bundledShipHasAnimatedPartsAndWritableSurfaces() {
        val glb = Glb.read(ByteBuffer.wrap(assets.resolve("captains_deck.glb").readBytes()))
        CaptainsDeckRenderer.MOVING.forEach { name ->
            val node = requireNotNull(glb[name]) { name }
            assertTrue(node.vertexCount > 0 && node.indexCount > 0)
            assertEquals(node.indexBytes, glb.indices(node).remaining())
        }
        val wheel = requireNotNull(glb["wheel"])
        assertEquals(DeckObject.WHEEL.bounds.y, wheel.at[1], .02f)
        assertEquals(DeckObject.WHEEL.bounds.z, wheel.at[2], .02f)
        for (ink in listOf("chart", "journal")) assertTrue(glb.nodes.any { ink in it.pictures })
        // The room behind the door has a second copy of the chart texture.
        val chart = requireNotNull(glb["chart"])
        for ((index, pixel) in DeckObject.CHART_ISLE_PIXELS.withIndex()) {
            val point = glb.locate(chart, pixel[0] / 2048f, pixel[1] / 2048f)
            assertArrayEquals(DeckObject.CHART_ISLES[index], requireNotNull(point), .002f)
        }
    }

    @Test fun allTextureLevelsAndFallbackViewsArePackaged() {
        for (name in listOf("sheet", "clouds", "isles", "sun", "sky")) {
            val file = assets.resolve("$name.ktx")
            val ktx = Ktx.read(ByteBuffer.wrap(file.readBytes()))
            assertTrue(ktx.width > 0 && ktx.height > 0 && ktx.levels > 1)
            for (i in 0 until ktx.levels) assertTrue(ktx.level(i).hasRemaining())
        }
        for (light in listOf("day", "dusk", "night")) {
            for (view in listOf("helm", "arrival")) assertTrue(assets.resolve("stills/${view}_$light.webp").length() > 0)
        }
    }

    @Test fun theShipFliesOnlyItsOwnFlag() {
        assertTrue(assets.resolve("crest.png").length() > 0)
        assertFalse(assets.resolve("roger.png").exists())
        assertFalse(File("src/main/assets/crew").exists())
    }

    /** The bottom bar already leads to the tabs, so the wheel must not repeat them. */
    @Test fun theWheelOffersOnlyPagesWithoutATab() {
        val tabs = listOf(Heading.NILA, Heading.VOYAGE, Heading.DISCIPLINE, Heading.VAULT)
        assertTrue(Heading.WHEEL.none { it in tabs })
        assertEquals(Heading.WHEEL.size, Heading.WHEEL.distinct().size)
    }

    @Test fun journalAndChartUseRealProgress() {
        fun course(id: Long, status: RoadmapStatus) = LearningRoadmapEntity(
            id, "Course $id", "Beginner", date, 10, "Test", status = status, createdAtMillis = 0
        )
        val news = DeckNews(water = HydrationStatus(1, 500, 1500, 750), roadmaps = listOf(
            course(4, RoadmapStatus.BUILDING), course(2, RoadmapStatus.ACTIVE),
            course(3, RoadmapStatus.COMPLETED), course(1, RoadmapStatus.FAILED)
        ), topics = listOf(RoadmapTopicEntity(7, 2, 3, date, "Practice", "Test")))
        assertEquals(listOf(2L, 4L), news.isles.map { it.id })
        assertEquals("day 3 of 10", news.isles.first().dayLine(date.plusDays(2)))
        assertEquals("Day 3: Practice", news.chartTitle().second)
        assertTrue(news.log().contains(LogLine("Water", "500 / 1500 ml")))
        assertTrue(news.water.thirsty)
        assertFalse(news.water.copy(consumedMl = 1500).thirsty)
        assertTrue(news.log().none { it.name == "Unlocks" })
    }

    @Test fun portraitControlsAreInViewOnTallAndCompactPhones() {
        val projection = Projection()
        val p = FloatArray(2)
        for (aspect in listOf(320f / 640, 1080f / 2412, 360f / 880)) {
            val screen = Screen(aspect, .84f)
            projection.set(Stations.HELM.pose(screen, Pose()), aspect)
            for (item in listOf(DeckObject.CHART, DeckObject.JOURNAL, DeckObject.CASK, DeckObject.WHEEL, DeckObject.BELL)) {
                val b = item.bounds
                assertTrue(projection.place(b.x, b.y, b.z, p))
                assertTrue("$item at $aspect: ${p.toList()}", p[0] in 0f..1f && p[1] in 0f..screen.free)
            }
        }
    }

    @Test fun cameraCanAlwaysReturnFromADragOrZoom() {
        val rig = CameraRig(Stations.HELM)
        val base = rig.pose.copy()
        rig.drag(55f, 7f)
        rig.pinch(2f)
        rig.release(150f)
        repeat(90) { rig.update(.03f, 0f, 0f) }
        assertTrue(rig.away)
        assertTrue(kotlin.math.abs(rig.turned) <= Stations.HELM.turn + .1f)
        rig.straighten()
        repeat(30) { rig.update(.03f, 0f, 0f) }
        assertFalse(rig.away)
        assertTrue(rig.pose.near(base))
    }

    @Test fun lightingWrapsAtMidnight() {
        val light = DayLight.read(assets.resolve("light.json").readText())
        assertArrayEquals(light.at(0f).zenith, light.at(24f).zenith, .001f)
        assertTrue(light.at(SkyMode.DAY.hour(0)).stars < light.at(SkyMode.NIGHT.hour(0)).stars)
        assertEquals("dusk", pictureLight(SkyMode.CLOCK.hour(18 * 60)))
    }

    @Test fun soundEffectsStaySilentUntilEnabledAndFadeOut() {
        val synth = HarborSynth()
        val pcm = ShortArray(4096)
        synth.render(pcm)
        assertTrue(pcm.all { it.toInt() == 0 })
        synth.volume = .6f
        DeckSound.entries.forEach(synth::play)
        synth.render(pcm)
        assertTrue(pcm.any { it.toInt() != 0 })
        synth.volume = 0f
        repeat(90) { synth.render(pcm) }
        assertTrue(synth.silent)
    }
}
