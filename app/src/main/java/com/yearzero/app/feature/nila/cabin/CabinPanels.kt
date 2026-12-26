package com.yearzero.app.feature.nila.cabin

import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yearzero.app.core.ui.cabin.LeatherBookmarks
import com.yearzero.app.core.ui.cabin.ParchmentPanel
import com.yearzero.app.core.ui.cabin.RopeButton
import com.yearzero.app.feature.deck.DeckViewModel
import com.yearzero.app.feature.deck.captain.DeckOrders
import com.yearzero.app.feature.deck.captain.DeckPreferences
import com.yearzero.app.feature.deck.captain.reducedMotion
import com.yearzero.app.ui.nila.NilaViewModel
import com.yearzero.app.ui.nila.PastDaysList
import java.time.LocalDate

/** What lies on the parchment beside the object we have stepped up to. */
@Composable
internal fun CabinPanel(
    stage: CabinStage, orders: CabinOrders, deck: DeckViewModel, nila: NilaViewModel, modifier: Modifier
) {
    val item = stage.focus
    val today by nila.today.collectAsStateWithLifecycle()
    val date = today?.day?.logicalDate ?: LocalDate.now()
    val over = if (item == CabinObject.JOURNAL) date.format(CABIN_DAY) else null
    ParchmentPanel(item?.title ?: "Cabin settings", stage::home, "Close and return to the cabin", modifier, over = over) {
        when (item) {
            null -> Sheet { Settings(stage, orders, deck) }
            CabinObject.JOURNAL -> Journal(stage, nila, date)
            CabinObject.CHEST -> BerryChest(nila)
            else -> Unit
        }
    }
}

@Composable
private fun Sheet(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        content()
        Spacer(Modifier.height(2.dp))
    }

@Composable
private fun Settings(stage: CabinStage, orders: CabinOrders, deck: DeckViewModel) {
    val mode by deck.themeMode.collectAsStateWithLifecycle()
    stage.trouble?.let {
        Text("Showing the still cabin. $it", style = MaterialTheme.typography.bodySmall)
        RopeButton("Retry 3D", stage::retry, Modifier.fillMaxWidth())
    }
    val shared = remember(orders, deck) {
        DeckOrders(orders.go, orders.openTopic, orders.openRoadmap, {}, {}, deck::setThemeMode, deck::setVoyageMotion, deck::setVoyageSound, deck::setScene)
    }
    RopeButton("Nila AI settings", orders.openAi, Modifier.fillMaxWidth())
    DeckPreferences(shared, mode, "Cabin and deck view")
}

/** The open journal. A page swings in on the spine as its leaf turns over on the desk. */
@Composable
private fun Journal(stage: CabinStage, nila: NilaViewModel, date: LocalDate) {
    val motion = !reducedMotion()
    val today by nila.today.collectAsStateWithLifecycle()
    val loaded by nila.loaded.collectAsStateWithLifecycle()
    val past by nila.past.collectAsStateWithLifecycle()
    val page = stage.page
    val turn = remember { Animatable(0f) }
    var shown by remember { mutableStateOf(page) }
    LaunchedEffect(page) {
        if (page == shown) return@LaunchedEffect
        val onward = page > shown
        if (motion) turn.animateTo(if (onward) -88f else 70f, tween(180))
        shown = page
        if (motion) { turn.snapTo(if (onward) 70f else -88f); turn.animateTo(0f, tween(260, easing = FastOutSlowInEasing)) } else turn.snapTo(0f)
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LeatherBookmarks(JournalPage.entries.map { it to it.title }, page, stage::turnTo)
        Column(
            Modifier.fillMaxWidth().graphicsLayer { transformOrigin = TransformOrigin(0f, .5f); rotationY = turn.value; cameraDistance = 14f * density }
                .verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (shown) {
                JournalPage.TODAY -> {
                    val day = today
                    if (day != null) JournalToday(day)
                    else Text(if (loaded) "Your day starts by itself when you pick up the phone in the morning." else "Opening today’s page…")
                }
                JournalPage.PAST -> if (past.isEmpty()) Text("No finished days yet. Each one is written here when the next begins.") else PastDaysList(past, date)
            }
        }
    }
}

