package com.yearzero.app.ui.nila

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yearzero.app.core.network.AiProvider
import com.yearzero.app.core.network.AiMode
import com.yearzero.app.core.time.Times
import com.yearzero.app.core.ui.components.SectionCard
import com.yearzero.app.core.ui.components.HarborBanner
import com.yearzero.app.core.ui.components.HarborScene
import com.yearzero.app.core.ui.motion.LocalVoyageCue
import com.yearzero.app.core.ui.motion.VoyageCue
import com.yearzero.app.core.ui.components.StatRow
import com.yearzero.app.core.ui.theme.PirateColors
import com.yearzero.app.feature.nila.NilaRules
import com.yearzero.app.feature.nila.Verdict
import com.yearzero.app.feature.nila.data.DayBerries
import com.yearzero.app.ui.voyage.BackTitle
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.launch

private val ListPadding = PaddingValues(20.dp)

@Composable
fun NilaScreen(
    onOpenThread: (Long) -> Unit,
    onOpenNotes: () -> Unit,
    onOpenAi: () -> Unit,
    viewModel: NilaViewModel = viewModel(factory = NilaViewModel.Factory)
) {
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val today by viewModel.today.collectAsStateWithLifecycle()
    val past by viewModel.past.collectAsStateWithLifecycle()
    val threads by viewModel.threads.collectAsStateWithLifecycle()
    val ai by viewModel.ai.collectAsStateWithLifecycle()
    val bounty by viewModel.bounty.collectAsStateWithLifecycle()
    val berryWeek by viewModel.berryWeek.collectAsStateWithLifecycle()
    var question by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val playCue = LocalVoyageCue.current

    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = ListPadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { HarborBanner("Nila", "Your first mate", HarborScene.BEACON, detail = ai.mode.label) }
        item {
            val t = today
            SectionCard(t?.verdict?.headline ?: "No day recorded yet", containerColor = MaterialTheme.colorScheme.primaryContainer) {
                if (t != null) {
                    VerdictLines(t.verdict)
                    StatRow(
                        (t.day.sleptMinutes?.let(NilaRules::duration) ?: "–") to "slept",
                        (t.day.screenMinutes?.let(NilaRules::duration) ?: "–") to "screen",
                        "${t.day.berries}" to "berries"
                    )
                } else Text("Start your day on the Deck tab.")
            }
        }
        if (berryWeek.isNotEmpty()) item { BountyWeek(berryWeek, bounty) }
        item {
            SectionCard("Ship's radio", subtitle = "AI mode: ${ai.mode.label}") {
                if (ai.mode == AiMode.CONNECTED) Text("Your current message may be sent to a cloud AI. Saved life records, notes and chat history stay local.", style = MaterialTheme.typography.bodySmall)
                if (!ai.anyConfigured) Text("Nila answers using offline rules and local data.", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(question, { question = it }, Modifier.fillMaxWidth(), label = { Text("Ask Nila") })
                Button(enabled = question.isNotBlank(), onClick = {
                    playCue(VoyageCue.TAP)
                    val text = question
                    question = ""
                    scope.launch {
                        val id = viewModel.startThread(text)
                        viewModel.send(id, text)
                        onOpenThread(id)
                    }
                }) { Text("Start a chat") }
                threads.take(5).forEach { thread ->
                    Text(thread.title, Modifier.fillMaxWidth().clickable { onOpenThread(thread.id) }.padding(vertical = 6.dp))
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(onClick = onOpenNotes) { Text("Captain's Log") }
                FilledTonalButton(onClick = onOpenAi) { Text("AI providers") }
            }
        }
        items(past, key = { it.day.logicalDate.toString() }) { p ->
            SectionCard(p.verdict.headline, subtitle = p.day.logicalDate.toString()) { VerdictLines(p.verdict, nextStep = false) }
        }
    }
}

/** Darker than the theme gold so bars reach 3:1 on the light card; the theme gold already does on the dark one. */
private val BerryGoldOnParchment = Color(0xFF9C732A)

/** Seven days of berries, oldest first. Only the chosen day shows its number; tap a column to choose it. */
@Composable
private fun BountyWeek(week: List<DayBerries>, total: Int) {
    var selected by remember(week.last().date) { mutableIntStateOf(week.lastIndex) }
    val bar = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) PirateColors.AntiqueGold else BerryGoldOnParchment
    val max = week.maxOf { it.berries }.coerceAtLeast(1)
    val dayName = { d: DayBerries ->
        if (d.date == week.last().date) "Today" else d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    }
    val weekTotal = week.sumOf { it.berries }
    SectionCard("Bounty", subtitle = "$weekTotal berries this week · $total in all") {
        if (weekTotal == 0) {
            Text(
                "No berries yet this week. Finish a topic, review cards, log a clean meal or train to earn some.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            Modifier.fillMaxWidth().height(if (weekTotal == 0) 32.dp else 112.dp).semantics {
                contentDescription = "Berries per day: " + week.joinToString { "${dayName(it)} ${it.berries}" }
            },
            verticalAlignment = Alignment.Bottom
        ) {
            week.forEachIndexed { i, day ->
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable { selected = i },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        if (i == selected) day.berries.toString() else "",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Box(
                        Modifier.width(20.dp).fillMaxHeight(day.berries.toFloat() / max)
                            .background(bar, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth()) {
            week.forEachIndexed { i, day ->
                Text(
                    dayName(day),
                    Modifier.weight(1f).clickable { selected = i },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (i == selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun VerdictLines(verdict: Verdict, nextStep: Boolean = true) {
    verdict.helping.forEach { Text("+ $it", color = MaterialTheme.colorScheme.primary) }
    verdict.hurting.forEach { Text("– $it", color = MaterialTheme.colorScheme.error) }
    if (nextStep) Text("Next: ${verdict.nextStep}", style = MaterialTheme.typography.titleMedium)
}

@Composable
fun ChatScreen(threadId: Long, onBack: () -> Unit, viewModel: NilaViewModel = viewModel(factory = NilaViewModel.Factory)) {
    val messages by remember(threadId) { viewModel.messages(threadId) }.collectAsStateWithLifecycle(emptyList())
    val thinkingIn by viewModel.thinkingIn.collectAsStateWithLifecycle()
    val ai by viewModel.ai.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    val list = rememberLazyListState()
    // An unanswered last message means the reply is still on its way (it may be sent from the Nila tab).
    val waiting = thinkingIn == threadId ||
        messages.lastOrNull()?.let { it.fromUser && System.currentTimeMillis() - it.sentAtMillis < 5 * Times.MINUTE } == true
    LaunchedEffect(messages.size) { if (messages.isNotEmpty()) list.animateScrollToItem(messages.lastIndex) }

    Column(Modifier.fillMaxSize().imePadding().padding(horizontal = 20.dp, vertical = 8.dp)) {
        BackTitle("Den Den Mushi", onBack)
        LazyColumn(Modifier.weight(1f), state = list, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(messages, key = { it.id }) { m ->
                SectionCard(
                    if (m.fromUser) "You" else "Nila",
                    containerColor = if (m.fromUser) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.secondaryContainer
                ) {
                    SelectionContainer { Text(m.text) }
                    if (m.footer.isNotEmpty()) Text(m.footer, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (waiting) item { Text("Nila is thinking…") }
        }
        if (ai.mode == AiMode.CONNECTED) Text("Connected AI: your current message may leave this device.", style = MaterialTheme.typography.bodySmall)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(text, { text = it }, Modifier.weight(1f), maxLines = 4)
            Button(enabled = text.isNotBlank() && thinkingIn == null, onClick = { viewModel.send(threadId, text); text = "" }) { Text("Send") }
        }
        TextButton(onClick = { viewModel.deleteThread(threadId); onBack() }) { Text("Delete chat", color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
fun NotesScreen(onBack: () -> Unit, onOpenNote: (Long) -> Unit, viewModel: NilaViewModel = viewModel(factory = NilaViewModel.Factory)) {
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val shown = notes.filter { query.isBlank() || it.title.contains(query, true) || it.body.contains(query, true) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ListPadding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item { BackTitle("Captain's Log", onBack) }
        item { Button(onClick = { onOpenNote(0) }, Modifier.fillMaxWidth()) { Text("New note") } }
        item { OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("Search notes") }, singleLine = true) }
        items(shown, key = { it.id }) { n ->
            SectionCard(n.title, Modifier.clickable { onOpenNote(n.id) }) { Text(n.body, maxLines = 3) }
        }
    }
}

/** [id] 0 = a new note. */
@Composable
fun NoteScreen(id: Long, onBack: () -> Unit, viewModel: NilaViewModel = viewModel(factory = NilaViewModel.Factory)) {
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var loaded by rememberSaveable { mutableStateOf(id == 0L) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(id) {
        if (!loaded) viewModel.note(id)?.let { title = it.title; body = it.body }
        loaded = true
    }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        BackTitle(if (id == 0L) "New note" else "Note", onBack)
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("Title") }, singleLine = true)
        OutlinedTextField(body, { body = it }, Modifier.fillMaxWidth(), label = { Text("Markdown") }, minLines = 10)
        Button(enabled = loaded && (title.isNotBlank() || body.isNotBlank()), onClick = {
            scope.launch { viewModel.saveNote(id.takeIf { it != 0L }, title, body); onBack() }
        }) { Text("Save") }
        if (id != 0L) TextButton(onClick = { viewModel.deleteNote(id); onBack() }) { Text("Delete note", color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
fun AiSettingsScreen(onBack: () -> Unit, viewModel: NilaViewModel = viewModel(factory = NilaViewModel.Factory)) {
    val config by viewModel.ai.collectAsStateWithLifecycle()
    val result by viewModel.testResult.collectAsStateWithLifecycle()
    var confirmConnected by rememberSaveable { mutableStateOf(false) }
    if (confirmConnected) AlertDialog(
        onDismissRequest = { confirmConnected = false },
        title = { Text("Enable Connected AI?") },
        text = { Text("Configured cloud AI providers may receive your current chat message, learning requests, lesson content and meal descriptions. Nila never automatically sends saved notes, life records or chat history to cloud AI. Avoid typing sensitive information. Auto can fall back to another configured cloud provider.") },
        confirmButton = { TextButton(onClick = { viewModel.setMode(AiMode.CONNECTED); confirmConnected = false }) { Text("Enable cloud AI") } },
        dismissButton = { TextButton(onClick = { confirmConnected = false }) { Text("Cancel") } }
    )
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = ListPadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { BackTitle("AI providers", onBack) }
        item {
            Text(
                "Offline: no AI requests. Private AI: only Ollama at a private IP, with no cloud fallback. " +
                    "Connected AI: allows configured cloud providers after consent. Keys are encrypted on this phone. " +
                    "Public Wikipedia research is separate from the AI mode.",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        item {
            Column {
                AiMode.entries.forEach { mode ->
                    FilterChip(config.mode == mode, {
                        if (mode == AiMode.CONNECTED && config.mode != mode) confirmConnected = true else viewModel.setMode(mode)
                    }, { Text(mode.label) })
                }
                if (config.mode == AiMode.CONNECTED) {
                    Text("Provider routing", style = MaterialTheme.typography.titleSmall)
                    FilterChip(config.provider == null, { viewModel.setProvider(null) }, { Text("Auto") })
                    AiProvider.entries.forEach { p -> FilterChip(config.provider == p, { viewModel.setProvider(p) }, { Text("Only ${p.label}") }) }
                }
            }
        }
        item {
            Button(enabled = config.anyConfigured, onClick = viewModel::testAi) { Text("Test") }
            result?.let { Text(it) }
        }
        items(AiProvider.entries, key = { it.name }) { p ->
            SectionCard(p.label, subtitle = if (p in config.route()) "Permitted" else if (config.isConfigured(p)) "Configured, not active" else "Not set up") {
                var secret by remember { mutableStateOf("") }
                var model by remember(config.modelFor(p)) { mutableStateOf(config.modelFor(p)) }
                if (p.needsKey) {
                    OutlinedTextField(
                        secret, { secret = it }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(if (p in config.withKey) "Replace API key" else "API key") }, visualTransformation = PasswordVisualTransformation()
                    )
                } else {
                    var url by remember(config.ollamaUrl) { mutableStateOf(config.ollamaUrl) }
                    OutlinedTextField(url, { url = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Address, e.g. http://192.168.1.5:11434") })
                    TextButton(enabled = url != config.ollamaUrl, onClick = { viewModel.setOllamaUrl(url) }) { Text("Save address") }
                }
                OutlinedTextField(model, { model = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Model") })
                Row {
                    TextButton(enabled = secret.isNotBlank() || model != config.modelFor(p), onClick = {
                        if (secret.isNotBlank()) viewModel.setKey(p, secret)
                        if (model != config.modelFor(p)) viewModel.setModel(p, model)
                        secret = ""
                    }) { Text("Save") }
                    if (p in config.withKey) TextButton(onClick = { viewModel.setKey(p, "") }) { Text("Remove key") }
                }
            }
        }
    }
}
