package com.yearzero.app.feature.deck

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import com.yearzero.app.core.ui.motion.LiquidHeart
import com.yearzero.app.core.ui.motion.LocalVoyageCue
import com.yearzero.app.core.ui.motion.VoyageCue
import com.yearzero.app.core.ui.theme.ThemeMode
import com.yearzero.app.feature.daycycle.data.sleptMillis
import com.yearzero.app.feature.hydration.WaterBlue
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

import com.yearzero.app.core.ui.motion.LocalSceneSettings
import com.yearzero.app.core.ui.scene.SceneStyle
import com.yearzero.app.feature.deck.captain.CaptainsDeck
import com.yearzero.app.feature.deck.captain.DeckNews
import com.yearzero.app.feature.deck.captain.DeckOrders
import com.yearzero.app.feature.deck.captain.DeckStage
import com.yearzero.app.feature.deck.captain.Heading
import com.yearzero.app.feature.deck.captain.DeckPreferences

@Composable
fun DeckScreen(
    stage: DeckStage,
    onGo: (Heading) -> Unit,
    onOpenTopic: (Long) -> Unit,
    onOpenRoadmap: (Long) -> Unit,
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

    val options = LocalSceneSettings.current
    val roadmaps by viewModel.roadmaps.collectAsStateWithLifecycle()
    val cards by viewModel.cardsDue.collectAsStateWithLifecycle()
    val news = DeckNews(
        loading = state.loading, cycle = state.activeCycle, water = water, streak = streak, screen = screen,
        missing = missing, topics = dueTopics, cards = cards, roadmaps = roadmaps, bounty = bounty, verdict = verdict
    )
    val orders = DeckOrders(
        onGo, onOpenTopic, onOpenRoadmap, { playCue(VoyageCue.WATER); viewModel.logWater(it) },
        viewModel::wakeUpNow, viewModel::setThemeMode, viewModel::setVoyageMotion,
        viewModel::setVoyageSound, viewModel::setScene
    )
    Box(Modifier.fillMaxSize()) {
        if (options.style == SceneStyle.LIST) {
            DeckContent(news, orders, themeMode)
        } else {
            CaptainsDeck(stage, news, orders, themeMode)
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
}

@Composable
private fun DeckContent(news: DeckNews, orders: DeckOrders, themeMode: ThemeMode) {
    val cycle = news.cycle
    val water = news.water
    val screen = news.screen
    val verdict = news.verdict
    val missingPermissions = news.missing
    val onOpenReadiness = { orders.go(Heading.READINESS) }
    val onOpenDiscipline = { orders.go(Heading.DISCIPLINE) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        HarborBanner("Deck", if (cycle == null) "Your voyage awaits" else "Your wake-to-wake voyage",
            HarborScene.SHIP, detail = cycle?.logicalDate?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)))

        OutlinedButton(onClick = { orders.scene { it.copy(style = SceneStyle.SCENE) } }, modifier = Modifier.fillMaxWidth()) {
            Text("Open 3D deck")
        }
        if (missingPermissions > 0) {
            SectionCard(
                title = if (missingPermissions == 1) "1 system needs permission" else "$missingPermissions systems need permission",
                subtitle = "Tap to finish setting up YearZero.",
                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.clickable(onClick = onOpenReadiness)
            ) { }
        }

        SectionCard(title = "Day cycle", containerColor = MaterialTheme.colorScheme.primaryContainer) {
            if (cycle == null) {
                Text("With Usage access, sustained morning use starts your day automatically.")
            } else {
                StatRow(
                    Times.formatTime(cycle.wakeAtMillis) to "awake since",
                    (cycle.sleptMillis()?.let { Times.formatDuration(it) } ?: "—") to "last sleep"
                )
            }
        }

        // Keyed on the cycle so the button re-arms after a new day starts.
        if (cycle?.logicalDate != java.time.LocalDate.now()) key(cycle?.id) {
            HoldToConfirmButton(
                text = "Hold to log wake manually",
                onConfirm = orders.wakeUp,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth()
            )
        }

        SectionCard(title = verdict?.headline ?: "Nila's guidance", modifier = Modifier.clickable { orders.go(Heading.NILA) }) {
            verdict?.let { Text("Next: ${it.nextStep}") } ?: Text("Start your day to receive your first verdict.")
            Text("Bounty: ${news.bounty} berries", color = MaterialTheme.colorScheme.secondary)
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
                Button(onClick = { orders.drink(250) }, modifier = Modifier.weight(1f)) { Text("+250 ml") }
                Button(onClick = { orders.drink(500) }, modifier = Modifier.weight(1f)) { Text("+500 ml") }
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
                    news.streak.toString() to "days clean"
                )
            }
        }

        news.topics.firstOrNull()?.let { topic ->
            SectionCard(
                title = "Day ${topic.dayNumber}: ${topic.title}",
                subtitle = if (news.topics.size > 1) "${news.topics.size} topics waiting" else "Today's topic",
                modifier = Modifier.clickable { orders.openTopic(topic.id) }
            ) { Text(topic.objective) }
        }

        SectionCard(title = "Appearance & effects") { DeckPreferences(orders, themeMode) }
        Spacer(Modifier.height(8.dp))
    }
}
