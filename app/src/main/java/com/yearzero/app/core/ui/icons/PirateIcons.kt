package com.yearzero.app.core.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * Original outline icons for the nautical theme, drawn on a 24x24 grid.
 * They are stroked in black so Icon(tint = ...) recolors them like Material icons.
 */
object PirateIcons {

    private fun outline(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).path(
            fill = null,
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.8f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block
        ).build()

    /** Original two-sail explorer icon. */
    val ExplorerShip: ImageVector by lazy {
        outline("ExplorerShip") {
            moveTo(3f, 15f); lineTo(21f, 15f); lineTo(17.5f, 19f); lineTo(7f, 19f); close()
            moveTo(11f, 2.5f); lineTo(11f, 15f); moveTo(9f, 5f); lineTo(3.5f, 13f); lineTo(9f, 13f); close()
            moveTo(13f, 4f); lineTo(19f, 13f); lineTo(13f, 13f); close()
            moveTo(2f, 22f); curveTo(4f, 20f, 6f, 20f, 8f, 22f); curveTo(10f, 20f, 14f, 20f, 16f, 22f); curveTo(18f, 20f, 20f, 20f, 22f, 22f)
        }
    }

    val NilaMoon by lazy {
        outline("NilaMoon") {
            moveTo(11f, 2f)
            curveTo(-3f, 5f, 2f, 24f, 15f, 21f)
            curveTo(18f, 20f, 20f, 18f, 21f, 15f)
            curveTo(13f, 18f, 6f, 10f, 11f, 2f)
            close()
            moveTo(17f, 3f); lineTo(17f, 9f)
            moveTo(14f, 6f); lineTo(20f, 6f)
        }
    }

    val SignalLantern: ImageVector by lazy {
        outline("SignalLantern") {
            moveTo(9f, 5f); lineTo(9f, 3f); lineTo(15f, 3f); lineTo(15f, 5f)
            moveTo(7f, 6f); lineTo(17f, 6f); lineTo(19f, 19f); lineTo(5f, 19f); close()
            moveTo(4f, 21f); lineTo(20f, 21f)
            moveTo(12f, 8f); lineTo(14.5f, 12.5f); lineTo(12f, 17f); lineTo(9.5f, 12.5f); close()
            moveTo(2f, 10f); lineTo(4f, 11f); moveTo(22f, 10f); lineTo(20f, 11f)
        }
    }

    /** Voyage tab: a folded treasure map with an X. */
    val TreasureMap: ImageVector by lazy {
        outline("TreasureMap") {
            moveTo(3f, 6f)
            lineTo(9f, 4f)
            lineTo(15f, 6f)
            lineTo(21f, 4f)
            lineTo(21f, 18f)
            lineTo(15f, 20f)
            lineTo(9f, 18f)
            lineTo(3f, 20f)
            close()
            moveTo(9f, 4f)
            lineTo(9f, 18f)
            moveTo(15f, 6f)
            lineTo(15f, 20f)
            // X marks the spot
            moveTo(16.6f, 10.2f)
            lineTo(19f, 12.6f)
            moveTo(19f, 10.2f)
            lineTo(16.6f, 12.6f)
        }
    }

    /** Discipline & Health tab: a compass for staying on course. */
    val LogPose: ImageVector by lazy {
        outline("LogPose") {
            moveTo(3f, 12f)
            arcToRelative(9f, 9f, 0f, true, true, 18f, 0f)
            arcToRelative(9f, 9f, 0f, true, true, -18f, 0f)
            close()
            // Needle
            moveTo(12f, 5.5f)
            lineTo(14f, 12f)
            lineTo(12f, 18.5f)
            lineTo(10f, 12f)
            close()
            moveTo(10f, 12f)
            lineTo(14f, 12f)
        }
    }

    /** Vault tab: a treasure chest. */
    val TreasureChest: ImageVector by lazy {
        outline("TreasureChest") {
            // Lid
            moveTo(4f, 10f)
            curveTo(4f, 6.2f, 6f, 5f, 12f, 5f)
            curveTo(18f, 5f, 20f, 6.2f, 20f, 10f)
            close()
            // Box
            moveTo(4f, 10f)
            lineTo(4f, 19f)
            lineTo(20f, 19f)
            lineTo(20f, 10f)
            // Lock
            moveTo(10.8f, 9f)
            lineTo(13.2f, 9f)
            lineTo(13.2f, 13f)
            lineTo(10.8f, 13f)
            close()
        }
    }

    /** A captain's wheel: rim, hub and eight handles. */
    val Helm: ImageVector by lazy {
        outline("Helm") {
            circle(12f, 12f, 6.2f)
            circle(12f, 12f, 1.9f)
            for (k in 0 until 8) {
                val a = Math.PI * k / 4
                val x = kotlin.math.sin(a).toFloat(); val y = -kotlin.math.cos(a).toFloat()
                moveTo(12f + x * 1.9f, 12f + y * 1.9f); lineTo(12f + x * 9.6f, 12f + y * 9.6f)
            }
        }
    }

    /** An open notebook with a quill. */
    val Notebook: ImageVector by lazy {
        outline("Notebook") {
            moveTo(12f, 7f); curveTo(9.5f, 5.2f, 6f, 5f, 3f, 5.6f); lineTo(3f, 18.4f); curveTo(6f, 17.8f, 9.5f, 18f, 12f, 19.8f)
            curveTo(14.5f, 18f, 18f, 17.8f, 21f, 18.4f); lineTo(21f, 11f)
            moveTo(12f, 7f); lineTo(12f, 19.8f)
            moveTo(21.5f, 2.5f); curveTo(18f, 3.2f, 15.8f, 6f, 15f, 11.5f); moveTo(21.5f, 2.5f); curveTo(21.4f, 6f, 19.6f, 8.6f, 15.8f, 9f)
        }
    }

    /** Two study cards, one behind the other. */
    val Cards: ImageVector by lazy {
        outline("Cards") {
            moveTo(9f, 6.5f); lineTo(20f, 6.5f); lineTo(20f, 20.5f); lineTo(9f, 20.5f); close()
            moveTo(9f, 17.2f); lineTo(5.6f, 17.8f); lineTo(3.6f, 5f); lineTo(14f, 3.3f); lineTo(14.4f, 6.5f)
            moveTo(12.2f, 11f); lineTo(16.8f, 11f); moveTo(12.2f, 14.5f); lineTo(15.4f, 14.5f)
        }
    }

    /** A blacksmith's anvil, for the gym. */
    val Anvil: ImageVector by lazy {
        outline("Anvil") {
            moveTo(7f, 6f); lineTo(21f, 6f); curveTo(20.4f, 9f, 18.4f, 10.6f, 15.4f, 11f); lineTo(15.4f, 14f); lineTo(18f, 18.6f); lineTo(8f, 18.6f); lineTo(10.6f, 14f)
            lineTo(10.6f, 11.4f); curveTo(6.6f, 11.4f, 3.8f, 10f, 3f, 7.4f); lineTo(7f, 7.4f); close()
        }
    }

    /** A telescope on the lookout. */
    val Spyglass: ImageVector by lazy {
        outline("Spyglass") {
            moveTo(2.6f, 14.8f); lineTo(4.2f, 18.6f); lineTo(9.4f, 16.2f); lineTo(8f, 12.8f); close()
            moveTo(8f, 12.8f); lineTo(14.2f, 9.6f); lineTo(16f, 13.6f); lineTo(9.4f, 16.2f)
            moveTo(14.2f, 9.6f); lineTo(19.4f, 6.6f); lineTo(21.6f, 11.4f); lineTo(16f, 13.6f)
            moveTo(11f, 15.6f); lineTo(8.6f, 21.4f); moveTo(12.4f, 15.2f); lineTo(15f, 21.4f)
        }
    }

    /** The ship's bell. */
    val ShipBell: ImageVector by lazy {
        outline("ShipBell") {
            moveTo(12f, 2.6f); lineTo(12f, 5f)
            moveTo(12f, 5f); curveTo(8f, 5f, 7.4f, 8.4f, 7.2f, 12f); curveTo(7f, 15f, 5.6f, 15.8f, 4.4f, 17.6f); lineTo(19.6f, 17.6f)
            curveTo(18.4f, 15.8f, 17f, 15f, 16.8f, 12f); curveTo(16.6f, 8.4f, 16f, 5f, 12f, 5f)
            circle(12f, 19.8f, 1.5f)
        }
    }

    /** A water cask. */
    val Cask: ImageVector by lazy {
        outline("Cask") {
            moveTo(7f, 3.5f); lineTo(17f, 3.5f); curveTo(19.4f, 8.6f, 19.4f, 15.4f, 17f, 20.5f); lineTo(7f, 20.5f); curveTo(4.6f, 15.4f, 4.6f, 8.6f, 7f, 3.5f); close()
            moveTo(5.8f, 8f); lineTo(18.2f, 8f); moveTo(5.8f, 16f); lineTo(18.2f, 16f)
        }
    }

    /** Sound on: a speaking trumpet with two waves. */
    val SoundOn: ImageVector by lazy {
        outline("SoundOn") {
            moveTo(3.5f, 9.5f); lineTo(7f, 9.5f); lineTo(12f, 5f); lineTo(12f, 19f); lineTo(7f, 14.5f); lineTo(3.5f, 14.5f); close()
            moveTo(15.4f, 9.2f); curveTo(16.9f, 10.8f, 16.9f, 13.2f, 15.4f, 14.8f)
            moveTo(18.2f, 6.6f); curveTo(21.2f, 9.6f, 21.2f, 14.4f, 18.2f, 17.4f)
        }
    }

    /** Sound off: the trumpet with a cross. */
    val SoundOff: ImageVector by lazy {
        outline("SoundOff") {
            moveTo(3.5f, 9.5f); lineTo(7f, 9.5f); lineTo(12f, 5f); lineTo(12f, 19f); lineTo(7f, 14.5f); lineTo(3.5f, 14.5f); close()
            moveTo(15.6f, 9.4f); lineTo(20.8f, 14.6f); moveTo(20.8f, 9.4f); lineTo(15.6f, 14.6f)
        }
    }

    private fun PathBuilder.circle(x: Float, y: Float, r: Float) {
        moveTo(x - r, y)
        arcToRelative(r, r, 0f, true, true, r * 2f, 0f)
        arcToRelative(r, r, 0f, true, true, -r * 2f, 0f)
        close()
    }
}
