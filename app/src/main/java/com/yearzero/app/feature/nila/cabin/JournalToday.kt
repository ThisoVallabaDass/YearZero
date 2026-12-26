package com.yearzero.app.feature.nila.cabin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yearzero.app.core.ui.cabin.Engraving
import com.yearzero.app.feature.nila.NilaRules
import com.yearzero.app.feature.nila.data.DailyLifeSummaryEntity
import com.yearzero.app.ui.nila.JudgedDay
import com.yearzero.app.ui.nila.NilaAvatar
import com.yearzero.app.ui.nila.VerdictList
import com.yearzero.app.ui.nila.moodOf

internal enum class Measure { SLEEP, WATER, STEPS, TRAINING, FOOD, LESSONS, SCREEN, UNLOCKS }

/** One thing measured today. [filled] is how much of its goal is reached, or null where there is no goal. */
internal data class Reading(val measure: Measure, val name: String, val value: String, val filled: Float? = null)

/** Today in the journal: first what has a goal, then what is only counted. What was not measured is left out. */
internal fun readings(day: DailyLifeSummaryEntity): List<Reading> = buildList {
    fun part(value: Int, goal: Int) = if (goal <= 0) null else (value.toFloat() / goal).coerceIn(0f, 1f)
    day.sleptMinutes?.let { add(Reading(Measure.SLEEP, "Sleep", NilaRules.duration(it), part(it, 7 * 60))) }
    add(Reading(Measure.WATER, "Water", "${day.waterMl} of ${day.waterGoalMl} ml", part(day.waterMl, day.waterGoalMl)))
    day.steps?.let { add(Reading(Measure.STEPS, "Steps", "$it", part(it, 8000))) }
    day.workoutMinutes?.let { add(Reading(Measure.TRAINING, "Training", "$it min")) }
    day.calories?.let { add(Reading(Measure.FOOD, "Food", "$it kcal")) }
    if (day.topicsDone > 0) add(Reading(Measure.LESSONS, "Lessons", "${day.topicsDone} done"))
    day.screenMinutes?.let { add(Reading(Measure.SCREEN, "Screen time", NilaRules.duration(it))) }
    day.unlocks?.let { add(Reading(Measure.UNLOCKS, "Unlocks", "$it")) }
}

/** Nila's word on the day, what was measured, and what helped or held you back. */
@Composable
internal fun JournalToday(today: JudgedDay) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        NilaAvatar(moodOf(today.verdict), Modifier.size(46.dp), animated = true)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(today.verdict.headline, style = MaterialTheme.typography.titleMedium, fontFamily = FontFamily.Serif, fontWeight = FontWeight.Bold)
            Text(today.verdict.nextStep, style = MaterialTheme.typography.bodyMedium)
        }
    }
    Engraving()
    for (r in readings(today.day)) ReadingRow(r)
    if (today.verdict.helping.isNotEmpty() || today.verdict.hurting.isNotEmpty()) {
        Engraving()
        VerdictList(today.verdict)
    }
}

@Composable
private fun ReadingRow(r: Reading) {
    val ink = LocalContentColor.current
    val tint = r.measure.tint()
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(34.dp).background(tint.copy(alpha = .16f), RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) {
            Icon(r.measure.icon, null, Modifier.size(19.dp), tint = tint)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row {
                Text(r.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(r.value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            }
            if (r.filled != null) Box(Modifier.fillMaxWidth().height(5.dp).background(ink.copy(alpha = .12f), RoundedCornerShape(3.dp))) {
                Box(Modifier.fillMaxWidth(r.filled).fillMaxHeight().background(tint, RoundedCornerShape(3.dp)))
            }
        }
    }
}

private val Measure.icon: ImageVector
    get() = when (this) {
        Measure.SLEEP -> Icons.Filled.Bedtime
        Measure.WATER -> Icons.Filled.WaterDrop
        Measure.STEPS -> Icons.Filled.DirectionsWalk
        Measure.TRAINING -> Icons.Filled.FitnessCenter
        Measure.FOOD -> Icons.Filled.Restaurant
        Measure.LESSONS -> Icons.Filled.School
        Measure.SCREEN -> Icons.Filled.PhoneAndroid
        Measure.UNLOCKS -> Icons.Filled.LockOpen
    }

@Composable
private fun Measure.tint(): Color {
    val day = MaterialTheme.colorScheme.surface.luminance() > .5f
    return when (this) {
        Measure.SLEEP -> if (day) Color(0xFF5B4BC4) else Color(0xFFA99BFF)
        Measure.WATER -> if (day) Color(0xFF1F78B4) else Color(0xFF6CC4F0)
        Measure.STEPS, Measure.TRAINING -> if (day) Color(0xFF1F7A4D) else Color(0xFF7FE0A8)
        Measure.FOOD -> if (day) Color(0xFFB3471F) else Color(0xFFFFA98A)
        Measure.LESSONS -> if (day) Color(0xFF9C732A) else Color(0xFFFFD98A)
        Measure.SCREEN, Measure.UNLOCKS -> LocalContentColor.current.copy(alpha = .8f)
    }
}
