package com.yearzero.app.feature.deck.captain

import androidx.compose.runtime.Immutable
import com.yearzero.app.core.time.Times
import com.yearzero.app.core.ui.scene.SceneSettings
import com.yearzero.app.core.ui.theme.ThemeMode
import com.yearzero.app.feature.daycycle.data.DayCycleEntity
import com.yearzero.app.feature.daycycle.data.sleptMillis
import com.yearzero.app.feature.hydration.HydrationStatus
import com.yearzero.app.feature.learning.data.LearningRoadmapEntity
import com.yearzero.app.feature.learning.data.RoadmapStatus
import com.yearzero.app.feature.learning.data.RoadmapTopicEntity
import com.yearzero.app.feature.nila.Verdict
import com.yearzero.app.feature.screenguard.ScreenSummary
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Everything the ship shows. It all comes from the app's own records; the deck keeps none itself. */
@Immutable
data class DeckNews(
    val loading: Boolean = false,
    val cycle: DayCycleEntity? = null,
    val water: HydrationStatus = HydrationStatus(null, 0, 2000, 0),
    val streak: Int = 0,
    /** Null while Usage access is not granted. */
    val screen: ScreenSummary? = null,
    /** How many of the app's systems lack a permission. */
    val missing: Int = 0,
    val topics: List<RoadmapTopicEntity> = emptyList(),
    val cards: Int = 0,
    val roadmaps: List<LearningRoadmapEntity> = emptyList(),
    val bounty: Int = 0,
    val verdict: Verdict? = null
) {
    /** The courses under way; they are the islands on the chart and on the horizon. */
    val isles: List<LearningRoadmapEntity> = roadmaps.filter { it.status == RoadmapStatus.ACTIVE || it.status == RoadmapStatus.BUILDING }.sortedBy { it.id }
}

/** What the deck can have done. Each order is something the app could do before there was a ship. */
class DeckOrders(
    val go: (Heading) -> Unit,
    val openTopic: (Long) -> Unit,
    val openRoadmap: (Long) -> Unit,
    val drink: (Int) -> Unit,
    val wakeUp: () -> Unit,
    val theme: (ThemeMode) -> Unit,
    val motion: (Boolean) -> Unit,
    val sound: (Boolean) -> Unit,
    val scene: ((SceneSettings) -> SceneSettings) -> Unit
)

private val DAY_SHORT = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val DAY_LONG = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)

/** The lower line of the name board. */
fun DeckNews.boardLine(today: LocalDate): String {
    val day = (cycle?.logicalDate ?: today).format(DAY_SHORT)
    return if (cycle == null) "$day · waiting for morning activity" else "$day · awake since ${Times.formatTime(cycle.wakeAtMillis)}"
}

fun DeckNews.logHeading(today: LocalDate): String = (cycle?.logicalDate ?: today).format(DAY_LONG)

/** The left page of the journal. */
fun DeckNews.log(): List<LogLine> = buildList {
    add(LogLine("Awake since", cycle?.let { Times.formatTime(it.wakeAtMillis) } ?: "—"))
    add(LogLine("Last sleep", cycle?.sleptMillis()?.let { Times.formatDuration(it) } ?: "—"))
    add(LogLine("Water", "${water.consumedMl} / ${water.goalMl} ml"))
    if (screen != null) {
        add(LogLine("Unlocks", screen.unlocks.toString()))
        add(LogLine("Screen time", Times.formatDuration(screen.screenOnMillis)))
    }
    add(LogLine("Days clean", streak.toString()))
    add(LogLine("Bounty", "$bounty berries"))
}

const val NO_VERDICT = "Start your day to receive your first verdict."

fun HydrationStatus.pace(): String = when {
    goalReached -> "Goal reached!"
    behindMl > 0 -> "$behindMl ml behind pace"
    else -> "On pace"
}

/** Far enough behind that the lantern turns blue; a sip or two is not worth a signal. */
val HydrationStatus.thirsty: Boolean get() = !goalReached && behindMl >= 200

/** Litres for the tag on the cask: "0.75 l". */
fun litres(ml: Int): String = String.format(Locale.ENGLISH, if (ml % 100 == 0) "%.1f l" else "%.2f l", ml / 1000f)

fun permissions(missing: Int): String = if (missing == 1) "1 system needs permission" else "$missing systems need permission"

/** "Day 4 of 30", counted by the calendar. */
fun LearningRoadmapEntity.dayLine(today: LocalDate): String {
    val day = ChronoUnit.DAYS.between(startDate, today).toInt() + 1
    return when {
        status == RoadmapStatus.BUILDING -> "being charted"
        day < 1 -> "starts ${startDate.format(DAY_SHORT)}"
        day > days -> "$days days, still open"
        else -> "day $day of $days"
    }
}

/** What stands in the chart's title box: a small line, and today's topic under it. */
fun DeckNews.chartTitle(): Pair<String, String> {
    val topic = topics.firstOrNull()
    return when {
        topic != null -> (if (topics.size > 1) "${topics.size} topics waiting" else "Today's topic") to "Day ${topic.dayNumber}: ${topic.title}"
        isles.isEmpty() -> "No course set" to "Plan your first voyage"
        else -> "On course" to "Nothing is due today"
    }
}
