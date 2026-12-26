package com.yearzero.app.feature.deck.captain

import com.yearzero.app.core.ui.scene.CloseUp
import com.yearzero.app.core.ui.scene.Pose
import com.yearzero.app.core.ui.scene.Screen
import com.yearzero.app.core.ui.scene.Standpoint
import com.yearzero.app.core.ui.scene.Station
import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

/** A box in scene metres (x starboard, y up, z aft). It is what you touch and what lights up. */
class Bounds(val x0: Float, val y0: Float, val z0: Float, val x1: Float, val y1: Float, val z1: Float) {
    val x get() = (x0 + x1) / 2f
    val y get() = (y0 + y1) / 2f
    val z get() = (z0 + z1) / 2f
    val lo get() = floatArrayOf(x0, y0, z0)
    val hi get() = floatArrayOf(x1, y1, z1)
}

/**
 * The things on the deck that do something. [bounds] come from the model in tools/cabin3d; the unit
 * tests check them against the real file, so a changed model cannot leave them behind.
 */
enum class DeckObject(
    val title: String,
    val bounds: Bounds,
    /** Where the camera goes when it is chosen; null for things that act on the spot. */
    val station: Station?,
    /** Doors only: where the camera stands when we come out of the room behind it. */
    val threshold: Station? = null
) {
    WHEEL(
        "Captain's wheel", Bounds(-.64f, .46f, -3.44f, .64f, 1.74f, -3.26f),
        CloseUp(0f, 1.10f, -3.35f, 0f, -9f, 1.98f, 1.98f, fov = 52f, farthest = 5f, turn = 0f, nod = 0f)      // the headings stand round it
    ),
    CHART(
        "Nautical chart", Bounds(-.74f, .82f, -2.42f, .09f, 1.0f, -1.76f),
        CloseUp(-.323f, .90f, -2.09f, 3f, -62f, .70f, .56f, fov = 46f)
    ),
    JOURNAL(
        "Captain's journal", Bounds(.17f, .78f, -2.30f, .72f, 1.0f, -1.82f),
        CloseUp(.437f, .89f, -2.07f, -5f, -62f, .50f, .40f, fov = 44f, nearest = .6f)
    ),
    CASK(
        "Water cask", Bounds(.60f, .36f, -3.28f, 1.12f, 1.17f, -2.76f),
        CloseUp(.86f, .78f, -3.0f, -16f, -13f, .66f, .92f, fov = 46f)
    ),
    COMPASS(
        "Brass compass", Bounds(-1.14f, .60f, -3.41f, -.54f, 1.06f, -2.90f),
        CloseUp(-.88f, .93f, -3.14f, -10f, -48f, .56f, .42f, fov = 46f)
    ),
    BELL(
        "Ship's bell", Bounds(.64f, 1.20f, -3.95f, .97f, 1.86f, -3.61f),
        CloseUp(.80f, 1.50f, -3.78f, 13f, -3f, .62f, .80f, fov = 44f)
    ),
    TELESCOPE(
        "Telescope", Bounds(-1.30f, 1.14f, -4.39f, -.84f, 1.52f, -3.52f),
        CloseUp(-1.06f, 1.36f, -3.95f, -17f, -15f, .72f, .62f, fov = 48f)
    ),
    PORT_LANTERN("Port lantern", Bounds(-.76f, 2.92f, -2.56f, -.48f, 3.52f, -2.28f), CloseUp(-.60f, 3.10f, -2.42f, -9f, 13f, .62f, .74f, fov = 46f)),
    STARBOARD_LANTERN("Starboard lantern", Bounds(.52f, 2.92f, -2.56f, .80f, 3.52f, -2.28f), CloseUp(.64f, 3.10f, -2.42f, 9f, 13f, .62f, .74f, fov = 46f)),
    CABIN_DOOR(
        "Captain's Cabin", Bounds(-1.95f, -1.70f, -12.44f, -.89f, -.10f, -12.18f),
        CloseUp(-1.42f, -.92f, -12.3f, -4f, -5f, 1.35f, 1.72f, fov = 50f),
        Standpoint(-1.40f, -.74f, -11.35f, 0f, -5f, 62f, half = .25f, turn = 0f, nod = 0f)
    ),
    NAVIGATION_DOOR(
        "Navigation Room", Bounds(.89f, -1.70f, -12.44f, 1.95f, -.10f, -12.18f),
        CloseUp(1.42f, -.92f, -12.3f, 4f, -5f, 1.35f, 1.72f, fov = 50f),
        Standpoint(1.44f, -.74f, -11.35f, 0f, -5f, 62f, half = .25f, turn = 0f, nod = 0f)
    );
    companion object {
        /** The brass studs on the name board: sound on the left, settings on the right. */
        val SOUND_STUD = floatArrayOf(-.356f, 3.20f, -2.40f)
        val SETTINGS_STUD = floatArrayOf(.396f, 3.20f, -2.40f)
        val BOARD = Bounds(-.44f, 3.07f, -2.46f, .48f, 3.33f, -2.38f)

        /** The four islands on the chart that the course touches, in its order; the ink marks the courses there. */
        val CHART_ISLES = listOf(floatArrayOf(-.518f, .884f, -1.977f), floatArrayOf(-.409f, .883f, -2.085f), floatArrayOf(-.248f, .885f, -2.022f), floatArrayOf(-.128f, .882f, -2.146f))
        /** The same places on the chart's picture, in its 1024 x 768 pixels. */
        val CHART_ISLE_PIXELS = listOf(intArrayOf(184, 545), intArrayOf(373, 372), intArrayOf(627, 500), intArrayOf(835, 300))

        /** The places round the wheel where the headings stand, clockwise from the top. */
        fun medallion(index: Int): FloatArray {
            val a = index * 2f * PI.toFloat() / Heading.WHEEL.size
            return floatArrayOf(sin(a) * MEDALLIONS, 1.10f + cos(a) * MEDALLIONS, -3.35f)
        }
        private const val MEDALLIONS = .80f
    }
}

/** The place to stand, and the way in. */
object Stations {
    /** At the wheel. Everything you use every day is in view, on a narrow phone too. */
    val HELM = Standpoint(0f, 2.45f, .10f, 0f, -12f, 70f, half = .318f, turn = 34f, nod = 9f, needs = .87f)

    /** The entrance starts out over the starboard quarter, with the whole ship under sail in view. */
    val ARRIVAL = Pose(7.4f, 8.2f, 10.2f, -25f, -19f, 56f)
    val ARRIVAL_VIA = floatArrayOf(1.6f, 5.4f, 5.6f)

    /** Up to the name board, for the settings. */
    val BOARD = CloseUp(.02f, 3.20f, -2.42f, 0f, 10f, .98f, .42f, fov = 46f)
    /** A few steps toward the bow, for pages without a door of their own. */
    val AHEAD = Standpoint(0f, 2.35f, -1.6f, 0f, -6f, 58f, half = .25f, turn = 0f, nod = 0f)

    /** Between the two decks the camera has to rise over the wheel and the rail. */
    fun via(from: Pose, to: Pose): FloatArray? {
        val break_ = -5.0f
        return if ((from.z > break_) == (to.z > break_)) null else floatArrayOf((from.x + to.x) / 2f * .6f, 2.75f, -5.1f)
    }
}

/** The lens for a still picture that was taken square with [Stations.HELM]'s lens. */
class PictureStand(private val base: Station, private val lens: Float = PICTURE_LENS) : Station {
    override val turn = 0f
    override val nod = 0f
    override fun pose(screen: Screen, out: Pose): Pose {
        base.pose(Screen(.75f), out)
        val t = tan(lens / 2f * .017453292f)
        out.fov = 2f * atan(if (screen.aspect <= 1f) t else t / screen.aspect) / .017453292f
        return out
    }
    companion object {
        const val PICTURE_LENS = 70f
        const val VERTICAL_BIAS = .25f
    }
}
