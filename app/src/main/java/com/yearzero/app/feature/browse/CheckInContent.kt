package com.yearzero.app.feature.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yearzero.app.core.ui.cabin.CabinScreen
import com.yearzero.app.core.ui.components.HarborBanner
import com.yearzero.app.core.ui.components.HarborScene

/** Nila's question when a browsing session runs long. [onMore] takes how many minutes to stay quiet. */
@Composable
fun CheckInContent(appLabel: String, minutes: Int, topicDue: String?, onLeave: () -> Unit, onUrge: () -> Unit, onMore: (Int) -> Unit) {
    CabinScreen(HarborScene.LIGHTHOUSE) {
        Column(
            Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            HarborBanner("Nila checking in", "$minutes min of browsing", HarborScene.LIGHTHOUSE)
            Spacer(Modifier.height(14.dp))
            Text("You're in $appLabel. Is this still what you came for?", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            topicDue?.let {
                Spacer(Modifier.height(8.dp))
                Text("\"$it\" is waiting in Voyage.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(26.dp))
            val wide = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            Button(onClick = onLeave, modifier = wide) { Text("Leave $appLabel") }
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(onClick = { onMore(5) }, modifier = wide) { Text("5 more minutes") }
            Spacer(Modifier.height(10.dp))
            FilledTonalButton(onClick = { onMore(45) }, modifier = wide) { Text("I'm learning here (45 min)") }
            TextButton(onClick = onUrge, modifier = Modifier.padding(top = 8.dp)) { Text("I feel an urge") }
        }
    }
}
