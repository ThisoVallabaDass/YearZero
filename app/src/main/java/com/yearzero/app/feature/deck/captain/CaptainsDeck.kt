package com.yearzero.app.feature.deck.captain

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.yearzero.app.core.ui.cabin.*
import com.yearzero.app.core.ui.motion.LocalVoyageEffects
import com.yearzero.app.core.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.atan2

/** The ship stays below Navigation Compose. All interactive controls live on its Deck destination. */
@Composable
fun CaptainsDeck(stage: DeckStage, news: DeckNews, orders: DeckOrders, mode: ThemeMode) {
    val today = news.cycle?.logicalDate ?: LocalDate.now()
    WriteShip(stage, news, today)
    val panel = stage.focus != null || stage.settings
    val motion = !reducedMotion()
    BackHandler(enabled = !stage.leaving && (!stage.quiet || stage.astray)) {
        stage.home()
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(Modifier.fillMaxSize().onGloballyPositioned {
        origin = it.positionInRoot()
        if (stage.height > 0) stage.pageEnds((origin.y + it.size.height) / stage.height)
    }) {
        val pageHeight = constraints.maxHeight
        val wide = maxWidth > maxHeight && maxWidth >= 560.dp
        val scene = stage.show == DeckStage.Show.LIVE
        if (!scene && !wide && stage.show == DeckStage.Show.PICTURE) {
            StillBoard(stage, origin)
        }
        Box(Modifier.fillMaxSize().deckInput(stage, origin, wide)) {
            when {
                stage.arriving -> TextButton(
                    onClick = stage::skipEntrance,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(12.dp).background(ShipColors.Navy.copy(.85f), CircleShape)
                ) { Text("Skip entrance", color = ShipColors.Cream) }
                stage.leaving -> Unit
                panel -> {
                    if (stage.focus == DeckObject.WHEEL) WheelSpokes(stage, origin, wide)
                }
                else -> {
                    DeckTargets(stage, origin, news, orders, wide) { item ->
                        when (item) {
                            DeckObject.CHART -> orders.go(Heading.MAP)
                            DeckObject.TELESCOPE -> orders.go(Heading.SEARCH)
                            else -> stage.visit(item)
                        }
                    }
                }
            }
        }
        if (panel && !stage.leaving) {
            val area = if (wide) Modifier.align(Alignment.CenterEnd).fillMaxHeight().width((maxWidth * .5f).coerceAtMost(440.dp))
                else Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(
                    when {
                        stage.settings -> .87f
                        stage.focus == DeckObject.WHEEL -> .40f
                        else -> .53f
                    }
                )
            Box(area.padding(8.dp), contentAlignment = if (wide) Alignment.CenterEnd else Alignment.BottomCenter) {
                key(stage.focus, stage.settings) {
                    DeckPanel(stage, news, orders, mode, today, Modifier.widthIn(max = 540.dp)
                        .onGloballyPositioned {
                            if (stage.height > 0 && stage.width > 0) {
                                val at = it.positionInRoot()
                                stage.leaveFree(if (wide) (origin.y + pageHeight) / stage.height else at.y / stage.height,
                                    if (wide) at.x / stage.width else 1f)
                            }
                        })
                }
            }
        } else if (stage.quiet) {
            if (stage.astray) {
                BrassKnob(Icons.Rounded.MyLocation, "Return to helm", { stage.home() },
                    Modifier.align(Alignment.TopStart).padding(8.dp), 48.dp)
            }
            if (stage.newcomer && scene && motion && !stage.astray) {
                LaunchedEffect(stage) {
                    delay(6500)
                    stage.greeted()
                }
                Box(Modifier.align(Alignment.TopCenter).padding(top = maxHeight * .31f)
                    .heightIn(min = 48.dp).clickable(role = Role.Button) { stage.greeted() }, contentAlignment = Alignment.Center) {
                    SceneTag("Tap objects  ·  Drag to look around")
                }
            }
        }
    }
}

private fun Modifier.deckInput(stage: DeckStage, origin: Offset, wide: Boolean) = this
    .pointerInput(stage) {
        awaitEachGesture {
            awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            stage.touch(true)
            try {
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                } while (event.changes.any { it.pressed })
            } finally {
                stage.touch(false)
                stage.release(0f)
                stage.letGoOfWheel()
            }
        }
    }
    .pointerInput(stage, origin, wide) {
        detectTransformGestures { center, pan, zoom, _ ->
            when {
                stage.settings || stage.leaving -> Unit
                stage.focus == DeckObject.WHEEL -> {
                    val hub = if (stage.show == DeckStage.Show.PICTURE) stage.stillHub(wide)
                        else stage.point(0f, 1.1f, -3.35f) ?: return@detectTransformGestures
                    val v = center + origin - hub
                    if (v.getDistance() > 20.dp.toPx()) {
                        val w = v + pan
                        stage.turnWheel(atan2(v.x * w.y - v.y * w.x, v.x * w.x + v.y * w.y) * 57.29578f)
                    }
                }
                else -> {
                    if (zoom != 1f) stage.pinch(zoom)
                    stage.drag(pan.x, pan.y)
                }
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

/** Repaint only the surface whose information changed. Bitmap generation stays off the UI thread. */
@Composable
private fun WriteShip(stage: DeckStage, news: DeckNews, today: LocalDate) {
    val app = LocalContext.current.applicationContext
    val ink = remember(app) { DeckInk(app) }
    val sound = LocalVoyageEffects.current.sound
    val painted = stage.show == DeckStage.Show.PICTURE
    LaunchedEffect(news.missing, news.water) {
        stage.fillCask(news.water.progress)
        stage.setLanterns(news.missing > 0, news.water.thirsty)
    }
    if (news.loading) return
    suspend fun write(surface: Ink, create: () -> Bitmap) {
        stage.write(surface, withContext(Dispatchers.Default) { create() })
    }
    LaunchedEffect(news.cycle, today) {
        write(Ink.BOARD) { ink.board("Captain’s Deck", news.boardLine(today)) }
    }
    if (painted) return
    LaunchedEffect(sound) { write(Ink.STUDS) { ink.studs(sound) } }
    LaunchedEffect(today, news.cycle, news.water.consumedMl, news.water.goalMl, news.screen, news.streak, news.bounty, news.verdict) {
        write(Ink.JOURNAL) {
            ink.journal(news.logHeading(today), news.log(), "Nila", news.verdict?.headline ?: NO_VERDICT,
                news.verdict?.nextStep.orEmpty())
        }
    }
    LaunchedEffect(news.topics, news.isles) {
        val (over, title) = news.chartTitle()
        write(Ink.CHART) { ink.chart(over, title, news.isles.map { it.subject }) }
    }
}
