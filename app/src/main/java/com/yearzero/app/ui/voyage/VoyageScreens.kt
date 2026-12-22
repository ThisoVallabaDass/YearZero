package com.yearzero.app.ui.voyage

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yearzero.app.core.time.Times
import com.yearzero.app.core.ui.components.SectionCard
import com.yearzero.app.core.ui.components.HarborBanner
import com.yearzero.app.core.ui.components.HarborScene
import com.yearzero.app.core.ui.components.LessonText
import com.yearzero.app.core.ui.motion.LocalVoyageCue
import com.yearzero.app.core.ui.motion.VoyageCue
import com.yearzero.app.core.ui.components.StatRow
import com.yearzero.app.core.ui.components.TimeInputDialog
import com.yearzero.app.feature.learning.LearningRepository
import com.yearzero.app.feature.learning.QuizResult
import com.yearzero.app.feature.learning.RoadmapPlanner
import com.yearzero.app.feature.learning.SourceText
import com.yearzero.app.feature.learning.data.KnowledgeChunkEntity
import com.yearzero.app.feature.learning.data.LearningRoadmapEntity
import com.yearzero.app.feature.learning.data.LessonState
import com.yearzero.app.feature.learning.data.QuizQuestionEntity
import com.yearzero.app.feature.learning.data.RoadmapStatus
import com.yearzero.app.feature.learning.data.RoadmapTopicEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ListPadding = PaddingValues(20.dp)
private fun LocalDate.pretty(): String = format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

@Composable
fun BackTitle(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        Text(title, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
fun VoyageScreen(
    onOpenRoadmap: (Long) -> Unit,
    onOpenTopic: (Long) -> Unit,
    onOpenCards: () -> Unit,
    onOpenSearch: () -> Unit,
    viewModel: VoyageViewModel = viewModel(factory = VoyageViewModel.Factory)
) {
    val roadmaps by viewModel.roadmaps.collectAsStateWithLifecycle()
    val due by viewModel.dueTopics.collectAsStateWithLifecycle()
    val cards by viewModel.dueCards.collectAsStateWithLifecycle()
    val streak by viewModel.streak.collectAsStateWithLifecycle()
    val bounty by viewModel.bounty.collectAsStateWithLifecycle()
    val study by viewModel.study.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    val playCue = LocalVoyageCue.current

    LazyColumn(Modifier.fillMaxSize(), contentPadding = ListPadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { HarborBanner("Voyage", "Chart new knowledge", HarborScene.MAP, detail = "${cards.size} cards due") }
        item { SectionCard("Progress") { StatRow("$streak" to "day streak", "$bounty" to "berries", "${cards.size}" to "cards due") } }
        if (due.isNotEmpty()) {
            item {
                SectionCard("Due now", containerColor = MaterialTheme.colorScheme.primaryContainer) {
                    due.take(5).forEach { topic ->
                        Text(
                            "Day ${topic.dayNumber}: ${topic.title}",
                            Modifier.fillMaxWidth().clickable { onOpenTopic(topic.id) }.padding(vertical = 6.dp),
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    if (due.size > 5) Text("and ${due.size - 5} more")
                }
            }
        }
        if (cards.isNotEmpty()) item { Button(onClick = onOpenCards, Modifier.fillMaxWidth()) { Text("Review ${cards.size} Vivre Cards") } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { playCue(VoyageCue.TAP); creating = true }, Modifier.weight(1f)) { Text("New roadmap") }
                FilledTonalButton(onClick = onOpenSearch, Modifier.weight(1f)) { Text("Search notes") }
            }
        }
        items(roadmaps, key = { it.id }) { r ->
            SectionCard(r.title, Modifier.clickable { onOpenRoadmap(r.id) }, subtitle = "${r.days} days from ${r.startDate.pretty()}") {
                RoadmapStatusLine(r)
            }
        }
        item {
            SectionCard("Daily ping", subtitle = "Repeats every 2 hours until today's topic is done.") {
                FilledTonalButton(onClick = { pickingTime = true }) { Text(Times.formatMinuteOfDay(study.pingMinute)) }
            }
        }
    }

    if (creating) {
        NewRoadmapDialog(onCreate = { subject, level, start, days -> viewModel.create(subject, level, start, days); creating = false }, onDismiss = { creating = false })
    }
    if (pickingTime) {
        TimeInputDialog("Daily ping time", study.pingMinute, onConfirm = { viewModel.setPingMinute(it); pickingTime = false }, onDismiss = { pickingTime = false })
    }
}

@Composable
private fun RoadmapStatusLine(r: LearningRoadmapEntity) {
    when (r.status) {
        RoadmapStatus.BUILDING -> {
            Text(r.note.ifEmpty { "Charting the course" } + "…")
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
        RoadmapStatus.ACTIVE -> Text(if (r.aiBuilt) "Under way" else "Under way (built offline)")
        RoadmapStatus.COMPLETED -> Text("Voyage complete")
        RoadmapStatus.FAILED -> Text("Couldn't be built: ${r.note}", color = MaterialTheme.colorScheme.error)
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun NewRoadmapDialog(onCreate: (String, String, LocalDate, Int) -> Unit, onDismiss: () -> Unit) {
    var subject by rememberSaveable { mutableStateOf("") }
    var days by rememberSaveable { mutableStateOf("30") }
    var level by rememberSaveable { mutableStateOf("Beginner") }
    var start by remember { mutableStateOf(LocalDate.now()) }
    var pickingDate by remember { mutableStateOf(false) }
    val dayCount = days.toIntOrNull()?.takeIf { it in 1..RoadmapPlanner.MAX_DAYS }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New roadmap") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(subject, { subject = it }, label = { Text("What do you want to learn?") }, singleLine = true)
                OutlinedTextField(
                    days, { days = it.filter(Char::isDigit).take(2) }, label = { Text("Days (1–${RoadmapPlanner.MAX_DAYS})") }, singleLine = true,
                    isError = dayCount == null, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Beginner", "Some basics", "Advanced").forEach { FilterChip(level == it, { level = it }, { Text(it) }) }
                }
                FilledTonalButton(onClick = { pickingDate = true }) { Text("Starts ${start.pretty()}") }
            }
        },
        confirmButton = { TextButton(enabled = subject.isNotBlank() && dayCount != null, onClick = { onCreate(subject, level, start, dayCount!!) }) { Text("Create") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
    if (pickingDate) {
        val state = rememberDatePickerState(initialSelectedDateMillis = start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        DatePickerDialog(
            onDismissRequest = { pickingDate = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { start = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    pickingDate = false
                }) { Text("OK") }
            }
        ) { DatePicker(state) }
    }
}

@Composable
fun RoadmapScreen(id: Long, onBack: () -> Unit, onOpenTopic: (Long) -> Unit, viewModel: VoyageViewModel = viewModel(factory = VoyageViewModel.Factory)) {
    val roadmap by remember(id) { viewModel.roadmap(id) }.collectAsStateWithLifecycle(null)
    val topics by remember(id) { viewModel.topics(id) }.collectAsStateWithLifecycle(emptyList())
    val weak by remember(id) { viewModel.weak(id) }.collectAsStateWithLifecycle(emptyList())
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = ListPadding, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item { BackTitle(roadmap?.title ?: "Roadmap", onBack) }
        roadmap?.let { r ->
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (r.description.isNotEmpty()) Text(r.description)
                    RoadmapStatusLine(r)
                    if (r.status == RoadmapStatus.ACTIVE && r.note.isNotEmpty()) Text(r.note, style = MaterialTheme.typography.bodySmall)
                    Text("${topics.count { it.completedAtMillis != null }} of ${topics.size} topics done")
                    if (weak.isNotEmpty()) Text("Weak spots: " + weak.take(8).joinToString { it.concept })
                    if (r.status == RoadmapStatus.FAILED) Button(onClick = { viewModel.retry(id) }) { Text("Try again") }
                }
            }
        }
        items(topics, key = { it.id }) { t ->
            Row(Modifier.fillMaxWidth().clickable { onOpenTopic(t.id) }.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (t.completedAtMillis != null) "✓" else "${t.dayNumber}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                Column {
                    Text(t.title, style = MaterialTheme.typography.titleMedium)
                    Text(t.scheduledDate.pretty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item { TextButton(onClick = { confirmDelete = true }) { Text("Delete roadmap", color = MaterialTheme.colorScheme.error) } }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Delete this roadmap?") },
            text = { Text("Its lessons, cards and progress are removed. Berries you earned stay.") },
            confirmButton = { TextButton(onClick = { viewModel.delete(id); confirmDelete = false; onBack() }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Keep") } }
        )
    }
}

@Composable
fun TopicScreen(id: Long, onBack: () -> Unit, viewModel: VoyageViewModel = viewModel(factory = VoyageViewModel.Factory)) {
    val topic by remember(id) { viewModel.topic(id) }.collectAsStateWithLifecycle(null)
    val questions by remember(id) { viewModel.questions(id) }.collectAsStateWithLifecycle(emptyList())
    LaunchedEffect(topic?.id, topic?.lessonState) { if (topic?.lessonState == LessonState.PLANNED) viewModel.requestLesson(id) }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = ListPadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val t = topic
        item { BackTitle(t?.let { "Day ${it.dayNumber}" } ?: "Topic", onBack) }
        if (t == null) return@LazyColumn
        item { Text(t.title, style = MaterialTheme.typography.headlineSmall) }
        if (t.lessonState == LessonState.PLANNED) {
            item {
                Text(t.objective)
                Text("Preparing this lesson…")
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }
            return@LazyColumn
        }
        item { LessonText(t.lesson) }
        if (!t.lessonByAi && t.completedAtMillis == null) {
            item { TextButton(onClick = { viewModel.requestLesson(id, force = true) }) { Text("Rewrite this lesson with AI") } }
        }
        if (t.completedAtMillis != null) item { Text("Completed" + (t.bestScorePercent?.let { " · best score $it%" } ?: ""), color = MaterialTheme.colorScheme.primary) }
        item { if (questions.isEmpty()) RecallCheck(t, viewModel) else QuizCheck(t, questions, viewModel) }
    }
}

@Composable
private fun QuizCheck(topic: RoadmapTopicEntity, questions: List<QuizQuestionEntity>, viewModel: VoyageViewModel) {
    // Keyed on the questions: rewriting the lesson starts a fresh check.
    val answers = remember(questions) { mutableStateMapOf<Long, Int>() }
    var result by remember(questions) { mutableStateOf<QuizResult?>(null) }
    val scope = rememberCoroutineScope()
    val playCue = LocalVoyageCue.current
    SectionCard("Recall check", subtitle = "Get 60% right to complete this topic.") {
        questions.forEachIndexed { index, q ->
            Text("${index + 1}. ${q.question}", style = MaterialTheme.typography.titleMedium)
            q.options.forEachIndexed { i, option ->
                Row(
                    Modifier.fillMaxWidth().clickable(enabled = result == null) { answers[q.id] = i },
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = answers[q.id] == i, enabled = result == null, onClick = { answers[q.id] = i })
                    Text(option)
                }
            }
            if (result != null) {
                val right = answers[q.id] == q.correctIndex
                Text(
                    (if (right) "Right. " else "The answer is ${q.options[q.correctIndex]}. ") + q.explanation,
                    color = if (right) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                )
            }
        }
        val r = result
        if (r == null) {
            Button(
                enabled = answers.size == questions.size,
                onClick = { scope.launch {
                    val checked = viewModel.submitQuiz(topic.id, questions.map { answers[it.id] ?: -1 })
                    result = checked
                    playCue(if (checked.passed) VoyageCue.BELL else VoyageCue.TAP)
                } }
            ) { Text("Check answers") }
        } else {
            Text("${r.correct} of ${r.total}. " + if (r.passed) "Topic complete!" else "Read it once more and try again.", style = MaterialTheme.typography.titleMedium)
            FilledTonalButton(onClick = { answers.clear(); result = null }) { Text("Try again") }
        }
    }
}

@Composable
private fun RecallCheck(topic: RoadmapTopicEntity, viewModel: VoyageViewModel) {
    if (topic.completedAtMillis != null) return
    var text by rememberSaveable { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val playCue = LocalVoyageCue.current
    SectionCard("Recall check", subtitle = "Without looking, write what you learned (at least ${LearningRepository.RECALL_WORDS} words). It is saved in your Captain's Log.") {
        OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 4)
        Button(enabled = LearningRepository.isRealRecall(text), onClick = { scope.launch {
            if (viewModel.submitRecall(topic, text)) playCue(VoyageCue.BELL)
        } }) { Text("Complete topic") }
    }
}

@Composable
fun CardsScreen(onBack: () -> Unit, viewModel: VoyageViewModel = viewModel(factory = VoyageViewModel.Factory)) {
    val cards by viewModel.dueCards.collectAsStateWithLifecycle()
    val card = cards.firstOrNull()
    var shown by remember(card?.id) { mutableStateOf(false) }
    val playCue = LocalVoyageCue.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = ListPadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { BackTitle("Vivre Cards", onBack) }
        if (card == null) {
            item { Text("No cards are due. Well sailed!") }
            return@LazyColumn
        }
        item {
            SectionCard(card.question, subtitle = "${cards.size} to go") {
                if (!shown) Button(onClick = { playCue(VoyageCue.TAP); shown = true }) { Text("Show answer") }
                else {
                    Text(card.answer, style = MaterialTheme.typography.bodyLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        FilledTonalButton(onClick = { viewModel.review(card, false) }) { Text("Forgot") }
                        Button(onClick = { viewModel.review(card, true) }) { Text("Remembered") }
                    }
                }
            }
        }
    }
}

/** Searches the Captain's Log and saved research pages, all on the phone. */
@Composable
fun KnowledgeSearchScreen(onBack: () -> Unit, onOpenNote: (Long) -> Unit, viewModel: VoyageViewModel = viewModel(factory = VoyageViewModel.Factory)) {
    var query by rememberSaveable { mutableStateOf("") }
    var results by remember { mutableStateOf<List<KnowledgeChunkEntity>?>(null) }
    val uri = LocalUriHandler.current
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // Ready to type on a fresh open; coming back from a note keeps the keyboard down.
        if (query.isEmpty()) {
            withFrameNanos { }
            runCatching { focus.requestFocus() }
        }
    }
    LaunchedEffect(query) {
        if (query.isBlank()) { results = null; return@LaunchedEffect }
        delay(250) // Wait for a pause in typing.
        results = viewModel.search(query)
    }
    LazyColumn(Modifier.fillMaxSize().imePadding(), contentPadding = ListPadding, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { BackTitle("Search notes", onBack) }
        item {
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().focusRequester(focus), singleLine = true,
                label = { Text("Your notes, recalls and research pages") })
        }
        val found = results
        when {
            found == null -> item { Text("Nothing leaves the phone: this searches what YearZero has already saved.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            found.isEmpty() -> item { Text("No matches. Try a different word.") }
            else -> items(found, key = { it.id }) { chunk ->
                SectionCard(chunk.sourceTitle) {
                    Text(SourceText.excerpt(chunk.content, query))
                    val noteId = chunk.noteId
                    when {
                        noteId != null -> TextButton(onClick = { onOpenNote(noteId) }) { Text("Open note") }
                        chunk.sourceUrl.startsWith("https://") -> TextButton(onClick = { uri.openUri(chunk.sourceUrl) }) { Text("Open source") }
                    }
                }
            }
        }
    }
}
