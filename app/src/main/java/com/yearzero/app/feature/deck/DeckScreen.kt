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
import com.yearzero.app.core.ui.components.StatRow
import com.yearzero.app.core.ui.motion.HoldToConfirmButton
import com.yearzero.app.core.ui.motion.ListSkeleton
import com.yearzero.app.core.ui.motion.LiquidHeart
import com.yearzero.app.core.ui.motion.SkeletonFadeOff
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
    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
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
                    onThemeMode = viewModel::setThemeMode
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
    onThemeMode: (ThemeMode) -> Unit
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("Deck", style = MaterialTheme.typography.headlineLarge)
        Text(
            "Your day runs from wake-up to the next wake-up.",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (missingPermissions > 0) {
            SectionCard(
                title = "$missingPermissions system${if (missingPermissions == 1) "" else "s"} need permission",
                subtitle = "Tap to finish setting up the guardian.",
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.clickable(onClick = onOpenReadiness)
            ) { }
        }

        SectionCard(title = "Today's voyage", containerColor = MaterialTheme.colorScheme.primaryContainer) {
            if (cycle == null) {
                Text("No day cycle yet. Hold the button when you wake up to start one.")
            } else {
                Text(
                    "Logical day: " + cycle.logicalDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                    style = MaterialTheme.typography.titleMedium
                )
                Text("Awake since " + Times.formatTime(cycle.wakeAtMillis))
                cycle.sleptMillis()?.let { Text("Slept ${Times.formatDuration(it)} last night") }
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

        SectionCard(title = "Water", modifier = Modifier.clickable(onClick = onOpenDiscipline)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                LiquidHeart(progress = water.progress, size = 64.dp, color = WaterBlue)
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
                Button(onClick = { onLogWater(250) }, modifier = Modifier.weight(1f)) { Text("+250 ml") }
                Button(onClick = { onLogWater(500) }, modifier = Modifier.weight(1f)) { Text("+500 ml") }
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

        SectionCard(title = verdict?.headline ?: "Nila is watching", modifier = Modifier.clickable(onClick = onOpenNila)) {
            verdict?.let { Text("Next: ${it.nextStep}") }
            Text("Bounty: $bounty berries", color = MaterialTheme.colorScheme.secondary)
        }

        ThemeCard(themeMode, onThemeMode)
        Spacer(Modifier.height(8.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeCard(mode: ThemeMode, onMode: (ThemeMode) -> Unit) {
    SectionCard(title = "Appearance") {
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
    }
}
