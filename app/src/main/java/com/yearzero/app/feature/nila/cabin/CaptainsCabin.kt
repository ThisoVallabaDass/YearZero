package com.yearzero.app.feature.nila.cabin

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import android.app.Activity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.offset
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yearzero.app.core.ui.cabin.BrassKnob
import com.yearzero.app.core.ui.cabin.EngravedLabel
import com.yearzero.app.core.ui.cabin.SceneTag
import com.yearzero.app.core.ui.cabin.ShipColors
import com.yearzero.app.core.ui.icons.PirateIcons
import com.yearzero.app.core.ui.motion.LocalSceneSettings
import com.yearzero.app.core.ui.motion.LocalVoyageEffects
import com.yearzero.app.core.ui.scene.SceneStyle
import com.yearzero.app.feature.deck.DeckViewModel
import com.yearzero.app.feature.deck.captain.DeckInk
import com.yearzero.app.feature.deck.captain.DeckNews
import com.yearzero.app.feature.deck.captain.Heading
import com.yearzero.app.feature.deck.captain.Ink
import com.yearzero.app.feature.deck.captain.LogLine
import com.yearzero.app.feature.deck.captain.NO_VERDICT
import com.yearzero.app.feature.deck.captain.SceneAnchor
import com.yearzero.app.feature.deck.captain.SceneHotspot
import com.yearzero.app.feature.deck.captain.TagAction
import com.yearzero.app.feature.deck.captain.accessibleButton
import com.yearzero.app.feature.deck.captain.chartTitle
import com.yearzero.app.feature.deck.captain.reducedMotion
import com.yearzero.app.feature.nila.NilaRules
import com.yearzero.app.feature.nila.data.CaptainNoteEntity
import com.yearzero.app.ui.nila.JudgedDay
import com.yearzero.app.ui.nila.NilaScreen
import com.yearzero.app.ui.nila.NilaMood
import com.yearzero.app.ui.nila.NilaMoon
import com.yearzero.app.ui.nila.moodOf
import com.yearzero.app.ui.nila.NilaViewModel
import com.yearzero.app.ui.voyage.VoyageViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Where the things in the cabin lead. All of it is what Nila's page and the app could do before. */
class CabinOrders(
    val go: (Heading) -> Unit,
    val talk: () -> Unit,
    val openThread: (Long) -> Unit,
    val openNotes: () -> Unit,
    /** 0 starts a new note. */
    val openNote: (Long) -> Unit,
    val openAi: () -> Unit,
    val openTopic: (Long) -> Unit,
    val openRoadmap: (Long) -> Unit
)

/** Nila's tab: the Captain's Cabin, or the plain list of cards for whoever chose that. */
@Composable
fun CabinScreen(stage: CabinStage, orders: CabinOrders) {
    val deck: DeckViewModel = viewModel(factory = DeckViewModel.Factory)
    if (LocalSceneSettings.current.style == SceneStyle.LIST) {
        NilaScreen(orders.openThread, orders.openNotes, orders.openNote, orders.openAi,
            onLibrary = { orders.go(Heading.LIBRARY) },
            onOpenCabin = { deck.setScene { it.copy(style = SceneStyle.SCENE) } })
    } else CaptainsCabin(stage, orders, deck)
}

@Composable
private fun CaptainsCabin(
    stage: CabinStage, orders: CabinOrders, deck: DeckViewModel,
    nila: NilaViewModel = viewModel(factory = NilaViewModel.Factory),
    voyage: VoyageViewModel = viewModel(factory = VoyageViewModel.Factory)
) {
    LifecycleResumeEffect(stage) {
        nila.refresh()
        onPauseOrDispose { }
    }
    val today by nila.today.collectAsStateWithLifecycle()
    val loaded by nila.loaded.collectAsStateWithLifecycle()
    val roadmaps by voyage.roadmaps.collectAsStateWithLifecycle()
    val topics by voyage.dueTopics.collectAsStateWithLifecycle()
    val mood = moodOf(today?.verdict)
    val notes by nila.notes.collectAsStateWithLifecycle()
    val course = remember(roadmaps, topics) { DeckNews(roadmaps = roadmaps, topics = topics) }
    WriteCabin(stage, today, loaded, course)

    val motion = !reducedMotion()
    val panel = stage.focus != null || stage.settings
    val live = stage.show == CabinStage.Show.LIVE
    BackHandler(enabled = !stage.quiet || stage.astray) { stage.home() }

    var origin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned {
        origin = it.positionInRoot()
        if (stage.height > 0) stage.pageEnds((origin.y + it.size.height) / stage.height)
    }) {
        val pageHeight = constraints.maxHeight
        val lying = maxWidth > maxHeight
        val wide = lying && maxWidth >= 560.dp
        Box(Modifier.fillMaxSize().cabinInput(stage)) {
            if (stage.quiet && (live || stage.show == CabinStage.Show.PICTURE)) {
                CabinTargets(stage, origin, orders, mood, notes, lying)
            }
        }
        when {
            stage.arriving -> TextButton(
                onClick = stage::skipEntrance,
                modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).background(ShipColors.Navy.copy(.85f), CircleShape)
            ) { Text("Skip entrance", color = ShipColors.Cream) }
            panel || stage.show == CabinStage.Show.CLOSED -> Unit
            else -> {
                Row(Modifier.align(Alignment.TopEnd).padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (stage.astray) BrassKnob(Icons.Rounded.MyLocation, "Face the desk again", stage::home, size = 48.dp)
                    BrassKnob(Icons.Rounded.Settings, "Cabin settings", stage::openSettings, size = 48.dp)
                }
                if (stage.newcomer && live && motion && !stage.astray) {
                    LaunchedEffect(stage) { delay(6500); stage.greeted() }
                    Box(Modifier.align(Alignment.TopCenter).padding(top = maxOf(64.dp, maxHeight * .12f)).heightIn(min = 48.dp)
                        .clickable(role = Role.Button) { stage.greeted() }, contentAlignment = Alignment.Center) { SceneTag("Tap objects  ·  Drag to look around") }
                }
            }
        }
        if (panel) {
            val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
            val area = if (wide) Modifier.align(Alignment.CenterEnd).fillMaxHeight().width((maxWidth * .5f).coerceAtMost(460.dp))
                else Modifier.align(Alignment.BottomCenter).fillMaxWidth().imePadding().fillMaxHeight(if (typing) 1f else if (stage.settings) .87f else PANEL)
            Box((if (wide) area.imePadding() else area).padding(8.dp), contentAlignment = if (wide) Alignment.CenterEnd else Alignment.BottomCenter) {
                key(stage.focus, stage.settings) {
                    // The lid, the cover or the drawer opens first; then its contents can be read.
                    val seen = remember { Animatable(if (motion && live) 0f else 1f) }
                    LaunchedEffect(Unit) {
                        if (seen.value < 1f) { delay(when (stage.focus) { CabinObject.CHEST, CabinObject.JOURNAL -> 560L; null -> 0L; else -> 260L }); seen.animateTo(1f, tween(300, easing = FastOutSlowInEasing)) }
                    }
                    CabinPanel(
                        stage, orders, deck, nila,
                        Modifier.widthIn(max = 540.dp).graphicsLayer { alpha = seen.value; translationY = (1f - seen.value) * 36.dp.toPx() }.onGloballyPositioned {
                            if (stage.height > 0 && stage.width > 0 && !typing) {
                                val at = it.positionInRoot()
                                stage.leaveFree(if (wide) (origin.y + pageHeight) / stage.height else at.y / stage.height, if (wide) at.x / stage.width else 1f)
                            }
                        }
                    )
                }
            }
        }
    }
}

/** The dark beams under the ceiling need light signs in the status bar, whatever the app's theme. */
@Composable
internal fun LightStatusIcons() {
    val view = LocalView.current
    val day by rememberUpdatedState(MaterialTheme.colorScheme.background.luminance() > .5f)
    val bars = remember(view) { (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) } }
    // After the theme has set its own signs, which it does again whenever it changes.
    LaunchedEffect(bars, day) { bars?.isAppearanceLightStatusBars = false }
    DisposableEffect(bars) { onDispose { bars?.isAppearanceLightStatusBars = day } }
}

/** Share of the page that a parchment covers on a phone held upright. */
private const val PANEL = .56f

@Composable
private fun BoxScope.CabinTargets(
    stage: CabinStage, origin: Offset, orders: CabinOrders, mood: NilaMood,
    notes: List<CaptainNoteEntity>, wide: Boolean
) {
    val names = LocalSceneSettings.current.names
    fun open(item: CabinObject) {
        stage.greeted()
        when (item) {
            CabinObject.DESK -> orders.talk()
            CabinObject.BOOKSHELF -> orders.go(Heading.LIBRARY)
            else -> stage.visit(item)
        }
    }
    val labels = listOf(
        CabinObject.BOOKSHELF to "Library", CabinObject.JOURNAL to "Journal",
        CabinObject.CHEST to "Berries", CabinObject.DESK to "Nila"
    )
    if (wide) Row(Modifier.align(Alignment.BottomCenter).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for ((item, name) in labels) TagAction(name, item.title) { open(item) }
    }
    for ((item, name) in labels) key(item) {
        val said = when (item) {
            CabinObject.DESK -> "Talk with Nila"
            CabinObject.JOURNAL -> "Captain's journal, today and past days"
            CabinObject.BOOKSHELF -> "Bookshelf, search ${notes.size} notes, lessons and research"
            else -> "Berry chest, earn and spend berries"
        }
        val size = when {
            wide -> 48.dp
            item == CabinObject.CHEST -> 86.dp
            item == CabinObject.DESK -> 78.dp
            else -> 68.dp
        }
        SceneAnchor({ stage.view }, origin, { stage.point(item.bounds) }) {
            Box(if (wide) Modifier.clearAndSetSemantics { } else Modifier, contentAlignment = Alignment.Center) {
                if (item == CabinObject.DESK) {
                    NilaMoon(
                        if (mood == NilaMood.SLEEPY) NilaMood.CONTENT else mood,
                        Modifier.size(size).offset(y = if (wide) (-6).dp else (-24).dp).clearAndSetSemantics { }
                    )
                }
                SceneHotspot(item, said, if (names && !wide) name else null, size,
                    if (wide) size else when (item) {
                        CabinObject.BOOKSHELF -> 118.dp
                        CabinObject.DESK -> 96.dp
                        CabinObject.JOURNAL -> 52.dp
                        else -> size
                    }, { on -> if (on) stage.mark(item) else stage.unmark(item) }) { open(item) }
            }
        }
    }
}

private fun Modifier.cabinInput(stage: CabinStage) = this
    .pointerInput(stage) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            stage.touch(true)
            try {
                do { val event = awaitPointerEvent(PointerEventPass.Initial) } while (event.changes.any { it.pressed })
            } finally {
                stage.touch(false)
                stage.release()
            }
        }
    }
    .pointerInput(stage) {
        detectTransformGestures { _, pan, zoom, _ ->
            if (!stage.settings) {
                if (zoom != 1f) stage.pinch(zoom)
                stage.drag(pan.x, pan.y)
            }
        }
    }
    .pointerInput(stage) {
        awaitPointerEventScope {
            while (true) {
                val event = awaitPointerEvent()
                val p = event.changes.firstOrNull() ?: continue
                if (event.type == PointerEventType.Exit) stage.pointer(0f, 0f)
                if (event.type == PointerEventType.Move && !p.pressed && size.width > 0 && size.height > 0)
                    stage.pointer(2 * p.position.x / size.width - 1f, 2 * p.position.y / size.height - 1f)
            }
        }
    }

internal val CABIN_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)

/** What the left page of the journal says; a line without a record is left out rather than guessed. */
internal fun JudgedDay.lines(): List<LogLine> = buildList {
    day.sleptMinutes?.let { add(LogLine("Slept", NilaRules.duration(it))) }
    day.screenMinutes?.let { add(LogLine("Screen time", NilaRules.duration(it))) }
    day.unlocks?.let { add(LogLine("Unlocks", it.toString())) }
    add(LogLine("Water", "${day.waterMl} / ${day.waterGoalMl} ml"))
    day.calories?.let { add(LogLine("Food", "$it kcal")) }
    day.steps?.let { add(LogLine("Steps", it.toString())) }
    if (day.topicsDone > 0) add(LogLine("Topics done", day.topicsDone.toString()))
    add(LogLine("Berries", day.berries.toString()))
}

/** Writes the day into the journal and today's course on the map, away from the main thread. */
@Composable
private fun WriteCabin(stage: CabinStage, today: JudgedDay?, loaded: Boolean, course: DeckNews) {
    if (stage.show == CabinStage.Show.PICTURE) return
    val app = LocalContext.current.applicationContext
    val ink = remember(app) { DeckInk(app) }
    LaunchedEffect(today, loaded) {
        if (loaded) stage.write(Ink.JOURNAL, withContext(Dispatchers.Default) {
            ink.journal((today?.day?.logicalDate ?: LocalDate.now()).format(CABIN_DAY), today?.lines().orEmpty(), "Nila", today?.verdict?.headline ?: NO_VERDICT, today?.verdict?.nextStep.orEmpty())
        })
    }
    LaunchedEffect(course) {
        val (over, title) = course.chartTitle()
        stage.write(Ink.CHART, withContext(Dispatchers.Default) { ink.chart(over, title, course.isles.map { it.subject }) })
    }
}
