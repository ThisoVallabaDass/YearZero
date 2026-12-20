package com.yearzero.app.feature.deck

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yearzero.app.core.ui.motion.HoldToConfirmButton
import com.yearzero.app.core.ui.motion.ListSkeleton
import com.yearzero.app.core.ui.motion.SkeletonFadeOff
import com.yearzero.app.feature.daycycle.data.DayCycleEntity
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun DeckScreen(viewModel: DeckViewModel = viewModel(factory = DeckViewModel.Factory)) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); viewModel.messageShown() }
    }

    Box(Modifier.fillMaxSize()) {
        SkeletonFadeOff(
            loading = state.loading,
            skeleton = { ListSkeleton(rows = 3) },
            content = { DeckContent(state.activeCycle, onWakeUp = viewModel::wakeUpNow) }
        )
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(16.dp))
    }
}

@Composable
private fun DeckContent(cycle: DayCycleEntity?, onWakeUp: () -> Unit) {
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

        Card(
            shape = RoundedCornerShape(22.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Today's voyage", style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer)
                if (cycle == null) {
                    Text("No day cycle yet. Hold the button when you wake up to start one.",
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                } else {
                    Text(
                        "Logical day: " + cycle.logicalDate.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text("Awake since " + formatTime(cycle.wakeAtMillis),
                        color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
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

        Text(
            "Water, sleep, screen opens, roadmap topic and Nila's verdict will appear here as each module is built.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Box(Modifier.height(8.dp))
    }
}

private fun formatTime(millis: Long): String =
    Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalTime()
        .format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))
