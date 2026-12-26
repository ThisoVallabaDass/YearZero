package com.yearzero.app.feature.deck.captain

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yearzero.app.core.time.Times
import com.yearzero.app.core.ui.cabin.*
import com.yearzero.app.core.ui.icons.PirateIcons
import com.yearzero.app.core.ui.motion.HoldToConfirmButton
import com.yearzero.app.core.ui.motion.LocalSceneSettings
import com.yearzero.app.core.ui.motion.LocalVoyageCue
import com.yearzero.app.core.ui.motion.LocalVoyageEffects
import com.yearzero.app.core.ui.motion.VoyageCue
import com.yearzero.app.core.ui.scene.SceneStyle
import com.yearzero.app.core.ui.scene.SkyMode
import com.yearzero.app.core.ui.theme.ThemeMode
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
internal fun DeckPanel(
    stage: DeckStage, news: DeckNews, orders: DeckOrders, mode: ThemeMode,
    today: LocalDate, modifier: Modifier
) {
    val item = stage.focus
    val caption = when {
        stage.settings -> "Deck settings"
        item == DeckObject.WHEEL -> "Set course"
        item == DeckObject.PORT_LANTERN -> "Ship readiness"
        item == DeckObject.STARBOARD_LANTERN -> "Water check"
        else -> item?.title ?: return
    }
    val sub = when (item) {
        DeckObject.JOURNAL -> news.logHeading(today)
        else -> null
    }
    ParchmentPanel(caption, stage::back, "Close and return to deck", modifier, over = sub) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (item) {
                null -> {
                    stage.trouble?.let {
                        Text("Showing the still deck. $it", style = MaterialTheme.typography.bodySmall)
                        RopeButton("Retry 3D", stage::retry, Modifier.fillMaxWidth())
                    }
                    DeckPreferences(orders, mode)
                }
                DeckObject.WHEEL -> WheelNavigator(stage, orders)
                DeckObject.CASK, DeckObject.STARBOARD_LANTERN -> WaterLog(news, orders)
                DeckObject.JOURNAL -> {
                    news.verdict?.let {
                        Text(it.headline, style = MaterialTheme.typography.titleMedium)
                        Text(it.nextStep)
                    }
                    WaterLog(news, orders, showSchedule = false)
                    news.topics.firstOrNull()?.let {
                        BrassButton("Day ${it.dayNumber} · ${it.title}", { orders.openTopic(it.id) }, Modifier.fillMaxWidth())
                    }
                    news.log().filterNot { it.name == "Water" }.forEach { line ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(line.name, Modifier.weight(1f))
                            Text(line.value, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (news.missing > 0) DestinationRow(Heading.READINESS, orders, permissions(news.missing))
                    DestinationRow(Heading.VOYAGE, orders)
                    DestinationRow(Heading.NOTES, orders, "Read or write in the Captain’s Log")
                    DestinationRow(Heading.NILA, orders)
                }
                DeckObject.COMPASS -> {
                    val screen = news.screen
                    if (screen == null) DestinationRow(Heading.READINESS, orders, "Enable Usage access for screen time")
                    else Text("${screen.unlocks} unlocks · ${Times.formatDuration(screen.screenOnMillis)} on screen")
                    DestinationRow(Heading.DISCIPLINE, orders)
                    DestinationRow(Heading.APP_LIMITS, orders)
                    DestinationRow(Heading.HEALTH, orders)
                }
                DeckObject.PORT_LANTERN -> {
                    Text(if (news.missing > 0) permissions(news.missing) else "All systems have permission.")
                    DestinationRow(Heading.READINESS, orders)
                }
                DeckObject.BELL -> {
                    Text(news.cycle?.let { "Awake since ${Times.formatTime(it.wakeAtMillis)}." }
                        ?: "Sleep & wake")
                    Text("With Usage access, your first sustained morning unlock starts the day automatically.")
                    WakeButton(news, orders)
                    DestinationRow(Heading.DISCIPLINE, orders, "Review or adjust sleep")
                }
                // The chart and the telescope open their pages at once; the doors only lead back.
                else -> Unit
            }
        }
    }
}

@Composable
private fun WheelNavigator(stage: DeckStage, orders: DeckOrders) {
    val index = stage.heading
    val target = Heading.WHEEL[index]
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        IconButton(onClick = { stage.turnWheelTo(Math.floorMod(index - 1, Heading.WHEEL.size)) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "Previous destination")
        }
        BrassButton("Open ${target.title}", { orders.go(target) }, Modifier.weight(1f))
        IconButton(onClick = { stage.turnWheelTo((index + 1) % Heading.WHEEL.size) }) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "Next destination")
        }
    }
    Text(target.about, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center)
}

@Composable
private fun DestinationRow(heading: Heading, orders: DeckOrders, detail: String = heading.about) = DestinationRow(heading, detail) { orders.go(heading) }

@Composable
internal fun DestinationRow(heading: Heading, detail: String = heading.about, go: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = go)
            .heightIn(min = 52.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(heading.icon, null, Modifier.size(26.dp))
        Column(Modifier.weight(1f)) {
            Text(heading.title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall)
        }
        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null)
    }
}

@Composable
private fun WaterLog(news: DeckNews, orders: DeckOrders, showSchedule: Boolean = true) {
    val water = news.water
    Text("${water.consumedMl} / ${water.goalMl} ml · ${water.pace()}", style = MaterialTheme.typography.titleMedium)
    LinearProgressIndicator(progress = { water.progress }, modifier = Modifier.fillMaxWidth())
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        for (amount in listOf(250, 500)) {
            BrassButton("+$amount ml", { orders.drink(amount) }, Modifier.weight(1f))
        }
    }
    if (showSchedule) DestinationRow(Heading.DISCIPLINE, orders, "Water history and reminders")
}

@Composable
private fun WakeButton(news: DeckNews, orders: DeckOrders) {
    key(news.cycle?.id) {
        HoldToConfirmButton(
            "Hold to log wake manually",
            onConfirm = orders.wakeUp, modifier = Modifier.fillMaxWidth(),
            color = if (LocalContentColor.current.luminance() > .5f) ShipColors.Cream else ShipColors.Ocean
        )
    }
}

@Composable
internal fun DeckPreferences(orders: DeckOrders, mode: ThemeMode, view: String = "Deck view") {
    val effects = LocalVoyageEffects.current
    val options = LocalSceneSettings.current
    val play = LocalVoyageCue.current
    Text(view, style = MaterialTheme.typography.titleMedium)
    ShipChoice(listOf(SceneStyle.SCENE to "3D", SceneStyle.PICTURE to "Still", SceneStyle.LIST to "List"),
        options.style, { style -> orders.scene { it.copy(style = style) } })
    if (options.style != SceneStyle.LIST) {
        Text("Light", style = MaterialTheme.typography.titleMedium)
        ShipChoice(listOf(SkyMode.CLOCK to "Clock", SkyMode.DAY to "Morning", SkyMode.EVENING to "Evening", SkyMode.NIGHT to "Night"),
            options.sky, { sky -> orders.scene { it.copy(sky = sky) } })
        SettingToggle("Object labels", options.names) { names -> orders.scene { it.copy(names = names) } }
    }
    Text("App theme", style = MaterialTheme.typography.titleMedium)
    ShipChoice(listOf(ThemeMode.SYSTEM to "Phone", ThemeMode.LIGHT to "Light", ThemeMode.DARK to "Dark"), mode, orders.theme)
    SettingToggle("Motion", effects.motion, orders.motion)
    SettingToggle("Harbor sounds", effects.sound, orders.sound)
    var volume by remember(options.volume) { mutableFloatStateOf(options.volume) }
    Text("Volume · ${(volume * 100).roundToInt()}%")
    Slider(value = volume, onValueChange = { volume = it },
        onValueChangeFinished = { orders.scene { it.copy(volume = volume) } },
        modifier = Modifier.semantics { contentDescription = "Harbor volume" })
    RopeButton("Preview bell", { play(VoyageCue.BELL) }, Modifier.fillMaxWidth(), PirateIcons.ShipBell, effects.sound && volume > 0f)
}

@Composable
private fun SettingToggle(name: String, checked: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = change).heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}
