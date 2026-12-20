package com.yearzero.app.ui.readiness

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yearzero.app.core.permissions.ShipPermission
import com.yearzero.app.core.permissions.ShipPermissions
import com.yearzero.app.core.ui.components.SectionCard
import com.yearzero.app.ui.discipline.DisciplineViewModel

/** "Ship Readiness" (Architecture.md 7): one card per permission, re-checked on every return. */
@Composable
fun ShipReadinessScreen(onBack: () -> Unit, viewModel: DisciplineViewModel = viewModel(factory = DisciplineViewModel.Factory)) {
    val context = LocalContext.current
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val readiness by viewModel.readiness.collectAsStateWithLifecycle()

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 8.dp, end = 20.dp, top = 8.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                Text("Ship readiness", style = MaterialTheme.typography.headlineSmall)
            }
        }
        items(ShipPermission.entries) { permission ->
            val granted = readiness[permission] == true
            SectionCard(
                title = permission.title,
                subtitle = permission.why,
                containerColor = if (granted) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.padding(start = 12.dp)
            ) {
                if (granted) {
                    Text("Ready", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.titleMedium)
                } else {
                    FilledTonalButton(onClick = { context.startActivity(ShipPermissions.settingsIntent(context, permission)) }) {
                        Text("Open settings")
                    }
                    if (permission == ShipPermission.ACCESSIBILITY) {
                        Text(
                            "In Accessibility, open \"Installed apps\" (or \"Downloaded apps\"), choose YearZero Guardian and turn it on. " +
                                "If Android says the setting is restricted, open App info → ⋮ → Allow restricted settings, then try again.",
                            style = MaterialTheme.typography.bodySmall
                        )
                        TextButton(onClick = { context.startActivity(ShipPermissions.appDetails(context)) }) { Text("Open App info") }
                    }
                }
            }
        }
        item {
            SectionCard(
                title = "ColorOS: allow background activity",
                subtitle = "OPPO phones also need YearZero allowed to run in the background, or reminders and blocking stop after a while.",
                modifier = Modifier.padding(start = 12.dp)
            ) {
                Text(
                    "App info → Battery → turn on \"Allow background activity\" (and \"Allow auto launch\" if shown). " +
                        "Also lock YearZero in the recent-apps screen (pull its card down) so it isn't cleared.",
                    style = MaterialTheme.typography.bodySmall
                )
                FilledTonalButton(onClick = { context.startActivity(ShipPermissions.appDetails(context)) }) { Text("Open App info") }
            }
        }
    }
}
