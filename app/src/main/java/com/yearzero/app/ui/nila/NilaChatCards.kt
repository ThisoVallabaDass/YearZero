package com.yearzero.app.ui.nila

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yearzero.app.core.ui.components.ShipPanel
import com.yearzero.app.feature.learning.ProgressRules
import com.yearzero.app.feature.nila.ChatCards
import com.yearzero.app.feature.nila.ChatQuiz
import com.yearzero.app.feature.nila.NilaExtras

/** Everything you can tap under one of Nila's replies. Chips only show on the [latest] one. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NilaExtrasView(
    messageId: Long, extras: NilaExtras, latest: Boolean, enabled: Boolean,
    onSend: (String) -> Unit, onOpen: (String) -> Unit, viewModel: NilaViewModel
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        extras.quiz?.let { QuizCard(it) { question, option -> viewModel.answerQuiz(messageId, question, option) } }
        extras.cards?.let { FlashcardCard(it) { index, known -> viewModel.nextCard(messageId, index, known) } }
        extras.link?.let { link -> FilledTonalButton(onClick = { onOpen(link.route) }) { Text(link.label) } }
        if (extras.undo.isNotEmpty() && latest) TextButton(onClick = { viewModel.undo(messageId) }) { Text("Undo") }
        if (latest && extras.chips.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            extras.chips.forEach { chip -> AssistChip(onClick = { onSend(chip) }, enabled = enabled, label = { Text(chip) }) }
        }
    }
}

/** One question at a time: pick, see why, move on. */
@Composable
private fun QuizCard(quiz: ChatQuiz, onAnswer: (question: Int, option: Int) -> Unit) {
    // The question on screen; it stays put after answering until "Next", so the explanation can be read.
    var at by rememberSaveable { mutableIntStateOf(quiz.answers.size) }
    ShipPanel {
        val q = quiz.questions.getOrNull(at)
        if (q == null) {
            Text("${quiz.correct} of ${quiz.questions.size}", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                when {
                    quiz.correct == quiz.questions.size -> "Perfect run, captain!"
                    quiz.correct * 100 >= quiz.questions.size * ProgressRules.PASS_PERCENT -> "Solid. Another round will make it stick."
                    else -> "A tough one. Ask me to explain it, then try again."
                } + if (quiz.correct > 0) " +${quiz.correct * ProgressRules.BERRIES_REVIEW} berries." else ""
            )
            return@ShipPanel
        }
        val picked = quiz.answers.getOrNull(at)
        Text("Question ${at + 1} of ${quiz.questions.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(q.question, style = MaterialTheme.typography.titleMedium)
        q.options.forEachIndexed { i, option ->
            val colors = MaterialTheme.colorScheme
            val right = picked != null && i == q.correctIndex
            val wrong = picked == i && i != q.correctIndex
            val shape = RoundedCornerShape(12.dp)
            Row(
                Modifier.fillMaxWidth().clip(shape)
                    .background(if (right) colors.primaryContainer else if (wrong) colors.errorContainer else colors.surfaceContainerHighest)
                    .border(1.dp, if (right) colors.primary else if (wrong) colors.error else colors.outlineVariant, shape)
                    .clickable(enabled = picked == null, role = Role.Button) { onAnswer(at, i) }
                    .heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    option, Modifier.weight(1f),
                    color = if (right) colors.onPrimaryContainer else if (wrong) colors.onErrorContainer else colors.onSurface
                )
                if (right) Text("Right", style = MaterialTheme.typography.labelMedium, color = colors.onPrimaryContainer)
                if (wrong) Text("Your pick", style = MaterialTheme.typography.labelMedium, color = colors.onErrorContainer)
            }
        }
        if (picked != null) {
            if (q.explanation.isNotBlank()) Text(q.explanation, style = MaterialTheme.typography.bodyMedium)
            Button(onClick = { at++ }, modifier = Modifier.fillMaxWidth()) { Text(if (at + 1 < quiz.questions.size) "Next question" else "See my score") }
        }
    }
}

@Composable
private fun FlashcardCard(cards: ChatCards, onNext: (index: Int, known: Boolean) -> Unit) {
    var flipped by rememberSaveable(cards.index) { mutableStateOf(false) }
    ShipPanel {
        val card = cards.cards.getOrNull(cards.index)
        if (card == null) {
            Text("${cards.known} of ${cards.cards.size} known", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(if (cards.known == cards.cards.size) "All of them. Ready for a quiz?" else "Go over the others once more, then try a quiz.")
            return@ShipPanel
        }
        Text("Card ${cards.index + 1} of ${cards.cards.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box(Modifier.fillMaxWidth().heightIn(min = 96.dp), contentAlignment = Alignment.Center) {
            Text(if (flipped) card.answer else card.question, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        }
        if (!flipped) Button(onClick = { flipped = true }, modifier = Modifier.fillMaxWidth()) { Text("Flip") }
        else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onNext(cards.index, false) }, modifier = Modifier.weight(1f)) { Text("Still learning") }
            Button(onClick = { onNext(cards.index, true) }, modifier = Modifier.weight(1f)) { Text("Got it") }
        }
    }
}
