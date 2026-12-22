package com.yearzero.app.feature.deck

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.Switch
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yearzero.app.core.time.Times
import com.yearzero.app.core.ui.components.SectionCard
import com.yearzero.app.core.ui.components.HarborBanner
import com.yearzero.app.core.ui.components.HarborScene
import com.yearzero.app.core.ui.components.StatRow
import com.yearzero.app.core.ui.motion.HoldToConfirmButton
import com.yearzero.app.core.ui.motion.ListSkeleton
import com.yearzero.app.core.ui.motion.LiquidHeart
import com.yearzero.app.core.ui.motion.SkeletonFadeOff
import com.yearzero.app.core.ui.motion.LocalVoyageEffects
import com.yearzero.app.core.ui.motion.LocalVoyageCue
import com.yearzero.app.core.ui.motion.VoyageCue
import com.yearzero.app.core.ui.theme.ThemeMode
import com.yearzero.app.feature.daycycle.data.DayCycleEntity
import com.yearzero.app.feature.daycycle.data.sleptMillis
import com.yearzero.app.feature.hydration.HydrationStatus
import com.yearzero.app.feature.hydration.HydrationTakeoverActivity
import com.yearzero.app.feature.hydration.WaterBlue
import com.yearzero.app.feature.learning.data.RoadmapTopicEntity
import com.yearzero.app.feature.nila.Verdict
import com.yearzero.app.feature.screenguard.ScreenSummary
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun DeckScreen(
    onOpenReadiness: () -> Unit,
    onOpenDiscipline: () -> Unit,
    onOpenTopic: (Long) -> Unit,
    onOpenNila: () -> Unit,
    viewModel: DeckViewModel = viewModel(factory = DeckViewModel.Factory)
) {
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val water by viewModel.water.collectAsStateWithLifecycle()
    val streak by viewModel.cleanStreak.collectAsStateWithLifecycle()
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val missing by viewModel.missingPermissions.collectAsStateWithLifecycle()
    val dueTopics by viewModel.dueTopics.collectAsStateWithLifecycle()
    val bounty by viewModel.bounty.collectAsStateWithLifecycle()
    val verdict by viewModel.verdict.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val playCue = LocalVoyageCue.current
    LaunchedEffect(message) {
        message?.let {
            if (it.startsWith("New day started")) playCue(VoyageCue.DEPARTURE)
            snackbar.showSnackbar(it)
            viewModel.messageShown()
        }
    }

    Box(Modifier.fillMaxSize()) {
        SkeletonFadeOff(
            loading = state.loading,
            skeleton = { ListSkeleton(rows = 3) },
            content = {
                DeckContent(
                    cycle = state.activeCycle,
                    water = water,
                    streak = streak,
                    screen = screen,
                    missingPermissions = missing,
                    dueTopics = dueTopics,
                    bounty = bounty,
                    verdict = verdict,
                    onOpenTopic = onOpenTopic,
                    onOpenNila = onOpenNila,
                    onWakeUp = viewModel::wakeUpNow,
                    onLogWater = viewModel::logWater,
                    onOpenReadiness = onOpenReadiness,
                    onOpenDiscipline = onOpenDiscipline,
                    themeMode = themeMode,
                    onThemeMode = viewModel::setThemeMode,
                    onMotion = viewModel::setVoyageMotion,
                    onSound = viewModel::setVoyageSound
                )
            }
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
}

@Composable
private fun DeckContent(
    cycle: DayCycleEntity?,
    water: HydrationStatus,
    streak: Int,
    screen: ScreenSummary?,
    missingPermissions: Int,
    dueTopics: List<RoadmapTopicEntity>,
    bounty: Int,
    verdict: Verdict?,
    onOpenTopic: (Long) -> Unit,
    onOpenNila: () -> Unit,
    onWakeUp: () -> Unit,
    onLogWater: (Int) -> Unit,
    onOpenReadiness: () -> Unit,
    onOpenDiscipline: () -> Unit,
    themeMode: ThemeMode,
    onThemeMode: (ThemeMode) -> Unit,
    onMotion: (Boolean) -> Unit,
    onSound: (Boolean) -> Unit
) {
    val play = LocalVoyageCue.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HarborBanner("Deck", if (cycle == null) "Your voyage awaits" else "Your wake-to-wake voyage",
            HarborScene.SHIP, detail = cycle?.logicalDate?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)))

        if (missingPermissions > 0) {
            SectionCard(
                title = "$missingPermissions system${if (missingPermissions == 1) "" else "s"} need permission",
                subtitle = "Tap to finish setting up the guardian.",
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.clickable(onClick = onOpenReadiness)
            ) { }
        }

        SectionCard(title = "Day cycle", containerColor = MaterialTheme.colorScheme.primaryContainer) {
            if (cycle == null) {
                Text("No day cycle yet. Hold the button when you wake up to start one.")
            } else {
                StatRow(
                    Times.formatTime(cycle.wakeAtMillis) to "awake since",
                    (cycle.sleptMillis()?.let { Times.formatDuration(it) } ?: "—") to "last sleep"
                )
            }
        }

        // Keyed on the cycle so the button re-arms after a new day starts.
        key(cycle?.id) {
            HoldToConfirmButton(
                text = if (cycle == null) "Hold: I woke up" else "Hold: I woke up (start next day)",
                onConfirm = onWakeUp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth()
            )
        }

        SectionCard(title = verdict?.headline ?: "Nila's guidance", modifier = Modifier.clickable(onClick = onOpenNila)) {
            verdict?.let { Text("Next: ${it.nextStep}") } ?: Text("Start your day to receive your first verdict.")
            Text("Bounty: $bounty berries", color = MaterialTheme.colorScheme.secondary)
        }

        SectionCard(title = "Water", modifier = Modifier.clickable(onClick = onOpenDiscipline)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiquidHeart(progress = water.progress, size = 54.dp, color = WaterBlue)
                Spacer(Modifier.width(16.dp))
                Column {
                    Text("${water.consumedMl} / ${water.goalMl} ml", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        when {
                            water.goalReached -> "Goal reached!"
                            water.behindMl > 0 -> "${water.behindMl} ml behind pace"
                            else -> "On pace"
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(onClick = { play(VoyageCue.WATER); onLogWater(250) }, modifier = Modifier.weight(1f)) { Text("+250 ml") }
                Button(onClick = { play(VoyageCue.WATER); onLogWater(500) }, modifier = Modifier.weight(1f)) { Text("+500 ml") }
            }
        }

        SectionCard(title = "Discipline", modifier = Modifier.clickable(onClick = onOpenDiscipline)) {
            if (screen == null) {
                Text("Grant Usage access to see unlocks and screen time.")
                FilledTonalButton(onClick = onOpenReadiness) { Text("Set up") }
            } else {
                StatRow(
                    screen.unlocks.toString() to "unlocks",
                    Times.formatDuration(screen.screenOnMillis) to "screen time",
                    streak.toString() to "days clean"
                )
            }
        }

        dueTopics.firstOrNull()?.let { topic ->
            SectionCard(
                title = "Day ${topic.dayNumber}: ${topic.title}",
                subtitle = if (dueTopics.size > 1) "${dueTopics.size} topics waiting" else "Today's topic",
                modifier = Modifier.clickable { onOpenTopic(topic.id) }
            ) { Text(topic.objective) }
        }

        ThemeCard(themeMode, onThemeMode, onMotion, onSound)
        Spacer(Modifier.height(8.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeCard(mode: ThemeMode, onMode: (ThemeMode) -> Unit, onMotion: (Boolean) -> Unit, onSound: (Boolean) -> Unit) {
    val effects = LocalVoyageEffects.current
    val playCue = LocalVoyageCue.current
    SectionCard(title = "Appearance & effects") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { option ->
                FilterChip(
                    selected = mode == option,
                    onClick = { onMode(option) },
                    label = {
                        Text(
                            when (option) {
                                ThemeMode.SYSTEM -> "Follow phone"
                                ThemeMode.LIGHT -> "Parchment Light"
                                ThemeMode.DARK -> "Grand Line Night"
                            }
                        )
                    }
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Living ocean animations", style = MaterialTheme.typography.titleMedium)
                Text("Gentle ship, waves and nautical scenes", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = effects.motion, onCheckedChange = onMotion)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Harbor sound effects", style = MaterialTheme.typography.titleMedium)
                Text("Original short cues; no background music", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = effects.sound, onCheckedChange = onSound)
        }
        OutlinedButton(onClick = { playCue(VoyageCue.BELL) }, enabled = effects.sound) { Text("Preview ship bell") }
    }
}
