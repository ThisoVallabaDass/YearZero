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

    /** A glowing brass radio lantern — Nila's own nautical symbol. */
    val SignalLantern: ImageVector by lazy {
        outline("SignalLantern") {
            moveTo(9f, 5f); lineTo(9f, 3f); lineTo(15f, 3f); lineTo(15f, 5f)
            moveTo(7f, 6f); lineTo(17f, 6f); lineTo(19f, 19f); lineTo(5f, 19f); close()
            moveTo(4f, 21f); lineTo(20f, 21f)
            moveTo(12f, 8f); lineTo(14.5f, 12.5f); lineTo(12f, 17f); lineTo(9.5f, 12.5f); close()
            moveTo(2f, 10f); lineTo(4f, 11f); moveTo(22f, 10f); lineTo(20f, 11f)
        }
    }

    /** Deck tab: a straw hat (brim ellipse, domed crown, band). */
    val StrawHat: ImageVector by lazy {
        outline("StrawHat") {
            // Brim
            moveTo(2f, 15f)
            arcToRelative(10f, 3.2f, 0f, true, false, 20f, 0f)
            arcToRelative(10f, 3.2f, 0f, true, false, -20f, 0f)
            close()
            // Crown, meeting the top edge of the brim
            moveTo(6.5f, 12.3f)
            curveTo(6.5f, 7.6f, 8.8f, 5.6f, 12f, 5.6f)
            curveTo(15.2f, 5.6f, 17.5f, 7.6f, 17.5f, 12.3f)
            // Band
            moveTo(6.9f, 10.2f)
            lineTo(17.1f, 10.2f)
        }
    }

    /** Nila tab: a snail phone (shell spiral on a body with eye stalks). */
    val SnailPhone: ImageVector by lazy {
        outline("SnailPhone") {
            // Shell
            moveTo(4.5f, 12f)
            arcToRelative(5.5f, 5.5f, 0f, true, true, 11f, 0f)
            arcToRelative(5.5f, 5.5f, 0f, true, true, -11f, 0f)
            close()
            // Spiral
            moveTo(8f, 12f)
            arcToRelative(2f, 2f, 0f, true, true, 4f, 0f)
            arcToRelative(1.2f, 1.2f, 0f, true, true, -2.4f, 0f)
            // Body and head
            moveTo(3f, 18.5f)
            lineTo(18.5f, 18.5f)
            curveTo(20f, 18.5f, 20.5f, 17.5f, 20.5f, 16f)
            lineTo(20.5f, 10.5f)
            // Eye stalks
            moveTo(20.5f, 10.5f)
            lineTo(19.2f, 6.8f)
            moveTo(20.5f, 10.5f)
            lineTo(21.8f, 7f)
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
}
