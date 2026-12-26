package com.yearzero.app.feature.nila.cabin

import com.yearzero.app.core.ui.scene.*
import com.yearzero.app.feature.deck.captain.PictureStand
import com.yearzero.app.feature.nila.NilaRules
import com.yearzero.app.feature.nila.data.DailyLifeSummaryEntity
import com.yearzero.app.ui.nila.JudgedDay
import java.io.File
import java.nio.ByteBuffer
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class CaptainsCabinTest {
    private val assets = File("src/main/assets/cabin")
    private val glb = Glb.read(ByteBuffer.wrap(assets.resolve("captains_cabin.glb").readBytes()))

    @Test fun roomHasEveryMovingPartAndWritablePaper() {
        for (name in CabinRenderer.MOVING) {
            val node = requireNotNull(glb[name]) { name }
            assertTrue(name, node.vertexCount > 0 && node.indexCount > 0)
            assertEquals(node.indexBytes, glb.indices(node).remaining())
        }
        assertTrue("chart" in glb["chart"]!!.pictures)
        for (page in listOf("journal", "leaf0", "leaf1")) assertTrue(page, "journal" in glb[page]!!.pictures)
        assertTrue(glb.lights.size >= 3)
        assertTrue(glb.nodes.any { it.kind == "glass" })
    }

    @Test fun touchBoundsLieOnTheirObjects() {
        for ((item, node) in listOf(CabinObject.JOURNAL to "journal", CabinObject.DRAWER to "drawer", CabinObject.GLOBE to "globe", CabinObject.DESK to "nila")) {
            val n = requireNotNull(glb[node])
            val middle = floatArrayOf(item.bounds.x, item.bounds.y, item.bounds.z)
            for (c in 0..2) assertTrue("$item axis $c: ${middle[c]} in ${n.lo[c]}..${n.hi[c]}", middle[c] in n.lo[c] - .12f..n.hi[c] + .12f)
        }
        val lid = requireNotNull(glb["lid"])
        assertTrue(CabinObject.CHEST.bounds.x in lid.lo[0]..lid.hi[0])
    }

    @Test fun assetsAreCompleteAndFitTheDecksSheet() {
        for (name in listOf("pics", "sun", "sky", "dusk")) {
            val ktx = Ktx.read(ByteBuffer.wrap(assets.resolve("$name.ktx").readBytes()))
            for (i in 0 until ktx.levels) assertTrue(ktx.level(i).hasRemaining())
        }
        val pics = Ktx.read(ByteBuffer.wrap(assets.resolve("pics.ktx").readBytes()))
        val sheet = Ktx.read(ByteBuffer.wrap(File("src/main/assets/deck/sheet.ktx").readBytes()))
        assertEquals(listOf(sheet.format, sheet.width, sheet.height, sheet.levels), listOf(pics.format, pics.width, pics.height, pics.levels))
        for (l in listOf("day", "dusk", "night")) for (v in listOf("home", "outside")) assertTrue(assets.resolve("stills/${v}_$l.webp").length() > 0)
        assertEquals(CabinStations.HOME_LENS, CabinStations.HOME.pose(Screen(.75f), Pose()).fov, .01f)
    }

    @Test fun everythingCanBeReachedOnEveryScreen() {
        val projection = Projection()
        val p = FloatArray(2)
        for (aspect in listOf(320f / 640, 1080f / 2412, 360f / 880, 2412f / 1080, 1280f / 800)) {
            for (station in listOf(CabinStations.HOME, PictureStand(CabinStations.HOME, CabinStations.HOME_LENS))) {
                projection.set(station.pose(Screen(aspect, if (aspect > 1f) .80f else .87f), Pose()), aspect)
                for (item in CabinObject.entries) {
                    val b = item.bounds
                    assertTrue(projection.place(b.x, b.y, b.z, p))
                    // A wide screen shows a strip of the square picture, a little above its middle.
                    if (station is PictureStand) p[1] -= (aspect - 1f).coerceAtLeast(0f) * PictureStand.VERTICAL_BIAS / 2f
                    assertTrue("$item at $aspect: ${p.toList()}", p[0] in 0f..1f && p[1] in 0f..(if (aspect > 1f) .88f else .87f))
                }
            }
        }
    }

    @Test fun closeUpsKeepTheirObjectInTheFreePart() {
        val projection = Projection()
        val p = FloatArray(2)
        for (item in CabinObject.entries) for (screen in listOf(Screen(1080f / 2412, .42f), Screen(320f / 640, .40f), Screen(2412f / 1080, .8f, .5f))) {
            projection.set(item.station.pose(screen, Pose()), screen.aspect)
            val b = item.bounds
            assertTrue(projection.place(b.x, b.y, b.z, p))
            assertTrue("$item on $screen: ${p.toList()}", p[0] in 0f..screen.across && p[1] in 0f..screen.free)
        }
    }

    @Test fun theThreeLightsDiffer() {
        val light = DayLight.read(assets.resolve("light.json").readText())
        assertEquals(0f, CabinRenderer.lowSun(SkyMode.DAY.hour(0)), 0f)
        assertEquals(1f, CabinRenderer.lowSun(SkyMode.EVENING.hour(0)), 0f)
        assertEquals(1f, CabinRenderer.lowSun(SkyMode.NIGHT.hour(0)), 0f)
        assertTrue(light.at(SkyMode.NIGHT.hour(0)).stars > .5f)
        val night = Mat4.length(light.at(SkyMode.NIGHT.hour(0)).lamp)
        assertTrue(night > Mat4.length(light.at(SkyMode.DAY.hour(0)).lamp))
    }

    @Test fun journalLeavesOutWhatWasNotRecorded() {
        val day = DailyLifeSummaryEntity(LocalDate.of(2026, 12, 25), waterMl = 500, berries = 30)
        val lines = JudgedDay(day, NilaRules.judge(day, emptyList(), live = true)).lines()
        assertEquals(listOf("Water", "Berries"), lines.map { it.name })
        assertEquals("500 / 2000 ml", lines.first().value)
    }
}
