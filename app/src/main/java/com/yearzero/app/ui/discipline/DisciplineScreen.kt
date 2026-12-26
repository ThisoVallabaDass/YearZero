package com.yearzero.app.ui.discipline

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yearzero.app.core.permissions.ShipPermission
import com.yearzero.app.core.permissions.ShipPermissions
import com.yearzero.app.core.time.Times
import com.yearzero.app.core.ui.components.SectionCard
import com.yearzero.app.core.ui.components.HarborBanner
import com.yearzero.app.core.ui.components.HarborScene
import com.yearzero.app.core.ui.components.StatRow
import com.yearzero.app.core.ui.components.TimeInputDialog
import com.yearzero.app.core.ui.motion.LiquidHeart
import com.yearzero.app.core.ui.motion.SquashSwitch
import com.yearzero.app.feature.daycycle.Routine
import com.yearzero.app.feature.daycycle.data.DayCycleEntity
import com.yearzero.app.feature.daycycle.data.SleepSource
import com.yearzero.app.feature.daycycle.data.sleptMillis
import com.yearzero.app.feature.hydration.HydrationConfig
import com.yearzero.app.feature.hydration.HydrationStatus
import com.yearzero.app.feature.hydration.HydrationTakeoverActivity
import com.yearzero.app.feature.hydration.WaterBlue
import com.yearzero.app.feature.hydration.data.WaterIntakeEntity
import com.yearzero.app.feature.impulse.ImpulsePopupActivity
import com.yearzero.app.feature.impulse.YouTubeRedirect
import com.yearzero.app.feature.screenguard.data.AppRestrictionRuleEntity

@Composable
fun DisciplineScreen(
    onOpenReadiness: () -> Unit,
    onOpenAppLimits: () -> Unit,
    onOpenHealth: () -> Unit,
    viewModel: DisciplineViewModel = viewModel(factory = DisciplineViewModel.Factory)
) {
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val readiness by viewModel.readiness.collectAsStateWithLifecycle()
    val cycles by viewModel.recentCycles.collectAsStateWithLifecycle()
    val routine by viewModel.routine.collectAsStateWithLifecycle()
    val water by viewModel.water.collectAsStateWithLifecycle()
    val entries by viewModel.waterEntries.collectAsStateWithLifecycle()
    val waterConfig by viewModel.waterConfig.collectAsStateWithLifecycle()
    val screen by viewModel.screen.collectAsStateWithLifecycle()
    val rules by viewModel.rules.collectAsStateWithLifecycle()
    val shields by viewModel.shieldHitsToday.collectAsStateWithLifecycle()
    val youtubeTarget by viewModel.youtubeTarget.collectAsStateWithLifecycle()
    val streak by viewModel.cleanStreak.collectAsStateWithLifecycle()
    val impulseToday by viewModel.impulseToday.collectAsStateWithLifecycle()
    var editingRule by remember { mutableStateOf<AppRestrictionRuleEntity?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            HarborBanner("Discipline", "Health and focus", HarborScene.LIGHTHOUSE)
        }
        item { ReadinessBanner(readiness, onOpenReadiness) }
        item {
            SectionCard(title = "Gym & food", subtitle = "Workouts, meals, weight and steps.") {
                FilledTonalButton(onClick = onOpenHealth) { Text("Open gym & food") }
            }
        }
        item { SleepSection(cycles, routine, viewModel) }
        item { WaterSection(water, entries, waterConfig, viewModel) }
        item { ScreenSection(screen, shields) }
        item {
            AppLimitsSection(
                rules, readiness, onOpenReadiness,
                onAdd = onOpenAppLimits, onEdit = { editingRule = it }, onDelete = viewModel::deleteRule
            )
        }
        item { BrowsingSection(viewModel, readiness, onOpenReadiness) }
        item { UrgeSection(youtubeTarget, streak, impulseToday, onSaveTarget = viewModel::setYoutubeTarget) }
    }

    editingRule?.let { rule ->
        RuleEditorDialog(
            appLabel = rule.appLabel,
            packageName = rule.packageName,
            existing = rule,
            onSave = { viewModel.saveRule(it); editingRule = null },
            onDismiss = { editingRule = null }
        )
    }
}

@Composable
private fun ReadinessBanner(readiness: Map<ShipPermission, Boolean>, onOpen: () -> Unit) {
    if (readiness.isEmpty()) return
    val ready = readiness.count { it.value }
    val total = readiness.size
    val allReady = ready == total
    SectionCard(
        title = if (allReady) "Ship ready" else "Ship readiness: $ready / $total",
        subtitle = if (allReady) "Every system has the permission it needs." else "Some features can't work until you grant their permission.",
        containerColor = if (allReady) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
        modifier = Modifier.clickable(onClick = onOpen)
    ) {
        if (!allReady) FilledTonalButton(onClick = onOpen) { Text("Review permissions") }
    }
}

// ------------------------------------------------------------------------------------------------
// Sleep & wake
// ------------------------------------------------------------------------------------------------

@Composable
private fun SleepSection(cycles: List<DayCycleEntity>, routine: Routine, viewModel: DisciplineViewModel) {
    var adjusting by remember { mutableStateOf<DayCycleEntity?>(null) }
    var editBedtime by remember { mutableStateOf(false) }
    var editWake by remember { mutableStateOf(false) }
    val today = cycles.firstOrNull()

    val night by viewModel.night.collectAsStateWithLifecycle()
    SectionCard(title = "Sleep & wake", subtitle = "Phone activity estimates rest. Adjust your times below.") {
        night?.let { r ->
            Text(r.expectedWake?.let { "Tonight · expected wake ${Times.formatTime(it)}" } ?: "Waiting for 20 quiet minutes",
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text("${r.checks} quick checks · ${r.resets} resets · ${r.calls} call breaks")
            HorizontalDivider()
        }
        if (today == null) {
            Text("With Usage access, your day starts automatically after sustained morning use. You can also use the Deck bell.")
        } else {
            val slept = today.sleptMillis()
            Text(
                if (slept != null) "Sleep window · ${Times.formatDuration(slept)}" else "Sleep not recorded",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.primary
            )
            val from = today.sleepStartMillis?.let { Times.formatTime(it) + " – " } ?: "Woke "
            Text("$from${Times.formatTime(today.wakeAtMillis)} · ${sourceLabel(today.sleepSource)}")
        }
        if (today?.nightChecks != null) {
            Text("${today.nightChecks} quick checks · ${today.nightResets} resets · ${today.nightCalls} call breaks")
            Text("Quiet time across the night · ${Times.formatDuration(today.quietTotal ?: 0)}\nLongest stretch · ${Times.formatDuration(today.longestQuiet ?: 0)}",
                style = MaterialTheme.typography.bodyMedium)
        }
        var details by remember { mutableStateOf(false) }
        TextButton(onClick = { details = !details }) { Text(if (details) "Hide sleep rules" else "How automatic sleep works") }
        if (details) Text("From 10 PM, 20 minutes locked marks the start of rest. A quick check counts as a break. Over 2 minutes unlocked or opening Instagram, YouTube or Chrome restarts the clock. Time in the phone dialer is exempt.\n\nThe forecast adds 9 hours to bedtime. From 4 AM, once you have rested 3 hours, picking up the phone counts as getting up. Your day starts after 30 minutes of use, or after 2 minutes if 7 hours have passed since you first rested. An hour of quiet means you went back to sleep. The sleep window runs from the last restart. Quiet time includes earlier stretches and excludes unlocks. These are phone estimates only.",
            style = MaterialTheme.typography.bodyMedium)
        routine.pendingSleepStart?.let {
            Text("Going to sleep marked at ${Times.formatTime(it)}.", color = MaterialTheme.colorScheme.secondary)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = viewModel::goingToSleep) { Text("Going to sleep") }
            if (today != null) TextButton(onClick = { adjusting = today }) { Text("Adjust") }
        }
        HorizontalDivider()
        Text("Bedtime lock", style = MaterialTheme.typography.titleMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { editBedtime = true }) { Text("From ${Times.formatMinuteOfDay(routine.bedtimeMinute)}") }
            Text("→")
            TextButton(onClick = { editWake = true }) { Text("until ${Times.formatMinuteOfDay(routine.wakeMinute)}") }
        }
        Text(
            "Apps with \"bedtime lock\" are blocked in this window, and water reminders stay quiet.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (cycles.size > 1) {
            HorizontalDivider()
            Text("Last 7 days", style = MaterialTheme.typography.titleMedium)
            cycles.forEach { c ->
                Row(Modifier.fillMaxWidth().clickable { adjusting = c }.padding(vertical = 4.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(c.logicalDate.toString())
                        if (c.nightChecks != null) Text("${c.nightChecks} checks · ${c.nightResets} resets", style = MaterialTheme.typography.bodySmall)
                    }
                    Text(c.sleptMillis()?.let { Times.formatDuration(it) } ?: "—", color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    adjusting?.let { cycle ->
        SleepAdjustDialog(
            cycle = cycle,
            onSave = { sleepStart, wakeAt -> viewModel.adjustSleep(cycle.id, sleepStart, wakeAt); adjusting = null },
            onDismiss = { adjusting = null }
        )
    }
    if (editBedtime) {
        TimeInputDialog("Bedtime", routine.bedtimeMinute, { viewModel.setBedtime(it); editBedtime = false }, { editBedtime = false })
    }
    if (editWake) {
        TimeInputDialog("Lock ends at", routine.wakeMinute, { viewModel.setWake(it); editWake = false }, { editWake = false })
    }
}

private fun sourceLabel(source: SleepSource) = when (source) {
    SleepSource.MANUAL -> "recorded"
    SleepSource.INFERRED -> "inferred"
    SleepSource.CONFIRMED -> "confirmed"
    SleepSource.AUTO -> "estimated"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SleepAdjustDialog(cycle: DayCycleEntity, onSave: (Long, Long) -> Unit, onDismiss: () -> Unit) {
    val zone = Times.zone()
    val wake = Times.at(cycle.wakeAtMillis)
    val sleep = cycle.sleepStartMillis?.let { Times.at(it) } ?: wake.minusHours(8)
    val sleepState = rememberTimePickerState(initialHour = sleep.hour, initialMinute = sleep.minute)
    val wakeState = rememberTimePickerState(initialHour = wake.hour, initialMinute = wake.minute)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Adjust ${cycle.logicalDate}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Fell asleep", style = MaterialTheme.typography.titleSmall)
                TimeInput(state = sleepState)
                Text("Woke up", style = MaterialTheme.typography.titleSmall)
                TimeInput(state = wakeState)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val wakeAt = cycle.logicalDate.atTime(wakeState.hour, wakeState.minute).atZone(zone)
                var sleepAt = cycle.logicalDate.atTime(sleepState.hour, sleepState.minute).atZone(zone)
                if (!sleepAt.isBefore(wakeAt)) sleepAt = sleepAt.minusDays(1)
                onSave(sleepAt.toInstant().toEpochMilli(), wakeAt.toInstant().toEpochMilli())
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

// ------------------------------------------------------------------------------------------------
// Water
// ------------------------------------------------------------------------------------------------

@Composable
private fun WaterSection(
    status: HydrationStatus,
    entries: List<WaterIntakeEntity>,
    config: HydrationConfig,
    viewModel: DisciplineViewModel
) {
    val context = LocalContext.current
    SectionCard(title = "2 L water", subtitle = "Reminders every ${config.intervalMinutes} min while you're behind pace.") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LiquidHeart(progress = status.progress, size = 72.dp, color = WaterBlue)
            Spacer(Modifier.width(16.dp))
            Column {
                Text("${status.consumedMl} / ${status.goalMl} ml", style = MaterialTheme.typography.headlineSmall)
                Text(
                    when {
                        status.goalReached -> "Goal reached. Well sailed!"
                        status.behindMl > 0 -> "${status.behindMl} ml behind pace"
                        else -> "On pace · ${status.remainingMl} ml to go"
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            listOf(250, 500, 750).forEach { ml ->
                Button(onClick = { viewModel.logWater(ml) }, modifier = Modifier.weight(1f)) { Text("+$ml") }
            }
        }
        entries.take(5).forEach { e ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${Times.formatTime(e.loggedAtMillis)} · ${e.amountMl} ml", Modifier.weight(1f))
                IconButton(onClick = { viewModel.deleteWater(e.id) }) { Icon(Icons.Default.Delete, contentDescription = "Remove") }
            }
        }
        HorizontalDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Daily goal", Modifier.weight(1f))
            IconButton(onClick = { viewModel.setWaterGoal(config.goalMl - 250) }) { Icon(Icons.Default.Remove, "Less") }
            Text("${config.goalMl} ml")
            IconButton(onClick = { viewModel.setWaterGoal(config.goalMl + 250) }) { Icon(Icons.Default.Add, "More") }
        }
        Text("Remind every", style = MaterialTheme.typography.titleSmall)
        // Wraps on narrow phones (360 dp) instead of squeezing the last chip.
        ChipChoice(listOf(30, 45, 60, 90), config.intervalMinutes, { "$it min" }) { viewModel.setWaterInterval(it) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Full-screen takeover")
                Text(
                    "When 400 ml behind or after 2 ignored reminders.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            SquashSwitch(checked = config.takeoverEnabled, onCheckedChange = viewModel::setTakeover)
        }
        TextButton(onClick = { context.startActivity(HydrationTakeoverActivity.intent(context)) }) { Text("Preview the takeover") }
    }
}

// ------------------------------------------------------------------------------------------------
// Screen time
// ------------------------------------------------------------------------------------------------

@Composable
private fun ScreenSection(screen: ScreenSnapshot, shieldHits: Int) {
    val context = LocalContext.current
    SectionCard(title = "Screen today", subtitle = "Since you woke up.") {
        if (!screen.hasAccess) {
            Text("Grant Usage access so YearZero can count unlocks and screen time.")
            FilledTonalButton(onClick = { context.startActivity(ShipPermissions.settingsIntent(context, ShipPermission.USAGE_ACCESS)) }) {
                Text("Grant usage access")
            }
            return@SectionCard
        }
        val s = screen.summary
        StatRow(
            s.unlocks.toString() to "unlocks",
            s.screenOns.toString() to "screen opens",
            Times.formatDuration(s.screenOnMillis) to "screen time",
            shieldHits.toString() to "blocked"
        )
        if (s.appMillis.isNotEmpty()) {
            HorizontalDivider()
            s.appMillis.take(6).forEach { (pkg, millis) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    Text(screen.labels[pkg] ?: pkg, Modifier.weight(1f), maxLines = 1)
                    Text(Times.formatDuration(millis), color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------
// App limits
// ------------------------------------------------------------------------------------------------

@Composable
private fun AppLimitsSection(
    rules: List<AppRestrictionRuleEntity>,
    readiness: Map<ShipPermission, Boolean>,
    onOpenReadiness: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (AppRestrictionRuleEntity) -> Unit,
    onDelete: (String) -> Unit
) {
    SectionCard(
        title = "App limits",
        subtitle = "Daily time, open-burst cooldown and bedtime lock per app. Payment apps are never covered."
    ) {
        val missing = when {
            readiness[ShipPermission.USAGE_ACCESS] == false -> "Limits can't work until you allow Usage access."
            readiness[ShipPermission.OVERLAY] == false ->
                "Until you allow \"Display over other apps\", a limit only sends a notification."
            else -> null
        }
        if (missing != null) {
            Text(missing, color = MaterialTheme.colorScheme.tertiary)
            FilledTonalButton(onClick = onOpenReadiness) { Text("Review permissions") }
        }
        if (rules.isEmpty()) Text("No limits yet. Start with the app that steals the most time.")
        rules.forEach { rule ->
            Row(Modifier.fillMaxWidth().clickable { onEdit(rule) }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(rule.appLabel, style = MaterialTheme.typography.titleMedium)
                    Text(ruleSummary(rule), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { onDelete(rule.packageName) }) { Icon(Icons.Default.Delete, "Remove limit") }
            }
        }
        FilledTonalButton(onClick = onAdd) { Text("Add app limit") }
    }
}

fun ruleSummary(rule: AppRestrictionRuleEntity): String = listOfNotNull(
    rule.dailyLimitMinutes?.let { "$it min/day" },
    rule.maxOpensPerHour?.let { "max $it opens/hr" },
    if (rule.blockDuringBedtime) "bedtime lock" else null
).joinToString(" · ").ifEmpty { "No limits set" }

@Composable
fun RuleEditorDialog(
    appLabel: String,
    packageName: String,
    existing: AppRestrictionRuleEntity?,
    onSave: (AppRestrictionRuleEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var daily by remember { mutableStateOf(existing?.dailyLimitMinutes) }
    var opens by remember { mutableStateOf(existing?.maxOpensPerHour) }
    var bedtime by remember { mutableStateOf(existing?.blockDuringBedtime ?: true) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(appLabel) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Daily limit", style = MaterialTheme.typography.titleSmall)
                ChipChoice(listOf(null, 15, 30, 45, 60, 90, 120), daily, { if (it == null) "Off" else "$it min" }) { daily = it }
                Text("Max opens per hour", style = MaterialTheme.typography.titleSmall)
                ChipChoice(listOf(null, 3, 5, 10, 20), opens, { it?.toString() ?: "Off" }) { opens = it }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Bedtime lock", Modifier.weight(1f))
                    SquashSwitch(checked = bedtime, onCheckedChange = { bedtime = it })
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(AppRestrictionRuleEntity(packageName, appLabel, daily, opens, bedtime, enabled = true))
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> ChipChoice(options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { option ->
            FilterChip(selected = option == selected, onClick = { onSelect(option) }, label = { Text(label(option)) })
        }
    }
}

// ------------------------------------------------------------------------------------------------
// Urge reset
// ------------------------------------------------------------------------------------------------

@Composable
private fun UrgeSection(youtubeTarget: String, streak: Int, today: Int, onSaveTarget: (String) -> Unit) {
    val context = LocalContext.current
    var target by rememberSaveable { mutableStateOf(youtubeTarget) }
    LaunchedEffect(youtubeTarget) { target = youtubeTarget }

    SectionCard(title = "Urge reset", subtitle = "Open this the moment you feel pulled off course.") {
        StatRow(
            streak.toString() to if (streak == 1) "day clean" else "days clean",
            today.toString() to if (today == 1) "urge today" else "urges today"
        )
        Button(onClick = { ImpulsePopupActivity.open(context) }, modifier = Modifier.fillMaxWidth()) { Text("I feel an urge") }
        HorizontalDivider()
        Text("Distraction video", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = target, onValueChange = { target = it }, singleLine = true,
            label = { Text("YouTube link or search words") }, modifier = Modifier.fillMaxWidth()
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { onSaveTarget(target) }) { Text("Save") }
            TextButton(onClick = { YouTubeRedirect.open(context, target) }) { Text("Try it") }
        }
    }
}
