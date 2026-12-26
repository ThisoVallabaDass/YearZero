package com.yearzero.app.ui.nila

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.StartOffset
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Computer
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Toll
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yearzero.app.core.network.AiConfig
import com.yearzero.app.core.network.AiMode
import com.yearzero.app.core.network.AiProvider
import com.yearzero.app.core.time.Times
import com.yearzero.app.core.ui.cabin.BrassButton
import com.yearzero.app.core.ui.cabin.cabinDepth
import com.yearzero.app.core.ui.components.LessonText
import com.yearzero.app.core.ui.components.SectionCard
import com.yearzero.app.core.ui.components.ShipPanel
import com.yearzero.app.core.ui.motion.LocalVoyageCue
import com.yearzero.app.core.ui.motion.LocalVoyageEffects
import com.yearzero.app.core.ui.motion.SquashSwitch
import com.yearzero.app.core.ui.motion.VoyageCue
import com.yearzero.app.core.ui.motion.dropIn
import com.yearzero.app.core.ui.motion.popIn
import com.yearzero.app.core.ui.motion.rememberEntrance
import com.yearzero.app.core.ui.motion.squish
import com.yearzero.app.core.ui.motion.squishClick
import com.yearzero.app.core.ui.motion.swingIn
import com.yearzero.app.core.ui.motion.turnIn
import com.yearzero.app.core.ui.theme.PirateColors
import com.yearzero.app.feature.nila.NilaChat
import com.yearzero.app.feature.nila.NilaExtras
import com.yearzero.app.feature.nila.NilaRules
import com.yearzero.app.feature.nila.Verdict
import com.yearzero.app.feature.nila.data.CaptainNoteEntity
import com.yearzero.app.feature.nila.data.DayBerries
import com.yearzero.app.feature.nila.data.NilaMessageEntity
import com.yearzero.app.feature.nila.data.ThreadPreview
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// Things that look the same in both themes: Nila's speech, your own messages, brass buttons.
private val BubbleCreamTop = Color(0xFFFFFCF2)
private val BubbleCream = Color(0xFFFFF3D6)
private val BubbleInk = Color(0xFF2E2216)
private val BubbleEdge = Color(0xFFE2B865)
private val NextStepInk = Color(0xFFB3471F)
private val SeaBlue = Color(0xFF1777B8)
private val SeaBlueDeep = Color(0xFF0F5E98)
private val BrassTop = Color(0xFFFFE7A6)
private val BrassBottom = Color(0xFFE0B25A)
private val BrassInk = Color(0xFF3A260C)
private val BrassRim = Color(0xFF9A7030)
private val BrassFab = Color(0xFFF0C873)

/** Darker than the theme gold so bars reach 3:1 on the light card; the theme gold already does on the dark one. */
private val BerryGoldOnParchment = Color(0xFF9C732A)

/** Chip label to the question it asks; each one is a topic Nila can answer offline. */
private val Suggestions = listOf(
    "How's my day?" to "How is my day going?",
    "Sleep tips" to "Help me sleep better tonight",
    "Water check" to "How much water have I had?",
    "Screen time" to "How is my screen time today?",
    "Quiz me" to "Quiz me",
    "Food today" to "How is my food today?"
)

@Composable
private fun isDark() = MaterialTheme.colorScheme.background.luminance() < .5f

@Composable
private fun goodColor() = if (isDark()) Color(0xFF7FE0A8) else Color(0xFF1F7A4D)

// =============================================================================================
// Nila tab
// =============================================================================================

@Composable
fun NilaScreen(
    onOpenThread: (Long) -> Unit,
    onOpenNotes: () -> Unit,
    onOpenNote: (Long) -> Unit,
    onOpenAi: () -> Unit,
    viewModel: NilaViewModel = viewModel(factory = NilaViewModel.Factory),
    onLibrary: () -> Unit = onOpenNotes,
    onOpenCabin: (() -> Unit)? = null
) {
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    val today by viewModel.today.collectAsStateWithLifecycle()
    val loaded by viewModel.loaded.collectAsStateWithLifecycle()
    val past by viewModel.past.collectAsStateWithLifecycle()
    val chats by viewModel.chats.collectAsStateWithLifecycle()
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    val ai by viewModel.ai.collectAsStateWithLifecycle()
    val bounty by viewModel.bounty.collectAsStateWithLifecycle()
    val berryWeek by viewModel.berryWeek.collectAsStateWithLifecycle()
    val thinkingIn by viewModel.thinkingIn.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val playCue = LocalVoyageCue.current
    val entrance = rememberEntrance()

    val ask: (String) -> Unit = { text ->
        playCue(VoyageCue.TAP)
        scope.launch {
            val id = viewModel.startThread(text)
            viewModel.send(id, text)
            onOpenThread(id)
        }
    }
    val list = rememberLazyListState()

    LazyColumn(
        Modifier.fillMaxSize().imePadding(),
        state = list,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (onOpenCabin != null) item(key = "cabin") {
            BrassButton("3D cabin", onOpenCabin, Modifier.fillMaxWidth())
        }
        item(key = "hero") { NilaHero(today, loaded, ai.mode, onOpenAi, entrance) }
        item(key = "today") { TodayCard(today, loaded, Modifier.swingIn(1, entrance)) }
        item(key = "chat") {
            ConversationCard(
                chats, ai, busy = thinkingIn != null, onAsk = ask, onOpenThread = onOpenThread,
                // The keyboard would cover the message box, so the chat goes to the top while you type.
                onTyping = { scope.launch { delay(120); list.animateScrollToItem(CHAT_ITEM + if (onOpenCabin != null) 1 else 0) } },
                modifier = Modifier.swingIn(2, entrance)
            )
        }
        if (berryWeek.isNotEmpty()) item(key = "bounty") { BountyWeek(berryWeek, bounty, entrance, Modifier.swingIn(3, entrance)) }
        item(key = "log") { LogCard(notes, onLibrary, onOpenNote, Modifier.swingIn(4, entrance)) }
        if (past.isNotEmpty()) item(key = "past") {
            PastDaysCard(past, today?.day?.logicalDate ?: LocalDate.now(), Modifier.swingIn(5, entrance))
        }
    }
}

/** Nila by the stern windows, the AI switch above her, and what she has to say about the day. */
@Composable
private fun NilaHero(today: JudgedDay?, loaded: Boolean, mode: AiMode, onOpenAi: () -> Unit, entrance: Boolean) {
    val motion = LocalVoyageEffects.current.motion
    val mood = if (loaded) moodOf(today?.verdict) else NilaMood.CALM
    var cheer by remember { mutableStateOf<String?>(null) }
    var cheers by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(cheer) {
        if (cheer != null) {
            delay(3_000)
            cheer = null
        }
    }
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(128.dp).cabinDepth()) {
            NilaMoon(
                if (cheer != null) NilaMood.HAPPY else mood,
                Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = 4.dp).size(100.dp).dropIn(entrance, 120),
                look = Offset(.6f, .5f),
                onTap = {
                    cheer = Cheers[cheers % Cheers.size]
                    cheers++
                }
            )
            AiChip(mode, onOpenAi, Modifier.align(Alignment.TopEnd).popIn(entrance, 650))
        }
        SpeechBubble(Modifier.offset(y = (-4).dp).cabinDepth().popIn(entrance, 380, TransformOrigin(.15f, 0f))) {
            AnimatedContent(
                targetState = cheer,
                transitionSpec = {
                    if (!motion) EnterTransition.None togetherWith ExitTransition.None
                    else (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut()) using SizeTransform(clip = false)
                },
                label = "nilaSays"
            ) { line ->
                if (line != null) Text(line, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                else BubbleVerdict(today, loaded, mood)
            }
        }
    }
}

@Composable
private fun BubbleVerdict(today: JudgedDay?, loaded: Boolean, mood: NilaMood) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!loaded) {
            Text("Ahoy, captain!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Let me check today's log…", style = MaterialTheme.typography.bodyMedium)
        } else if (today == null) {
            Text("Ahoy, captain!", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("Your day starts with sustained morning activity.", style = MaterialTheme.typography.bodyMedium)
        } else {
            Text(spoken(today.verdict.headline, mood), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = NextStepInk)) { append("Next: ") }
                    append(today.verdict.nextStep)
                },
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

/** The way to the AI settings: a brass tag showing how Nila thinks right now. */
@Composable
private fun AiChip(mode: AiMode, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val source = remember { MutableInteractionSource() }
    val icon = when (mode) {
        AiMode.OFFLINE -> Icons.Filled.WifiOff
        AiMode.PRIVATE -> Icons.Filled.Computer
        AiMode.CONNECTED -> Icons.Filled.Cloud
    }
    Row(
        modifier.squish(source, .9f)
            .shadow(6.dp, CircleShape)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(BrassTop, BrassBottom)))
            .border(1.dp, BrassRim, CircleShape)
            .clickable(source, ripple(), onClickLabel = "Open AI settings", role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = "AI: ${mode.label}. Open AI settings" }
            .padding(horizontal = 12.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(icon, null, tint = BrassInk, modifier = Modifier.size(16.dp))
        Text(mode.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = BrassInk)
        Icon(Icons.Filled.Tune, null, tint = BrassInk, modifier = Modifier.size(16.dp))
    }
}

private val BubbleShape = RoundedCornerShape(20.dp)
private val TailX = 52.dp
private val TailHeight = 11.dp

/**
 * A cream speech bubble with a tail pointing up at Nila. The body is a plain rounded box, so its
 * shadow is the cheap kind; the tail is drawn on top afterwards, hiding the border where they join.
 */
@Composable
private fun SpeechBubble(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    CompositionLocalProvider(LocalContentColor provides BubbleInk) {
        Column(
            modifier.fillMaxWidth()
                .padding(top = TailHeight)
                .drawWithContent {
                    drawContent()
                    drawBubbleTail(TailX.toPx(), TailHeight.toPx(), 1.5.dp.toPx())
                }
                .shadow(10.dp, BubbleShape, ambientColor = Color.Black, spotColor = Color.Black)
                .background(Brush.verticalGradient(listOf(BubbleCreamTop, BubbleCream)), BubbleShape)
                .border(1.5.dp, BubbleEdge, BubbleShape)
                .padding(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 14.dp),
            content = content
        )
    }
}

/** The bubble's tail: its tip at [x], [h] above the bubble's top edge, leaning toward Nila. */
private fun DrawScope.drawBubbleTail(x: Float, h: Float, edge: Float) {
    val half = h * .82f
    val lean = h * .27f
    drawPath(Path().apply {
        moveTo(x - half, edge + 1f)
        lineTo(x - lean, -h)
        lineTo(x + half, edge + 1f)
        close()
    }, BubbleCreamTop)
    drawPath(Path().apply {
        moveTo(x - half, edge / 2f)
        lineTo(x - lean, -h)
        lineTo(x + half, edge / 2f)
    }, BubbleEdge, style = Stroke(edge, join = StrokeJoin.Round))
}

@Composable
private fun TodayCard(today: JudgedDay?, loaded: Boolean, modifier: Modifier = Modifier) {
    SectionCard(
        "Today", modifier,
        subtitle = when {
            !loaded -> "Reading the log…"
            today == null -> "Not started yet"
            else -> "So far, since you woke up"
        }
    ) { TodayStats(today, loaded) }
}

/** Sleep, screen, food and berries so far, and what helps or hurts. */
@Composable
internal fun TodayStats(today: JudgedDay?, loaded: Boolean) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!loaded) {
            Text("Sleep, screen time and berries will show here in a moment.", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else if (today == null) {
            Text("Morning phone activity starts your day automatically with Usage access.", style = MaterialTheme.typography.bodyMedium)
        } else {
            val dark = isDark()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                StatBadge(Icons.Filled.Bedtime, today.day.sleptMinutes?.let(NilaRules::duration) ?: "–", "slept",
                    if (dark) Color(0xFFA99BFF) else Color(0xFF5B4BC4), Modifier.weight(1f))
                StatBadge(Icons.Filled.PhoneAndroid, today.day.screenMinutes?.let(NilaRules::duration) ?: "–", "screen",
                    if (dark) Color(0xFF6CC4F0) else Color(0xFF1F78B4), Modifier.weight(1f))
                StatBadge(Icons.Filled.Restaurant, today.day.calories?.toString() ?: "–", "kcal",
                    if (dark) Color(0xFFFFA98A) else Color(0xFFB3471F), Modifier.weight(1f))
                StatBadge(Icons.Filled.Toll, "${today.day.berries}", "berries",
                    if (dark) PirateColors.LanternGold else BerryGoldOnParchment, Modifier.weight(1f))
            }
            if (today.verdict.helping.isEmpty() && today.verdict.hurting.isEmpty()) {
                Text("Nothing to weigh up yet. Log some water, sleep or a topic and I'll have a word.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else VerdictList(today.verdict)
        }
    }
}

@Composable
private fun StatBadge(icon: ImageVector, value: String, label: String, tint: Color, modifier: Modifier = Modifier) {
    Column(modifier.semantics(mergeDescendants = true) { }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Box(Modifier.size(40.dp).background(tint.copy(alpha = .18f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun VerdictList(verdict: Verdict) {
    val good = goodColor()
    val bad = MaterialTheme.colorScheme.error
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        verdict.helping.forEach { VerdictLine(Icons.Filled.CheckCircle, good, it, "Helping") }
        verdict.hurting.forEach { VerdictLine(Icons.Filled.Error, bad, it, "Hurting") }
    }
}

@Composable
private fun VerdictLine(icon: ImageVector, tint: Color, text: String, kind: String) {
    Row(
        Modifier.semantics(mergeDescendants = true) { contentDescription = "$kind: $text" },
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.padding(top = 1.dp).size(18.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

/** The home list's item index of the chat card: after the hero and Today. */
private const val CHAT_ITEM = 2

/** Ask Nila something, or carry on an earlier chat. */
@Composable
private fun ConversationCard(
    chats: List<ThreadPreview>,
    ai: AiConfig,
    busy: Boolean,
    onAsk: (String) -> Unit,
    onOpenThread: (Long) -> Unit,
    onTyping: () -> Unit,
    modifier: Modifier = Modifier
) {
    SectionCard("Chat with Nila", modifier, subtitle = connectionHint(ai)) { ConversationList(chats, busy, onAsk, onOpenThread, onTyping) }
}

/** The message box, a few questions to start with, and the chats so far. */
@Composable
internal fun ConversationList(
    chats: List<ThreadPreview>, busy: Boolean, onAsk: (String) -> Unit, onOpenThread: (Long) -> Unit, onTyping: () -> Unit = {}
) {
    var question by rememberSaveable { mutableStateOf("") }
    var showAll by rememberSaveable { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Composer(
            question, { question = it },
            onSend = {
                val q = question.trim()
                if (q.isNotEmpty()) {
                    question = ""
                    onAsk(q)
                }
            },
            enabled = !busy,
            placeholder = if (busy) "Nila is still answering…" else "Ask Nila anything…",
            onFocused = onTyping
        )
        if (chats.isEmpty()) {
            Text("Or start with one of these:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SuggestionChips(enabled = !busy, onAsk = onAsk)
        if (chats.isNotEmpty()) {
            Column {
                (if (showAll) chats else chats.take(3)).forEach { chat -> ChatRow(chat, now) { onOpenThread(chat.id) } }
            }
            if (chats.size > 3) {
                TextButton(onClick = { showAll = !showAll }) {
                    Text(if (showAll) "Show fewer" else "Show all ${chats.size} chats")
                    Icon(if (showAll) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
                }
            }
        }
    }
}

internal fun connectionHint(ai: AiConfig): String = when {
    ai.mode == AiMode.OFFLINE -> "Offline: Nila answers from this phone"
    !ai.anyConfigured -> "${ai.mode.label} isn't set up, so Nila answers offline"
    ai.mode == AiMode.PRIVATE -> "Private AI on your own computer"
    ai.shareDay == true -> "Connected AI · Day sharing on"
    else -> "Only the message you type goes to the cloud AI"
}

/** One row that scrolls sideways, so the chips never push the page down. */
@Composable
internal fun SuggestionChips(enabled: Boolean, onAsk: (String) -> Unit, edge: androidx.compose.ui.unit.Dp = 0.dp) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = edge), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Suggestions.forEach { (label, question) ->
            AssistChip(onClick = { onAsk(question) }, label = { Text(label) }, enabled = enabled)
        }
    }
}

@Composable
internal fun ChatRow(chat: ThreadPreview, now: Long, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .squishClick(RoundedCornerShape(12.dp), onClickLabel = "Open chat", onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(36.dp).background(SeaBlue.copy(alpha = .16f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.ChatBubble, null, tint = if (isDark()) Color(0xFF6CC4F0) else SeaBlue, modifier = Modifier.size(18.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(chat.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            chat.lastText?.let { last ->
                Text(
                    (if (chat.lastFromUser == true) "You: " else "Nila: ") + last.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty(),
                    style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(ago(chat.updatedAtMillis, now), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    }
}

/** Seven days of berries, oldest first. Only the chosen day shows its number; tap a column to choose it. */
@Composable
private fun BountyWeek(week: List<DayBerries>, total: Int, entrance: Boolean, modifier: Modifier = Modifier) {
    SectionCard("Bounty", modifier, subtitle = "${week.sumOf { it.berries }} berries this week · $total in all") { BountyChart(week, entrance) }
}

@Composable
internal fun BountyChart(week: List<DayBerries>, entrance: Boolean) {
    var selected by remember(week.last().date) { mutableIntStateOf(week.lastIndex) }
    val motion = LocalVoyageEffects.current.motion
    val bar = if (isDark()) Brush.verticalGradient(listOf(Color(0xFFFFD98A), PirateColors.AntiqueGold))
    else Brush.verticalGradient(listOf(Color(0xFFC99A45), BerryGoldOnParchment))
    val max = week.maxOf { it.berries }.coerceAtLeast(1)
    val dayName = { d: DayBerries ->
        if (d.date == week.last().date) "Today" else d.date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
    }
    val weekTotal = week.sumOf { it.berries }
    // The bars spring up one after another when the page first opens (from a sliver, never a zero scale).
    val grow = remember { List(week.size) { Animatable(if (entrance && motion) .01f else 1f) } }
    LaunchedEffect(Unit) {
        grow.forEachIndexed { i, a ->
            if (a.value < 1f) launch {
                delay(420L + 60L * i)
                a.animateTo(1f, spring(dampingRatio = .42f, stiffness = Spring.StiffnessLow))
            }
        }
    }
    if (weekTotal == 0) {
        Text(
            "No berries yet this week. Finish a topic, review cards, log a clean meal or train to earn some.",
            style = MaterialTheme.typography.bodyMedium
        )
    } else BountyBars(week, max, selected, { selected = it }, bar, grow, dayName)
}

@Composable
private fun BountyBars(
    week: List<DayBerries>,
    max: Int,
    selected: Int,
    onSelect: (Int) -> Unit,
    bar: Brush,
    grow: List<Animatable<Float, *>>,
    dayName: (DayBerries) -> String
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            Modifier.fillMaxWidth().height(112.dp).semantics {
                contentDescription = "Berries per day: " + week.joinToString { "${dayName(it)} ${it.berries}" }
            },
            verticalAlignment = Alignment.Bottom
        ) {
            week.forEachIndexed { i, day ->
                Column(
                    Modifier.weight(1f).fillMaxHeight().clickable { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Bottom
                ) {
                    Text(
                        if (i == selected) day.berries.toString() else "",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Box(
                        Modifier.width(22.dp).fillMaxHeight(day.berries.toFloat() / max)
                            .graphicsLayer {
                                transformOrigin = TransformOrigin(.5f, 1f)
                                scaleY = grow[i].value
                            }
                            .background(bar, RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                    )
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth()) {
            week.forEachIndexed { i, day ->
                Text(
                    dayName(day),
                    Modifier.weight(1f).clickable { onSelect(i) },
                    style = MaterialTheme.typography.labelSmall,
                    color = if (i == selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun LogCard(notes: List<CaptainNoteEntity>, onOpenNotes: () -> Unit, onOpenNote: (Long) -> Unit, modifier: Modifier = Modifier) {
    val now = System.currentTimeMillis()
    SectionCard(
        "Captain's Log", modifier,
        subtitle = when (notes.size) {
            0 -> "Your notes"
            1 -> "1 note"
            else -> "${notes.size} notes"
        },
        action = { RoundBrassButton(Icons.Filled.Add, "New note") { onOpenNote(0) } }
    ) {
        if (notes.isEmpty()) {
            Text("Plans, lessons, ideas: write them here. Nila and Voyage's search can find them later.", style = MaterialTheme.typography.bodyMedium)
        } else {
            Column { notes.take(2).forEach { n -> NoteRow(n, now) { onOpenNote(n.id) } } }
        }
        LinkRow("Search the library", onOpenNotes)
    }
}

@Composable
internal fun NoteRow(note: CaptainNoteEntity, now: Long, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth()
            .squishClick(RoundedCornerShape(12.dp), onClickLabel = "Open note", onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(Icons.Filled.Description, null, tint = if (isDark()) PirateColors.LanternGold else BerryGoldOnParchment)
        Column(Modifier.weight(1f)) {
            Text(note.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val preview = notePreview(note.body, 80)
            if (preview.isNotEmpty()) Text(preview, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text(ago(note.updatedAtMillis, now), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun LinkRow(text: String, onClick: () -> Unit) {
    val color = MaterialTheme.colorScheme.primary
    Row(
        Modifier.fillMaxWidth()
            .squishClick(RoundedCornerShape(12.dp), onClickLabel = text, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = color, modifier = Modifier.weight(1f))
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = color)
    }
}

@Composable
private fun RoundBrassButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        Modifier.size(40.dp).squish(source, .86f)
            .shadow(4.dp, CircleShape)
            .clip(CircleShape)
            .background(Brush.verticalGradient(listOf(BrassTop, BrassBottom)))
            .border(1.dp, BrassRim, CircleShape)
            .clickable(source, ripple(), role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center
    ) { Icon(icon, null, tint = BrassInk) }
}

/** The last week, one line a day with Nila's face; tap a day for her reasons. */
@Composable
private fun PastDaysCard(past: List<JudgedDay>, today: LocalDate, modifier: Modifier = Modifier) {
    SectionCard("Past days", modifier, subtitle = "Tap a day to see why") { PastDaysList(past, today) }
}

@Composable
internal fun PastDaysList(past: List<JudgedDay>, today: LocalDate) {
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val motion = LocalVoyageEffects.current.motion
    Box {
        Column {
            past.forEach { p ->
                val key = p.day.logicalDate.toString()
                val expanded = open == key
                Row(
                    Modifier.fillMaxWidth()
                        .squishClick(RoundedCornerShape(12.dp), onClickLabel = if (expanded) "Hide reasons" else "Show reasons") {
                            open = if (expanded) null else key
                        }
                        .padding(horizontal = 4.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    NilaAvatar(moodOf(p.verdict), Modifier.size(32.dp))
                    Column(Modifier.weight(1f)) {
                        Text(dayLabel(p.day.logicalDate, today), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(p.verdict.headline, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                    }
                    if (p.day.berries > 0) {
                        Text("+${p.day.berries}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                            color = if (isDark()) PirateColors.LanternGold else BerryGoldOnParchment)
                    }
                    Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
                }
                AnimatedVisibility(
                    expanded,
                    enter = if (motion) expandVertically() + fadeIn() else EnterTransition.None,
                    exit = if (motion) shrinkVertically() + fadeOut() else ExitTransition.None
                ) {
                    Column(Modifier.padding(start = 48.dp, end = 4.dp, bottom = 8.dp)) {
                        if (p.verdict.helping.isEmpty() && p.verdict.hurting.isEmpty()) {
                            Text("Too little was recorded that day.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        } else VerdictList(p.verdict)
                    }
                }
            }
        }
    }
}

// =============================================================================================
// Shared pieces
// =============================================================================================

/** A detail page's title row: back, an optional picture, the title, and actions on the right. [compact] suits long titles. */
@Composable
private fun PageHeader(
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    leading: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
        if (leading != null) {
            leading()
            Spacer(Modifier.width(10.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                fontWeight = if (compact) FontWeight.SemiBold else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        actions()
    }
}

/** A rounded message box with a round send button. */
@Composable
internal fun Composer(
    value: String,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
    enabled: Boolean,
    placeholder: String,
    modifier: Modifier = Modifier,
    onFocused: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val canSend = enabled && value.isNotBlank()
    val shape = RoundedCornerShape(24.dp)
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.weight(1f)
                .onFocusChanged { if (it.isFocused) onFocused?.invoke() }
                .semantics { contentDescription = placeholder },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            keyboardActions = KeyboardActions(onSend = { if (canSend) onSend() }),
            maxLines = 5,
            decorationBox = { inner ->
                Box(
                    Modifier.heightIn(min = 48.dp)
                        .background(colors.surfaceContainerHighest, shape)
                        .border(1.dp, colors.outlineVariant, shape)
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    if (value.isEmpty()) {
                        Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    inner()
                }
            }
        )
        SendButton(canSend, onSend)
    }
}

@Composable
private fun SendButton(enabled: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val motion = LocalVoyageEffects.current.motion
    val grow by animateFloatAsState(if (enabled || !motion) 1f else .86f, spring(dampingRatio = .45f, stiffness = 500f), label = "send")
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier.size(48.dp)
            .graphicsLayer { scaleX = grow; scaleY = grow }
            .squish(source, .88f)
            .shadow(if (enabled) 6.dp else 0.dp, CircleShape)
            .clip(CircleShape)
            .background(if (enabled) Brush.verticalGradient(listOf(SeaBlue, SeaBlueDeep)) else SolidColor(colors.surfaceContainerHighest))
            .clickable(source, ripple(), enabled = enabled, role = Role.Button, onClickLabel = "Send", onClick = onClick)
            .semantics { contentDescription = "Send" },
        contentAlignment = Alignment.Center
    ) {
        Icon(Icons.AutoMirrored.Filled.Send, null, tint = if (enabled) Color.White else colors.onSurfaceVariant, modifier = Modifier.size(22.dp))
    }
}

@Composable
internal fun SearchPill(query: String, onQuery: (String) -> Unit, placeholder: String) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    BasicTextField(
        value = query,
        onValueChange = onQuery,
        modifier = Modifier.fillMaxWidth().semantics { contentDescription = placeholder },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        decorationBox = { inner ->
            Row(
                Modifier.background(colors.surfaceContainerHighest, shape).border(1.dp, colors.outlineVariant, shape)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Filled.Search, null, tint = colors.onSurfaceVariant)
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                    inner()
                }
                if (query.isNotEmpty()) {
                    Icon(
                        Icons.Filled.Close, contentDescription = "Clear search", tint = colors.onSurfaceVariant,
                        modifier = Modifier.size(22.dp).clip(CircleShape).clickable { onQuery("") }
                    )
                }
            }
        }
    )
}

// =============================================================================================
// Chat
// =============================================================================================

@Composable
fun ChatScreen(threadId: Long, onBack: () -> Unit, onAi: () -> Unit = {}, onOpen: (String) -> Unit = {}, viewModel: NilaViewModel = viewModel(factory = NilaViewModel.Factory)) {
    val messages by remember(threadId) { viewModel.messages(threadId) }.collectAsStateWithLifecycle(null)
    val thinkingIn by viewModel.thinkingIn.collectAsStateWithLifecycle()
    val ai by viewModel.ai.collectAsStateWithLifecycle()
    val chats by viewModel.chats.collectAsStateWithLifecycle()
    val title = chats.firstOrNull { it.id == threadId }?.title ?: "Chat with Nila"
    var text by rememberSaveable { mutableStateOf("") }
    var renaming by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val list = rememberLazyListState()
    val shown = messages.orEmpty()
    // Messages already there when the chat opened sit still; new ones turn in.
    val firstSeen = remember(threadId) { LongArray(1) { -1L } }
    if (messages != null && firstSeen[0] < 0) firstSeen[0] = shown.maxOfOrNull { it.id } ?: 0L
    val waiting = thinkingIn == threadId
    LaunchedEffect(shown.size, waiting) {
        val last = shown.size + (if (waiting) 1 else 0) - 1
        if (last >= 0) list.animateScrollToItem(last)
    }

    // A quiz or a deck of cards needs the room the keyboard takes.
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(shown.lastOrNull()?.id) {
        val last = shown.lastOrNull() ?: return@LaunchedEffect
        if (last.id > firstSeen[0] && NilaExtras.decode(last.extras).let { it.quiz != null || it.cards != null }) keyboard?.hide()
    }

    if (renaming) {
        var name by rememberSaveable { mutableStateOf(title) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("Rename chat") },
            text = { OutlinedTextField(name, { name = it.take(60) }, singleLine = true, label = { Text("Name") }) },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = { viewModel.renameThread(threadId, name); renaming = false }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("Cancel") } }
        )
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete this chat?") },
            text = { Text("Its messages are removed from this phone. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = { deleting = false; viewModel.deleteThread(threadId); onBack() }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } }
        )
    }

    MoonSky {
    Column(Modifier.fillMaxSize().imePadding()) {
        var menu by remember { mutableStateOf(false) }
        PageHeader(
            title, "Chat with Nila · ${ai.mode.label}", onBack, Modifier.padding(horizontal = 4.dp), compact = true,
            leading = { NilaAvatar(if (waiting) NilaMood.CALM else NilaMood.CONTENT, Modifier.size(38.dp), look = if (waiting) Offset(.5f, -.8f) else Offset.Zero, animated = true) }
        ) {
            Box {
                IconButton(onClick = { menu = true }) { Icon(Icons.Filled.MoreVert, contentDescription = "Chat options") }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(text = { Text("AI settings") }, onClick = { menu = false; onAi() })
                    DropdownMenuItem(text = { Text("Rename") }, leadingIcon = { Icon(Icons.Filled.Edit, null) }, onClick = { menu = false; renaming = true })
                    DropdownMenuItem(
                        text = { Text("Delete chat", color = MaterialTheme.colorScheme.error) },
                        leadingIcon = { Icon(Icons.Filled.Delete, null, tint = MaterialTheme.colorScheme.error) },
                        onClick = { menu = false; deleting = true }
                    )
                }
            }
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            state = list,
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(shown, key = { it.id }) { m ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MessageBubble(m, animate = m.id > firstSeen[0])
                    val extras = remember(m.extras) { NilaExtras.decode(m.extras) }
                    if (!m.fromUser && m.extras.isNotEmpty()) NilaExtrasView(
                        m.id, extras, latest = m.id == shown.last().id, enabled = thinkingIn == null,
                        onSend = { viewModel.send(threadId, it) }, onOpen = onOpen, viewModel = viewModel
                    )
                }
            }
            if (waiting) item(key = "typing") { TypingBubble() }
        }
        Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (ai.mode == AiMode.CONNECTED && ai.anyConfigured && ai.shareDay == null) {
                ShareDayCard(onChoose = viewModel::setShareDay)
            } else if (ai.mode == AiMode.CONNECTED && ai.anyConfigured) {
                Text(if (ai.shareDay == true) "Connected AI sees this chat and your daily numbers." else "Connected AI sees only the message you send.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Composer(
                text, { text = it },
                onSend = {
                    val clean = text.trim()
                    if (clean.isNotEmpty()) {
                        viewModel.send(threadId, clean)
                        text = ""
                    }
                },
                enabled = thinkingIn == null,
                placeholder = if (thinkingIn == null) "Message Nila…" else "Nila is answering…"
            )
        }
    }
    }
}

/** Asked once: without it, cloud Nila can't remember the chat or know your day. */
@Composable
private fun ShareDayCard(onChoose: (Boolean) -> Unit) {
    ShipPanel {
        Text("Let Nila know your day?", style = MaterialTheme.typography.titleMedium)
        Text(SHARE_DAY_TEXT, style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onChoose(true) }) { Text("Share") }
            TextButton(onClick = { onChoose(false) }) { Text("Only my message") }
        }
    }
}

private const val SHARE_DAY_TEXT = "To hold a conversation, your cloud AI needs this chat plus your sleep, water, food, training, steps, screen time and " +
    "study progress. Urges, blocked sites and apps, saved notes and money are never added. You can change this in AI settings."

@Composable
private fun MessageBubble(m: NilaMessageEntity, animate: Boolean) {
    val mine = m.fromUser
    Row(
        Modifier.fillMaxWidth().turnIn(fromEnd = mine, play = animate),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start,
        verticalAlignment = Alignment.Bottom
    ) {
        if (!mine) {
            NilaAvatar(NilaMood.CONTENT, Modifier.padding(bottom = if (m.footer.isEmpty()) 0.dp else 18.dp).size(30.dp))
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.widthIn(max = 520.dp).padding(start = if (mine) 34.dp else 0.dp, end = if (mine) 0.dp else 12.dp), horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
            val shape = if (mine) RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp) else RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)
            Box(
                Modifier.shadow(4.dp, shape)
                    .background(
                        if (mine) Brush.linearGradient(listOf(Color(0xff1b7686), Color(0xff12516c))) else Brush.verticalGradient(listOf(Color(0xff233c56), Color(0xff1a3049))),
                        shape
                    )
                    .border(1.dp, Color.White.copy(.12f), shape)
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                SelectionContainer {
                    Text(m.text, style = MaterialTheme.typography.bodyLarge, color = if (mine) Color.White else Color(0xfff9f3de))
                }
            }
            Text(
                    listOf(Times.formatTime(m.sentAtMillis), NilaChat.footerLabel(m.footer)).filter { it.isNotEmpty() }.joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp, top = 4.dp)
                )
        }
    }
}

/** Nila looks up, thinking, while three dots bounce. */
@Composable
private fun TypingBubble() {
    val motion = LocalVoyageEffects.current.motion
    val shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp)
    Row(
        Modifier.semantics(mergeDescendants = true) { contentDescription = "Nila is thinking" },
        verticalAlignment = Alignment.Bottom
    ) {
        NilaAvatar(NilaMood.CALM, Modifier.size(30.dp), look = Offset(.5f, -.8f), animated = true)
        Spacer(Modifier.width(8.dp))
        Row(
            Modifier.shadow(4.dp, shape)
                .background(Brush.verticalGradient(listOf(Color(0xff233c56), Color(0xff1a3049))), shape)
                .border(1.dp, Color.White.copy(.12f), shape)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val bounce = if (motion) rememberInfiniteTransition(label = "typing") else null
            repeat(3) { i ->
                val y = bounce?.animateFloat(
                    0f, 1f,
                    infiniteRepeatable(tween(420), RepeatMode.Reverse, initialStartOffset = StartOffset(i * 140)),
                    label = "dot$i"
                )
                Box(
                    Modifier.size(8.dp)
                        .graphicsLayer { translationY = -(y?.value ?: 0f) * 6.dp.toPx() }
                        .background(Color(0xffffd78d), CircleShape)
                )
            }
        }
    }
}

// =============================================================================================
// Captain's Log
// =============================================================================================

@Composable
fun NotesScreen(onBack: () -> Unit, onOpenNote: (Long) -> Unit, viewModel: NilaViewModel = viewModel(factory = NilaViewModel.Factory)) {
    val notes by viewModel.notes.collectAsStateWithLifecycle()
    var query by rememberSaveable { mutableStateOf("") }
    val shown = remember(notes, query) {
        notes.filter { query.isBlank() || it.title.contains(query, true) || it.body.contains(query, true) }
    }
    val now = System.currentTimeMillis()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize().imePadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                PageHeader(
                    "Captain's Log",
                    when (notes.size) {
                        0 -> "Your notes, kept on this phone"
                        1 -> "1 note"
                        else -> "${notes.size} notes"
                    },
                    onBack
                )
            }
            if (notes.isNotEmpty()) item { SearchPill(query, { query = it }, "Search notes") }
            when {
                notes.isEmpty() -> item {
                    ShipPanel {
                        Text("The log is empty", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Write down plans, lessons and ideas. They stay on this phone, and Nila and Voyage's search can find them.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                shown.isEmpty() -> item {
                    Text("No note matches \"$query\".", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(8.dp))
                }
            }
            items(shown, key = { it.id }) { n ->
                SectionCard(n.title, subtitle = edited(n.updatedAtMillis, now), onClick = { onOpenNote(n.id) }, onClickLabel = "Open note") {
                    val preview = notePreview(n.body)
                    if (preview.isNotEmpty()) Text(preview, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = { onOpenNote(0) },
            icon = { Icon(Icons.Filled.Add, null) },
            text = { Text("New note", fontWeight = FontWeight.SemiBold) },
            modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
            containerColor = BrassFab,
            contentColor = BrassInk
        )
    }
}

/** [id] 0 = a new note. Changes save by themselves a moment after you stop typing, and when you leave. */
@Composable
fun NoteScreen(id: Long, onBack: () -> Unit, prompt: String = "", viewModel: NilaViewModel = viewModel(factory = NilaViewModel.Factory)) {
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf(prompt) }
    var savedTitle by rememberSaveable { mutableStateOf("") }
    var savedBody by rememberSaveable { mutableStateOf(prompt) }
    var noteId by rememberSaveable { mutableLongStateOf(id) }
    var loaded by rememberSaveable { mutableStateOf(id == 0L) }
    var preview by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val colors = MaterialTheme.colorScheme
    LaunchedEffect(id) {
        if (!loaded) viewModel.note(id)?.let {
            title = it.title; body = it.body
            savedTitle = it.title; savedBody = it.body
        }
        loaded = true
    }
    val blank = title.isBlank() && body.isBlank()
    val dirty = loaded && !blank && (title != savedTitle || body != savedBody)

    suspend fun save() {
        if (!dirty) return
        val t = title
        val b = body
        viewModel.saveNote(noteId.takeIf { it != 0L }, t, b)?.let { noteId = it }
        savedTitle = t
        savedBody = b
    }
    fun leave() {
        scope.launch {
            save()
            onBack()
        }
    }
    LaunchedEffect(title, body, loaded) {
        if (dirty) {
            delay(900)
            save()
        }
    }
    BackHandler { leave() }

    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("Delete this note?") },
            text = { Text("It is removed from the log and from search. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    deleting = false
                    viewModel.deleteNote(noteId)
                    onBack()
                }) { Text("Delete", color = colors.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("Cancel") } }
        )
    }

    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PageHeader(
            if (noteId == 0L) "New note" else "Log entry",
            when {
                !loaded -> "Opening…"
                dirty -> "Saving…"
                noteId == 0L -> "Saves as you write"
                else -> "Saved"
            },
            onBack = { leave() }
        ) {
            IconButton(onClick = { preview = !preview }) {
                Icon(if (preview) Icons.Filled.Edit else Icons.Filled.Visibility, contentDescription = if (preview) "Edit" else "Preview")
            }
            if (noteId != 0L) IconButton(onClick = { deleting = true }) { Icon(Icons.Filled.Delete, contentDescription = "Delete note") }
            IconButton(onClick = { leave() }) { Icon(Icons.Filled.Check, contentDescription = "Done") }
        }
        ShipPanel {
            BasicTextField(
                value = title,
                onValueChange = { title = it },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Title" },
                singleLine = true,
                enabled = loaded && !preview,
                textStyle = MaterialTheme.typography.headlineSmall.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                decorationBox = { inner ->
                    Box {
                        if (title.isEmpty()) Text("Title", style = MaterialTheme.typography.headlineSmall, color = colors.onSurfaceVariant)
                        inner()
                    }
                }
            )
            HorizontalDivider(color = colors.outlineVariant)
            if (preview) {
                if (body.isBlank()) Text("Nothing to preview yet.", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                else LessonText(body)
            } else {
                BasicTextField(
                    value = body,
                    onValueChange = { body = it },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 280.dp).semantics { contentDescription = "Note" },
                    enabled = loaded,
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    decorationBox = { inner ->
                        Box {
                            if (body.isEmpty()) {
                                Text("Write here. Markdown works: # for a heading, ``` around code.", style = MaterialTheme.typography.bodyLarge, color = colors.onSurfaceVariant)
                            }
                            inner()
                        }
                    }
                )
            }
        }
    }
}

// =============================================================================================
// AI settings
// =============================================================================================

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiSettingsScreen(onBack: () -> Unit, viewModel: NilaViewModel = viewModel(factory = NilaViewModel.Factory)) {
    val config by viewModel.ai.collectAsStateWithLifecycle()
    val result by viewModel.testResult.collectAsStateWithLifecycle()
    var confirmConnected by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    if (confirmConnected) AlertDialog(
        onDismissRequest = { confirmConnected = false },
        title = { Text("Enable Connected AI?") },
        text = { Text("Configured cloud AI providers may receive your current chat message, learning requests, lesson content and meal descriptions. Nila will ask before sharing the chat or your daily numbers with it, and never adds saved notes, urges or money. Avoid typing sensitive information. Auto can fall back to another configured cloud provider.") },
        confirmButton = { TextButton(onClick = { viewModel.setMode(AiMode.CONNECTED); confirmConnected = false }) { Text("Enable cloud AI") } },
        dismissButton = { TextButton(onClick = { confirmConnected = false }) { Text("Cancel") } }
    )
    LazyColumn(
        Modifier.fillMaxSize().imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item { PageHeader("How Nila thinks", "AI settings", onBack) }
        item {
            ShipPanel {
                AiMode.entries.forEach { mode ->
                    ModeOption(mode, selected = config.mode == mode) {
                        if (mode == AiMode.CONNECTED && config.mode != mode) confirmConnected = true else viewModel.setMode(mode)
                    }
                }
            }
        }
        when (config.mode) {
            AiMode.OFFLINE -> item {
                SectionCard("Nila is offline", subtitle = "No AI requests leave this phone") {
                    Text(
                        "She still logs what you tell her, sums up your day, and builds lessons, quizzes and roadmaps from Wikipedia. Open conversation needs an AI.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }
            AiMode.PRIVATE -> item {
                SectionCard("Your computer", subtitle = providerStatus(AiProvider.OLLAMA, config)) {
                    ProviderForm(AiProvider.OLLAMA, config, viewModel)
                }
            }
            AiMode.CONNECTED -> {
                item {
                    SectionCard("AI providers", subtitle = "Tried in this order. Tap one to set it up.") {
                        Column {
                            AiProvider.entries.forEach { p ->
                                ProviderRow(p, config, expanded = editing == p.name, onToggle = { editing = if (editing == p.name) null else p.name }, viewModel = viewModel)
                            }
                        }
                    }
                }
                item {
                    SectionCard("What Nila may share", subtitle = if (config.shareDay == true) "This chat and your daily numbers" else "Only the message you send") {
                        Text(SHARE_DAY_TEXT, style = MaterialTheme.typography.bodySmall)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Share my day and chat", Modifier.weight(1f))
                            SquashSwitch(checked = config.shareDay == true, onCheckedChange = viewModel::setShareDay)
                        }
                    }
                }
                val usable = AiProvider.entries.filter { config.isConfigured(it) }
                if (usable.size >= 2 || config.provider != null) item {
                    SectionCard("Which to use", subtitle = "Auto tries each one that is set up, in order") {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(config.provider == null, { viewModel.setProvider(null) }, { Text("Auto") })
                            (usable + listOfNotNull(config.provider)).distinct().forEach { p ->
                                FilterChip(config.provider == p, { viewModel.setProvider(p) }, { Text("Only ${p.label}") })
                            }
                        }
                    }
                }
            }
        }
        if (config.mode != AiMode.OFFLINE) item {
            SectionCard("Check the connection", subtitle = if (config.anyConfigured) "Sends one short test message" else "Set up a provider first") {
                Button(enabled = config.anyConfigured, onClick = viewModel::testAi) {
                    Icon(Icons.Filled.Bolt, null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Test Nila")
                }
                result?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
        item {
            Text(
                "API keys are encrypted on this phone and only sent to their own provider. Looking up a subject on Wikipedia for lessons, quizzes and roadmaps is separate from this setting.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }
    }
}

@Composable
private fun ModeOption(mode: AiMode, selected: Boolean, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    val source = remember { MutableInteractionSource() }
    val (icon, line) = when (mode) {
        AiMode.OFFLINE -> Icons.Filled.WifiOff to "Rules on this phone. No AI; subjects you ask to learn are looked up on Wikipedia."
        AiMode.PRIVATE -> Icons.Filled.Computer to "Ollama on your own computer, over your Wi-Fi."
        AiMode.CONNECTED -> Icons.Filled.Cloud to "Cloud AI you set up, such as Gemini's free tier."
    }
    Row(
        Modifier.fillMaxWidth()
            .squish(source, .97f)
            .clip(shape)
            .background(if (selected) colors.secondaryContainer else Color.Transparent)
            .border(if (selected) 2.dp else 1.dp, if (selected) colors.secondary else colors.outlineVariant, shape)
            .selectable(selected, interactionSource = source, indication = ripple(), role = Role.RadioButton, onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(Modifier.size(40.dp).background(colors.primary.copy(alpha = .15f), CircleShape), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = colors.primary)
        }
        Column(Modifier.weight(1f)) {
            Text(mode.label, style = MaterialTheme.typography.titleMedium)
            Text(line, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
        RadioButton(selected = selected, onClick = null)
    }
}

private fun providerStatus(p: AiProvider, config: AiConfig): String = when {
    p in config.route() -> "In use"
    config.isConfigured(p) -> "Set up, not in use"
    else -> "Not set up"
}

@Composable
private fun ProviderRow(p: AiProvider, config: AiConfig, expanded: Boolean, onToggle: () -> Unit, viewModel: NilaViewModel) {
    val motion = LocalVoyageEffects.current.motion
    val ready = config.isConfigured(p)
    Column {
        Row(
            Modifier.fillMaxWidth()
                .squishClick(RoundedCornerShape(12.dp), onClickLabel = if (expanded) "Close" else "Set up", onClick = onToggle)
                .padding(horizontal = 4.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                Modifier.size(12.dp).background(
                    if (p in config.route()) goodColor() else if (ready) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant,
                    CircleShape
                )
            )
            Column(Modifier.weight(1f)) {
                Text(p.label, style = MaterialTheme.typography.titleSmall)
                Text(
                    providerStatus(p, config) + if (p == AiProvider.GEMINI) " · has a free tier" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, null)
        }
        AnimatedVisibility(
            expanded,
            enter = if (motion) expandVertically() + fadeIn() else EnterTransition.None,
            exit = if (motion) shrinkVertically() + fadeOut() else ExitTransition.None
        ) {
            Column(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp)) { ProviderForm(p, config, viewModel) }
        }
    }
}

@Composable
private fun ProviderForm(p: AiProvider, config: AiConfig, viewModel: NilaViewModel) {
    var secret by remember(p) { mutableStateOf("") }
    var model by remember(p, config.modelFor(p)) { mutableStateOf(config.modelFor(p)) }
    var url by remember(config.ollamaUrl) { mutableStateOf(config.ollamaUrl) }
    val changed = (p.needsKey && secret.isNotBlank()) || (!p.needsKey && url.trim() != config.ollamaUrl) || model.trim() != config.modelFor(p)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (p.needsKey) {
            OutlinedTextField(
                secret, { secret = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(if (p in config.withKey) "Replace API key" else "API key") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password)
            )
        } else {
            OutlinedTextField(
                url, { url = it }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("Address, e.g. http://192.168.1.5:11434") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri)
            )
        }
        OutlinedTextField(model, { model = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Model") })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(enabled = changed, onClick = {
                if (p.needsKey && secret.isNotBlank()) viewModel.setKey(p, secret)
                if (!p.needsKey && url.trim() != config.ollamaUrl) viewModel.setOllamaUrl(url)
                if (model.trim() != config.modelFor(p)) viewModel.setModel(p, model)
                secret = ""
            }) { Text("Save") }
            if (p in config.withKey) {
                TextButton(onClick = { viewModel.setKey(p, "") }) { Text("Remove key", color = MaterialTheme.colorScheme.error) }
            }
        }
    }
}
