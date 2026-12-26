package com.yearzero.app.feature.navigation

import android.app.ActivityManager
import android.content.Context
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yearzero.app.core.ui.cabin.*
import com.yearzero.app.core.ui.motion.*
import com.yearzero.app.core.ui.scene.*
import com.yearzero.app.feature.deck.captain.*
import com.yearzero.app.feature.learning.data.LearningRoadmapEntity
import com.yearzero.app.feature.learning.data.RoadmapStatus
import com.yearzero.app.feature.learning.data.RoadmapTopicEntity
import com.yearzero.app.ui.voyage.NewRoadmapDialog
import com.yearzero.app.ui.voyage.VoyageViewModel
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.*

/** The map: one course laid out over the islands, with the ship where you really are. */
@Composable
fun NavigationRoom(back: () -> Unit, openTopic: (Long) -> Unit, vm: VoyageViewModel = viewModel(factory = VoyageViewModel.Factory)) {
    val roadmaps by vm.roadmaps.collectAsStateWithLifecycle()
    val courses = remember(roadmaps) { roadmaps.charted() }
    var picked by rememberSaveable { mutableLongStateOf(0L) }
    val course = courses.firstOrNull { it.id == picked } ?: courses.firstOrNull()
    val topics by remember(course?.id) { vm.topics(course?.id ?: 0L) }.collectAsStateWithLifecycle(emptyList())
    CourseMap(courses, course, topics, back, openTopic, pick = { picked = it }, create = vm::create)
}

@Composable
internal fun CourseMap(
    courses: List<LearningRoadmapEntity>, course: LearningRoadmapEntity?, topics: List<RoadmapTopicEntity>,
    back: () -> Unit, openTopic: (Long) -> Unit, pick: (Long) -> Unit, create: (String, String, LocalDate, Int) -> Unit
) {
    val context = LocalContext.current
    val effects = LocalVoyageEffects.current
    val settings = LocalSceneSettings.current
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val active = lifecycle == Lifecycle.State.RESUMED
    val sound = remember { HarborSound(context) }
    DisposableEffect(active, effects.sound, settings.volume) {
        sound.setVolume(if (active && effects.sound) settings.volume else 0f)
        onDispose { sound.setVolume(0f) }
    }
    val capable = remember { SceneSurface.supported(context) && !(context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice }
    var failed by remember { mutableStateOf(false) }
    val simple = reducedMotion() || !capable || failed || settings.style != SceneStyle.SCENE
    val light = pictureLight(shipHour(settings.sky))

    val legs = remember(topics) { legs(topics) }
    val here = legs.here()
    var chosen by rememberSaveable(course?.id) { mutableIntStateOf(-1) }
    val open = if (chosen in legs.indices) chosen else here
    var planning by rememberSaveable { mutableStateOf(false) }

    // The ship sails to where you are: from the last island when a leg has just been finished, else from the middle.
    val target = legs.getOrNull(here)?.isle?.harbor ?: Offset.Zero
    var from by remember { mutableStateOf(Offset.Zero) }
    var to by remember { mutableStateOf(Offset.Zero) }
    val travel = remember { Animatable(1f) }
    LaunchedEffect(target, simple) {
        if (target != to) { from = from + (to - from) * travel.value; to = target; travel.snapTo(if (simple) 1f else 0f) }
        travel.animateTo(1f, tween(1700, easing = FastOutSlowInEasing))
    }
    val ship = from + (to - from) * travel.value

    var angle by remember { mutableFloatStateOf(0f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var zoom by remember { mutableFloatStateOf(1f) }
    val turn by animateFloatAsState(angle, if (simple) snap() else tween(240), label = "bearing")
    val magnify by animateFloatAsState(zoom, if (simple) snap() else tween(300), label = "zoom")
    val offset by animateOffsetAsState(pan, if (simple) snap() else tween(300), label = "pan")
    val moved = angle != 0f || pan != Offset.Zero || zoom != 1f

    BoxWithConstraints(Modifier.fillMaxSize().background(navy)) {
        val density = LocalDensity.current
        val w = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val h = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val wide = maxWidth > maxHeight && maxWidth >= 490.dp
        val tight = maxHeight < 500.dp
        val radius = if (wide) min(w * .30f, h * .50f) else min(w * .456f, h * .30f)
        val origin = if (wide) Offset(.32f, .51f) else Offset(.50f, if (tight) .36f else .40f)
        val camera = ChartFrame(
            origin + Offset(offset.x * radius / w, offset.y * radius / h), radius / w * magnify, turn, ship,
            if (from == to || travel.value >= 1f) 0f else atan2(to.y - from.y, to.x - from.x) * .34f,
            leg = if (legs.isEmpty()) -1 else open
        )
        val clock = remember { mutableFloatStateOf(0f) }
        if (!simple) key(light) { ChartSurface(context, light, camera, active, clock) { failed = true } }
        else Still("home_$light", 0, "cabin")
        Canvas(Modifier.fillMaxSize().pointerInput(w, h, simple) {
            detectTransformGestures { _, delta, scale, rotation ->
                angle += rotation * PI.toFloat() / 180f
                if (scale == 1f && rotation == 0f && abs(delta.x) > abs(delta.y) * 2f && zoom <= 1f) angle += delta.x / radius
                else {
                    val p = pan + delta / radius
                    pan = Offset(p.x.coerceIn(-1.25f, 1.25f), p.y.coerceIn(-1.25f, 1.25f))
                }
                zoom = (zoom * scale).coerceIn(.74f, 2.4f)
            }
        }) { drawRoom(camera.copy(time = if (simple) 0f else clock.floatValue), simple, wide, legs.map { it.isle.harbor }, here) }

        legs.forEachIndexed { i, leg ->
            val p = camera.project(leg.isle.point, w, h)
            if (p.x in 0f..w && p.y in 0f..h) {
                val half = with(density) { 42.dp.toPx() }
                val top = p.y - with(density) { 24.dp.toPx() }
                Box(
                    Modifier.offset { IntOffset((p.x - half).roundToInt(), top.roundToInt()) }.size(84.dp, 61.dp)
                        .semantics(mergeDescendants = true) {
                            contentDescription = "${leg.days}, ${leg.learned} of ${leg.topics.size} done" + if (i == here) ", you are here" else ""
                            selected = i == open
                        }
                        .clickable(role = Role.Button) { chosen = i; sound.play(DeckSound.PAPER) },
                    contentAlignment = Alignment.BottomCenter
                ) { IsleTag(leg, i == open, i == here) }
            }
        }

        Row(Modifier.align(Alignment.TopStart).fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            BrassKnob(Icons.AutoMirrored.Filled.ArrowBack, "Back", back, size = 48.dp)
            Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.background(navy.copy(.82f), RoundedCornerShape(16.dp)).padding(14.dp, 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(course?.title ?: "Map", color = paper, style = EngravedTitle.copy(fontSize = 17.sp, lineHeight = 21.sp),
                        maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                    if (topics.isNotEmpty()) Text(progressLine(topics, LocalDate.now()), color = gold, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (moved) BrassKnob(Icons.Rounded.MyLocation, "Straighten the map", { angle = 0f; pan = Offset.Zero; zoom = 1f }, size = 48.dp)
            else Spacer(Modifier.size(48.dp))
        }

        val area = if (wide) Modifier.align(Alignment.CenterEnd).width(maxWidth * .40f).fillMaxHeight()
            else Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(maxHeight * if (tight) .40f else .36f)
        Column(area.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom)) {
            if (courses.size > 1) Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (c in courses) CourseTab(c.subject, c.id == course?.id) { pick(c.id) }
            }
            val leg = legs.getOrNull(open)
            when {
                leg != null -> LegCard(leg, openTopic, Modifier.weight(1f))
                course?.status == RoadmapStatus.BUILDING -> Notice("Charting “${course.subject}”", course.note.ifEmpty { "The islands appear once the days are planned." }) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(top = 10.dp), color = rust, trackColor = gold.copy(.4f))
                }
                course == null -> Notice("No course yet", "Choose something to learn. Its days spread over these islands, and your ship moves on as you finish them.") {
                    BrassButton("Plan a course", { planning = true }, Modifier.fillMaxWidth().padding(top = 12.dp))
                }
            }
        }
    }
    if (planning) NewRoadmapDialog(onCreate = { subject, level, start, days -> create(subject, level, start, days); planning = false }, onDismiss = { planning = false })
}

private val rust = Color(0xff8a3b22)
private val SHORT_DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

@Composable
private fun IsleTag(leg: Leg, open: Boolean, here: Boolean) {
    val shape = RoundedCornerShape(12.dp)
    val ink = if (open) navy else paper
    Row(
        Modifier.background(if (open) gold else navy.copy(.93f), shape).border(if (here) 2.dp else 1.dp, if (here) Color.White else gold, shape).padding(8.dp, 3.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leg.done) Icon(Icons.Filled.Check, null, Modifier.size(14.dp).padding(end = 2.dp), tint = ink)
        Text(leg.days, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, color = ink)
    }
}

@Composable
private fun CourseTab(name: String, on: Boolean, click: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Text(
        name,
        Modifier.clip(shape).background(if (on) gold else navy.copy(.85f)).border(1.dp, gold, shape)
            .selectable(on, click).heightIn(min = 40.dp).wrapContentHeight().padding(14.dp, 8.dp).widthIn(max = 190.dp),
        color = if (on) navy else paper, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis
    )
}

private fun Modifier.selectable(on: Boolean, click: () -> Unit) = semantics { selected = on }.clickable(role = Role.Tab, onClick = click)

@Composable
private fun Notice(title: String, text: String, below: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().widthIn(max = 520.dp).background(paper, RoundedCornerShape(18.dp)).padding(18.dp, 14.dp)) {
        Text(title, color = navy, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 19.sp)
        Text(text, Modifier.padding(top = 4.dp), color = navy, style = MaterialTheme.typography.bodyMedium)
        below()
    }
}

/** The days of one island. Tapping a day opens its lesson. */
@Composable
private fun LegCard(leg: Leg, openTopic: (Long) -> Unit, modifier: Modifier) {
    val today = LocalDate.now()
    val next = leg.topics.firstOrNull { it.completedAtMillis == null }
    val list = rememberLazyListState()
    LaunchedEffect(leg.isle) { list.scrollToItem(leg.topics.indexOf(next).coerceAtLeast(0)) }
    Column(modifier.fillMaxWidth().widthIn(max = 520.dp).background(paper, RoundedCornerShape(18.dp)).padding(top = 12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(leg.days, Modifier.weight(1f).semantics { heading() }, color = navy, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            Text("${leg.learned} / ${leg.topics.size}", color = rust, style = MaterialTheme.typography.titleMedium)
        }
        LazyColumn(Modifier.fillMaxWidth(), list, contentPadding = PaddingValues(bottom = 10.dp)) {
            items(leg.topics, key = { it.id }) { t ->
                val done = t.completedAtMillis != null
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Open lesson") { openTopic(t.id) }.padding(18.dp, 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        Modifier.size(32.dp).background(if (done) Color(0xff2d7a54) else if (t == next) rust else navy.copy(.12f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (done) Icon(Icons.Filled.Check, "Done", Modifier.size(18.dp), tint = Color.White)
                        else Text("${t.dayNumber}", color = if (t == next) Color.White else navy, style = MaterialTheme.typography.labelLarge)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(t.title, color = navy, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            when {
                                done -> t.bestScorePercent?.let { "Done · $it%" } ?: "Done"
                                t.scheduledDate == today -> "Today"
                                t.scheduledDate < today -> "Waiting since ${t.scheduledDate.format(SHORT_DAY)}"
                                else -> t.scheduledDate.format(SHORT_DAY)
                            }, color = if (!done && t.scheduledDate <= today) rust else navy.copy(.72f), style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChartSurface(context: Context, light: String, camera: ChartFrame, active: Boolean, clock: MutableFloatState, fail: () -> Unit) {
    val renderer = remember { ChartRenderer(context.assets, light, fail) }
    val surface = remember { SceneSurface(context, renderer).apply { resolution(.80f) } }
    AndroidView({ surface }, Modifier.fillMaxSize(), onRelease = { it.run(false) })
    val frame by rememberUpdatedState(camera)
    DisposableEffect(active) {
        surface.run(active)
        onDispose { surface.run(false) }
    }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            clock.floatValue += ((now - last) * 1e-9f).coerceAtMost(.08f)
            last = now
            renderer.frame = frame.copy(time = clock.floatValue)
            surface.requestRender()
            delay(24)
        }
    }
}
