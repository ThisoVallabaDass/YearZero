package com.yearzero.app.ui.health

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yearzero.app.core.network.LlmException
import com.yearzero.app.core.time.Times
import com.yearzero.app.core.ui.components.SectionCard
import com.yearzero.app.core.ui.components.StatRow
import com.yearzero.app.core.ui.components.TimeInputDialog
import com.yearzero.app.feature.health.HealthConfig
import com.yearzero.app.feature.health.HealthRules
import com.yearzero.app.feature.health.data.MealLogEntity
import com.yearzero.app.feature.health.data.MealQuality
import com.yearzero.app.feature.health.data.MealSlot
import com.yearzero.app.feature.health.data.WorkoutSplit
import com.yearzero.app.ui.voyage.BackTitle
import kotlinx.coroutines.launch

private val ListPadding = PaddingValues(20.dp)
private val Numbers = KeyboardOptions(keyboardType = KeyboardType.Number)
private val Decimals = KeyboardOptions(keyboardType = KeyboardType.Decimal)

/** Accepts "72,5" as well as "72.5". */
private fun String.toKg(): Double? = trim().replace(',', '.').toDoubleOrNull()

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Chips(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

@Composable
fun HealthScreen(onBack: () -> Unit, onOpenWorkout: () -> Unit, viewModel: HealthViewModel = viewModel(factory = HealthViewModel.Factory)) {
    val config by viewModel.config.collectAsStateWithLifecycle()
    val running by viewModel.running.collectAsStateWithLifecycle()
    val recent by viewModel.recent.collectAsStateWithLifecycle()
    val meals by viewModel.meals.collectAsStateWithLifecycle()
    val body by viewModel.body.collectAsStateWithLifecycle()
    val weights by viewModel.weights.collectAsStateWithLifecycle()
    val week by viewModel.week.collectAsStateWithLifecycle()
    val ai by viewModel.ai.collectAsStateWithLifecycle()
    val boughtOut by viewModel.boughtOut.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()

    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = ListPadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { BackTitle("Gym & food", onBack) }
        item {
            SectionCard("Training", containerColor = MaterialTheme.colorScheme.primaryContainer) {
                StatRow("${week.done}/${config.workoutsPerWeek}" to "this week", "${week.streakWeeks}" to "week streak")
                if (running != null) {
                    Button(onClick = onOpenWorkout, Modifier.fillMaxWidth()) { Text("Continue ${running?.split?.label} workout") }
                } else {
                    Chips {
                        WorkoutSplit.entries.filter { it != WorkoutSplit.REST }.forEach { split ->
                            FilledTonalButton(onClick = { scope.launch { viewModel.start(split); onOpenWorkout() } }) { Text(split.label) }
                        }
                        TextButton(onClick = viewModel::restDay) { Text("Rest day") }
                    }
                }
            }
        }
        item { MealCard(meals, config, ai.anyConfigured, boughtOut, viewModel) }
        item { BodyCard(body?.weightKg, weights.mapNotNull { it.weightKg }, body?.steps, viewModel) }
        item { TargetsCard(config, viewModel) }
        if (recent.isNotEmpty()) item { Text("Recent sessions", style = MaterialTheme.typography.titleLarge) }
        items(recent, key = { it.id }) { s ->
            SectionCard(s.split.label, subtitle = s.logicalDate.toString() + if (s.split == WorkoutSplit.REST) "" else " · ${s.durationMinutes} min") {
                if (s.split != WorkoutSplit.REST) {
                    val sets by remember(s.id) { viewModel.sets(s.id) }.collectAsStateWithLifecycle(emptyList())
                    sets.groupBy { it.exercise }.forEach { (name, list) -> Text("$name: " + list.joinToString(", ", transform = HealthRules::describe)) }
                }
                if (s.notes.isNotEmpty()) Text(s.notes)
                TextButton(onClick = { viewModel.discard(s.id) }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}

@Composable
private fun MealCard(meals: List<MealLogEntity>, config: HealthConfig, aiReady: Boolean, boughtOut: BoughtOut, viewModel: HealthViewModel) {
    var slot by rememberSaveable { mutableStateOf(slotForNow()) }
    var text by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var calories by rememberSaveable { mutableStateOf("") }
    var quality by rememberSaveable { mutableStateOf(MealQuality.CLEAN) }
    var estimating by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val totalProtein = meals.sumOf { it.proteinG ?: 0 }
    val totalCalories = meals.sumOf { it.calories ?: 0 }

    SectionCard("Food today") {
        StatRow(
            "$totalProtein${config.proteinTargetG?.let { "/$it" } ?: ""} g" to "protein",
            "$totalCalories${config.calorieTarget?.let { "/$it" } ?: ""}" to "calories",
            "${meals.count { it.quality == MealQuality.CLEAN }}/${meals.size}" to "clean meals"
        )
        if (boughtOut.week > 0) {
            Text(
                "Bought out: ${boughtOut.today} today · ${boughtOut.week} in 7 days (from the Vault's Food spending)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        meals.forEach { m ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${m.slot.label}: ${m.description.ifEmpty { m.quality.label }}" + (m.proteinG?.let { " · $it g" } ?: ""), Modifier.weight(1f))
                TextButton(onClick = { viewModel.deleteMeal(m.id) }) { Text("Remove") }
            }
        }
        Chips { MealSlot.entries.forEach { FilterChip(slot == it, { slot = it }, { Text(it.label) }) } }
        Text("One tap", style = MaterialTheme.typography.labelLarge)
        Chips {
            HealthRules.PRESETS.forEach { p ->
                SuggestionChip(onClick = { viewModel.logMeal(slot, p.quality, p.name, p.proteinG, p.calories) }, label = { Text(p.name) })
            }
        }
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), label = { Text("Or describe it, e.g. 3 eggs, oats, banana") })
        if (aiReady) {
            FilledTonalButton(enabled = text.isNotBlank() && !estimating, onClick = {
                estimating = true
                problem = null
                scope.launch {
                    try {
                        val e = viewModel.estimate(text)
                        protein = e.proteinG.toString()
                        calories = e.calories.toString()
                        quality = e.quality
                    } catch (e: LlmException) {
                        problem = e.message
                    } finally {
                        estimating = false
                    }
                }
            }) { Text(if (estimating) "Estimating…" else "Estimate with AI") }
            problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(protein, { protein = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f), label = { Text("Protein g") }, keyboardOptions = Numbers, singleLine = true)
            OutlinedTextField(calories, { calories = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), label = { Text("Calories") }, keyboardOptions = Numbers, singleLine = true)
        }
        Chips { MealQuality.entries.forEach { FilterChip(quality == it, { quality = it }, { Text(it.label) }) } }
        Button(onClick = {
            viewModel.logMeal(slot, quality, text, protein.toIntOrNull(), calories.toIntOrNull())
            text = ""; protein = ""; calories = ""
        }) { Text("Log ${slot.label.lowercase()}") }
    }
}

private fun slotForNow(): MealSlot = when (Times.minuteOfDay(System.currentTimeMillis()) / 60) {
    in 4..10 -> MealSlot.BREAKFAST
    in 11..15 -> MealSlot.LUNCH
    in 19..23 -> MealSlot.DINNER
    else -> MealSlot.SNACK
}

@Composable
private fun BodyCard(todayKg: Double?, weights: List<Double>, steps: Int?, viewModel: HealthViewModel) {
    var kg by rememberSaveable { mutableStateOf("") }
    var permitted by remember { mutableStateOf(viewModel.stepsPermitted()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        permitted = viewModel.stepsPermitted()
        viewModel.refreshSteps()
    }
    LifecycleResumeEffect(Unit) {
        permitted = viewModel.stepsPermitted()
        viewModel.refreshSteps()
        onPauseOrDispose { }
    }
    SectionCard("Body") {
        StatRow(
            (weights.firstOrNull()?.let(HealthRules::kg) ?: "–") to if (todayKg != null) "kg today" else "kg last logged",
            (if (steps != null) "$steps" else "–") to "steps today"
        )
        if (weights.size >= 2) {
            val change = weights.first() - weights.last()
            Text("${if (change > 0) "+" else ""}${HealthRules.kg(change)} kg over your last ${weights.size} entries")
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(kg, { kg = it.take(6) }, Modifier.weight(1f), label = { Text("Weight kg") }, keyboardOptions = Decimals, singleLine = true)
            Button(enabled = kg.toKg()?.let { it in 25.0..350.0 } == true, onClick = { kg.toKg()?.let(viewModel::logWeight); kg = "" }) { Text("Save") }
        }
        when {
            !viewModel.stepsAvailable -> Text("This phone has no step sensor.")
            !permitted && Build.VERSION.SDK_INT >= 29 -> FilledTonalButton(onClick = { ask.launch(Manifest.permission.ACTIVITY_RECOGNITION) }) { Text("Count my steps") }
        }
    }
}

@Composable
private fun TargetsCard(config: HealthConfig, viewModel: HealthViewModel) {
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    var protein by remember(config.proteinTargetG) { mutableStateOf(config.proteinTargetG?.toString().orEmpty()) }
    var calories by remember(config.calorieTarget) { mutableStateOf(config.calorieTarget?.toString().orEmpty()) }
    SectionCard("Targets", subtitle = "Set workouts to 0 to turn the gym nudge off.") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Workouts a week", Modifier.weight(1f))
            TextButton(onClick = { viewModel.setWorkoutsPerWeek(config.workoutsPerWeek - 1) }) { Text("–") }
            Text("${config.workoutsPerWeek}")
            TextButton(onClick = { viewModel.setWorkoutsPerWeek(config.workoutsPerWeek + 1) }) { Text("+") }
        }
        FilledTonalButton(onClick = { pickingTime = true }) { Text("Nudge at ${Times.formatMinuteOfDay(config.nudgeMinute)}") }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(protein, { protein = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f), label = { Text("Protein g/day") }, keyboardOptions = Numbers, singleLine = true)
            OutlinedTextField(calories, { calories = it.filter(Char::isDigit).take(4) }, Modifier.weight(1f), label = { Text("Calories/day") }, keyboardOptions = Numbers, singleLine = true)
        }
        TextButton(onClick = { viewModel.setTargets(protein.toIntOrNull()?.takeIf { it > 0 }, calories.toIntOrNull()?.takeIf { it > 0 }) }) { Text("Save targets") }
    }
    if (pickingTime) {
        TimeInputDialog("Gym nudge", config.nudgeMinute, onConfirm = { viewModel.setNudge(it); pickingTime = false }, onDismiss = { pickingTime = false })
    }
}

@Composable
fun WorkoutScreen(onBack: () -> Unit, viewModel: HealthViewModel = viewModel(factory = HealthViewModel.Factory)) {
    val running by viewModel.running.collectAsStateWithLifecycle()
    val finished by viewModel.finished.collectAsStateWithLifecycle()
    val session = running

    finished?.let { list ->
        AlertDialog(
            onDismissRequest = onBack,
            title = { Text(if (list.isEmpty()) "Workout logged" else "New personal record!") },
            text = { Text(if (list.isEmpty()) "Well fought, captain." else list.joinToString("\n") { "${it.exercise}: ${it.text}" }) },
            confirmButton = { TextButton(onClick = onBack) { Text("Done") } }
        )
    }
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = ListPadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { BackTitle(session?.let { "${it.split.label} workout" } ?: "Workout", onBack) }
        if (session == null) return@LazyColumn
        item { SetLogger(session.id, session.split, viewModel) }
        item {
            var minutes by rememberSaveable(session.id) { mutableStateOf("") }
            var notes by rememberSaveable(session.id) { mutableStateOf("") }
            var confirmDiscard by remember { mutableStateOf(false) }
            SectionCard("Finish") {
                OutlinedTextField(
                    minutes, { minutes = it.filter(Char::isDigit).take(3) }, Modifier.fillMaxWidth(),
                    label = { Text("Minutes (blank = ${viewModel.elapsed(session)})") }, keyboardOptions = Numbers, singleLine = true
                )
                OutlinedTextField(notes, { notes = it }, Modifier.fillMaxWidth(), label = { Text("Notes") })
                Button(onClick = { viewModel.finish(session.id, minutes.toIntOrNull() ?: viewModel.elapsed(session), notes) }, Modifier.fillMaxWidth()) { Text("Finish workout") }
                TextButton(onClick = { if (confirmDiscard) { viewModel.discard(session.id); onBack() } else confirmDiscard = true }) {
                    Text(if (confirmDiscard) "Tap again to discard everything" else "Discard workout", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun SetLogger(sessionId: Long, split: WorkoutSplit, viewModel: HealthViewModel) {
    val sets by remember(sessionId) { viewModel.sets(sessionId) }.collectAsStateWithLifecycle(emptyList())
    val recent by remember(split) { viewModel.recentExercises(split) }.collectAsStateWithLifecycle(emptyList())
    var exercise by rememberSaveable { mutableStateOf("") }
    var reps by rememberSaveable { mutableStateOf("") }
    var weight by rememberSaveable { mutableStateOf("") }
    var hint by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(exercise, sessionId) { hint = if (exercise.isBlank()) null else viewModel.lastTime(exercise, sessionId) }

    SectionCard("Sets", subtitle = if (split == WorkoutSplit.CARDIO) "Optional for cardio: just finish with your minutes." else null) {
        sets.groupBy { it.exercise }.forEach { (name, list) ->
            Text(name, style = MaterialTheme.typography.titleMedium)
            list.forEach { s ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(HealthRules.describe(s), Modifier.weight(1f))
                    TextButton(onClick = { viewModel.deleteSet(s.id) }) { Text("Remove") }
                }
            }
        }
        Chips { HealthRules.suggestions(split, recent).forEach { SuggestionChip(onClick = { exercise = it }, label = { Text(it) }) } }
        OutlinedTextField(exercise, { exercise = it }, Modifier.fillMaxWidth(), label = { Text("Exercise") }, singleLine = true)
        hint?.let { Text(it, color = MaterialTheme.colorScheme.secondary) }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(weight, { weight = it.take(6) }, Modifier.weight(1f), label = { Text("kg (0 = bodyweight)") }, keyboardOptions = Decimals, singleLine = true)
            OutlinedTextField(reps, { reps = it.filter(Char::isDigit).take(3) }, Modifier.weight(1f), label = { Text("Reps") }, keyboardOptions = Numbers, singleLine = true)
        }
        val kg = if (weight.isBlank()) 0.0 else weight.toKg()
        val count = reps.toIntOrNull()
        // The fields keep their values, so repeating a set is one tap.
        Button(enabled = exercise.isNotBlank() && kg != null && count != null && count > 0, onClick = { viewModel.addSet(sessionId, exercise, count!!, kg!!) }) { Text("Add set") }
    }
}
