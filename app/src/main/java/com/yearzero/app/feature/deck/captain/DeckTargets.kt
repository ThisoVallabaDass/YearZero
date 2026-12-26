package com.yearzero.app.feature.deck.captain

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.yearzero.app.core.ui.cabin.BrassKnob
import com.yearzero.app.core.ui.cabin.SceneTag
import com.yearzero.app.core.ui.cabin.ShipColors
import com.yearzero.app.core.ui.icons.PirateIcons
import com.yearzero.app.core.ui.motion.LocalSceneSettings
import com.yearzero.app.core.ui.motion.LocalVoyageEffects
import kotlin.math.roundToInt

/** Read the changing projection in placement only. No recomposition during pan, sway or camera travel. */
@Composable
private fun Anchor(stage: DeckStage, origin: Offset, at: () -> Offset?, content: @Composable () -> Unit) = SceneAnchor({ stage.view }, origin, at, content)

/** [view] is read so that the placement follows the camera. */
@Composable
internal fun SceneAnchor(view: () -> Int, origin: Offset, at: () -> Offset?, content: @Composable () -> Unit) {
    Layout(content = content, modifier = Modifier.fillMaxSize()) { children, limits ->
        val child = children.single().measure(limits.copy(minWidth = 0, minHeight = 0))
        layout(limits.maxWidth, limits.maxHeight) {
            view()
            val point = at()?.minus(origin) ?: return@layout
            if (point.x in 0f..limits.maxWidth.toFloat() && point.y in 0f..limits.maxHeight.toFloat()) {
                val left = (point.x - child.width / 2f).roundToInt().coerceIn(0, limits.maxWidth - child.width)
                val top = (point.y - child.height / 2f).roundToInt().coerceIn(0, limits.maxHeight - child.height)
                child.place(left, top)
            }
        }
    }
}

private fun DeckStage.centerOf(item: DeckObject) = with(item.bounds) { point(x, y, z) }

@Composable
internal fun BoxScope.DeckTargets(
    stage: DeckStage, origin: Offset, news: DeckNews, orders: DeckOrders,
    wide: Boolean, choose: (DeckObject) -> Unit
) {
    val labels = LocalSceneSettings.current.names
    val sound = LocalVoyageEffects.current.sound
    val live = stage.show == DeckStage.Show.LIVE
    val picture = stage.show == DeckStage.Show.PICTURE
    val toggle = { orders.sound(!sound) }
    val description = if (sound) "Mute harbor sounds" else "Enable harbor sounds"
    val icon = if (sound) PirateIcons.SoundOn else PirateIcons.SoundOff

    if (!wide && !stage.astray && (live || picture)) {
        Anchor(stage, origin, { stage.point(DeckObject.SOUND_STUD) }) {
            Stud(description, toggle) { if (picture) Icon(icon, null, Modifier.size(19.dp), tint = ShipColors.Cream) }
        }
        Anchor(stage, origin, { stage.point(DeckObject.SETTINGS_STUD) }) {
            Stud("Deck settings", stage::openSettings) {
                if (picture) Icon(Icons.Rounded.Settings, null, Modifier.size(19.dp), tint = ShipColors.Cream)
            }
        }
    } else {
        Row(Modifier.align(Alignment.TopEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BrassKnob(icon, description, toggle, size = 48.dp)
            BrassKnob(Icons.Rounded.Settings, "Deck settings", stage::openSettings, size = 48.dp)
        }
    }

    if (!live && !picture) return
    // The table can be below the crop on a wide or very short display.
    val compact = wide || stage.height > 0 && stage.width / stage.height > .71f
    val table = listOf(DeckObject.CHART, DeckObject.JOURNAL, DeckObject.CASK)
    if (compact) {
        Row(Modifier.align(Alignment.BottomEnd).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for ((item, name) in table.zip(listOf("Map", "Today", "Water"))) {
                TagAction(name, item.title) { choose(item) }
            }
        }
    }
    for (item in DeckObject.entries) {
        if (compact && item in table) continue
        if (item.threshold != null) continue // both doors are behind the wheel
        val short = when (item) {
            DeckObject.CHART -> "Map"
            DeckObject.JOURNAL -> "Today"
            DeckObject.WHEEL -> "Navigate"
            DeckObject.COMPASS -> "Focus"
            DeckObject.CASK -> "Water"
            DeckObject.BELL -> "Sleep"
            DeckObject.TELESCOPE -> "Search"
            else -> null
        }
        val descriptionText = when (item) {
            DeckObject.PORT_LANTERN -> "Ship readiness, ${permissions(news.missing)}"
            DeckObject.STARBOARD_LANTERN -> "Water, ${news.water.pace()}"
            DeckObject.CASK -> "Log water, ${news.water.consumedMl} of ${news.water.goalMl} ml"
            else -> listOfNotNull(item.title, short).joinToString(", ")
        }
        val w = when (item) {
            DeckObject.WHEEL, DeckObject.CHART, DeckObject.JOURNAL -> 108.dp
            DeckObject.PORT_LANTERN, DeckObject.STARBOARD_LANTERN -> 48.dp
            else -> 72.dp
        }
        val h = if (item == DeckObject.WHEEL) 104.dp else if (item == DeckObject.CASK) 76.dp else 60.dp
        key(item) {
            Anchor(stage, origin, { stage.centerOf(item) }) {
                Hotspot(stage, item, descriptionText, if (labels) short else null, w, h) {
                    stage.greeted()
                    choose(item)
                }
            }
        }
    }
    if (!stage.astray && !wide) {
        if (news.missing > 0) Anchor(stage, origin, { stage.point(-.60f, 2.82f, -2.42f) }) {
            TagAction("Set up", "Open ship readiness, ${permissions(news.missing)}") { orders.go(Heading.READINESS) }
        }
    }
}

@Composable
private fun Stud(description: String, click: () -> Unit, content: @Composable () -> Unit) {
    Box(Modifier.size(48.dp).accessibleButton(description, click), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun Hotspot(
    stage: DeckStage, item: DeckObject, description: String, label: String?, width: Dp, height: Dp, click: () -> Unit
) = SceneHotspot(item, description, label, width, height, { on -> if (on) stage.mark(item) else stage.unmark(item) }, click)

/** The place on the screen where a thing in the scene can be touched. [light] lets it glow while it is pointed at. */
@Composable
internal fun SceneHotspot(item: Any, description: String, label: String?, width: Dp, height: Dp, light: (Boolean) -> Unit, click: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val over by source.collectIsHoveredAsState()
    val down by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val lit = over || down || focused
    DisposableEffect(item, lit) {
        if (lit) light(true)
        onDispose { light(false) }
    }
    Box(
        Modifier.size(width, height).clickable(source, null, role = Role.Button, onClick = click)
            .clearAndSetSemantics {
                contentDescription = description
                role = Role.Button
                onClick { click(); true }
            },
        contentAlignment = Alignment.BottomCenter
    ) {
        if (label != null) SceneTag(label)
        else if (lit) Canvas(Modifier.matchParentSize()) {
            drawCircle(ShipColors.Amber, 18.dp.toPx(), style = Stroke(2.dp.toPx()))
        }
    }
}

internal fun Modifier.accessibleButton(name: String, action: () -> Unit) =
    clickable(role = Role.Button, onClick = action).clearAndSetSemantics {
        role = Role.Button
        contentDescription = name
        onClick { action(); true }
    }

@Composable
internal fun TagAction(label: String, name: String, action: () -> Unit) {
    Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).accessibleButton(name, action),
        contentAlignment = Alignment.Center) { SceneTag(label) }
}

@Composable
internal fun StillBoard(stage: DeckStage, origin: Offset) {
    stage.board?.let { board ->
        Anchor(stage, origin, { stage.point(.02f, 3.20f, -2.42f) }) {
            val boardWidth = with(androidx.compose.ui.platform.LocalDensity.current) { (stage.height * .28f).toDp() }
            Image(board.asImageBitmap(), null, Modifier.width(boardWidth))
        }
    }
}

internal fun DeckStage.stillHub(wide: Boolean) =
    if (wide) Offset(width * .25f, height * .41f) else Offset(width * .5f, height * .37f)

@Composable
internal fun WheelSpokes(stage: DeckStage, origin: Offset, wide: Boolean) {
    val painted = stage.show == DeckStage.Show.PICTURE
    for ((index, heading) in Heading.WHEEL.withIndex()) {
        val p = remember(index) { DeckObject.medallion(index) }
        Anchor(stage, origin, {
            if (painted) {
                val span = minOf(stage.width * .35f, stage.height * if (wide) .24f else .185f)
                stage.stillHub(wide) + Offset(p[0] / .8f * span, -(p[1] - 1.1f) / .8f * span)
            } else stage.point(p)
        }) {
            BrassKnob(heading.icon, "Select ${heading.title}", { stage.turnWheelTo(index) },
                size = 48.dp, lit = stage.heading == index)
        }
    }
}
