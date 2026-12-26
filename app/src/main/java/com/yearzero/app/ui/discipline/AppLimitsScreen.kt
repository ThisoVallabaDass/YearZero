package com.yearzero.app.ui.discipline

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yearzero.app.core.time.Times
import com.yearzero.app.core.ui.motion.ExpandingSearchField
import com.yearzero.app.feature.screenguard.InstalledApp

/** Pick an app to limit; apps you used most today come first. */
@Composable
fun AppLimitsScreen(onBack: () -> Unit, viewModel: DisciplineViewModel = viewModel(factory = DisciplineViewModel.Factory)) {
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) { viewModel.loadApps() }
    val apps by viewModel.apps.collectAsStateWithLifecycle()
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    var picked by remember { mutableStateOf<InstalledApp?>(null) }

    val usage = screen.summary.appMillis.toMap()
    val ruleByPkg = rules.associateBy { it.packageName }
    val shown = apps
        .filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }
        .sortedWith(compareByDescending<InstalledApp> { usage[it.packageName] ?: 0L }.thenBy { it.label.lowercase() })

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
            Text("Add app limit", style = MaterialTheme.typography.headlineSmall)
        }
        Text(
            "Payment apps aren't listed. YearZero never covers them.",
            Modifier.padding(horizontal = 20.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        ExpandingSearchField(query = query, onQueryChange = { query = it }, modifier = Modifier.padding(horizontal = 20.dp), label = "Search apps")
        if (apps.isEmpty()) {
            Text("Loading apps…", Modifier.padding(20.dp))
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(shown, key = { it.packageName }) { app ->
                Row(
                    Modifier.fillMaxWidth().clickable { picked = app }.padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(app.label, style = MaterialTheme.typography.titleMedium)
                        ruleByPkg[app.packageName]?.let {
                            Text(ruleSummary(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                        }
                    }
                    usage[app.packageName]?.let { Text(Times.formatDuration(it), color = MaterialTheme.colorScheme.primary) }
                }
                HorizontalDivider()
            }
        }
    }

    picked?.let { app ->
        RuleEditorDialog(
            appLabel = app.label,
            packageName = app.packageName,
            existing = ruleByPkg[app.packageName],
            onSave = { viewModel.saveRule(it); picked = null },
            onDismiss = { picked = null }
        )
    }
}
