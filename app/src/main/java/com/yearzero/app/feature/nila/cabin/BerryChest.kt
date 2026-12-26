package com.yearzero.app.feature.nila.cabin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.yearzero.app.core.ui.cabin.*
import com.yearzero.app.core.ui.motion.LocalVoyageCue
import com.yearzero.app.core.ui.motion.VoyageCue
import com.yearzero.app.feature.health.HealthRules
import com.yearzero.app.feature.learning.ProgressRules
import com.yearzero.app.feature.nila.NilaRules
import com.yearzero.app.feature.nila.data.BountySource
import com.yearzero.app.feature.nila.data.DailyLifeSummaryEntity
import com.yearzero.app.feature.nila.data.TreatEntity
import com.yearzero.app.ui.nila.BountyChart
import com.yearzero.app.ui.nila.NilaViewModel

/** One way to earn berries: what it pays, what it has paid today, and how far along today is. */
internal data class Effort(val source: BountySource, val name: String, val pays: String, val today: Int, val note: String)

/**
 * Everything that pays, in the order of a day. Sleep, water and urges are settled when the day ends,
 * so until then they show how things stand instead of a payment.
 */
internal fun efforts(paid: Map<BountySource, Int>, day: DailyLifeSummaryEntity?): List<Effort> {
    fun effort(source: BountySource, name: String, pays: String, note: String) = Effort(source, name, pays, paid[source] ?: 0, note)
    val slept = day?.sleptMinutes
    return listOf(
        effort(BountySource.TOPIC, "Finish a lesson", "+${ProgressRules.BERRIES_TOPIC} and more", "+${ProgressRules.BERRIES_PER_CORRECT} for each right answer"),
        effort(BountySource.WORKOUT, "Train", "+${HealthRules.BERRIES_WORKOUT}", "+${HealthRules.BERRIES_RECORD} for a new record"),
        effort(BountySource.SLEEP, "Sleep 7 hours", "+${NilaRules.BERRIES_SLEEP}", when {
            slept == null -> "Paid when the day ends"
            slept >= 7 * 60 -> "Slept ${NilaRules.duration(slept)}, paid when the day ends"
            else -> "Slept ${NilaRules.duration(slept)} last night"
        }),
        effort(BountySource.WATER, "Reach your water goal", "+${NilaRules.BERRIES_WATER}", when {
            day == null -> "Paid when the day ends"
            day.waterMl >= day.waterGoalMl -> "Goal reached, paid when the day ends"
            else -> "${day.waterMl} of ${day.waterGoalMl} ml so far"
        }),
        effort(BountySource.CLEAN_DAY, "Get past every urge", "+${NilaRules.BERRIES_CLEAN_DAY}", when {
            day == null || day.impulseEvents == 0 -> "For days when you log an urge and hold"
            day.impulseLapses == 0 -> "Holding so far, paid when the day ends"
            else -> "Tomorrow is a new day"
        }),
        effort(BountySource.MEAL, "Log a clean meal", "+${HealthRules.BERRIES_CLEAN_MEAL}", "Once for each meal of the day"),
        effort(BountySource.REVIEW, "Review a study card", "+${ProgressRules.BERRIES_REVIEW}", "For each card")
    )
}

private enum class Side(val title: String) { SPEND("Spend"), EARN("Earn") }

/** What you can spend, and the two sides of the chest: treats you allow yourself, and what pays for them. */
@Composable
internal fun BerryChest(nila: NilaViewModel) {
    val balance by nila.bounty.collectAsStateWithLifecycle()
    val earned by nila.earned.collectAsStateWithLifecycle()
    var side by rememberSaveable { mutableStateOf(Side.SPEND) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("$balance", style = EngravedTitle.copy(fontSize = 34.sp, lineHeight = 38.sp))
            Column(Modifier.padding(bottom = 4.dp)) {
                Text("berries to spend", style = MaterialTheme.typography.titleSmall)
                Text("$earned earned in all", style = MaterialTheme.typography.bodySmall)
            }
        }
        LeatherBookmarks(Side.entries.map { it to it.title }, side, { side = it })
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (side == Side.SPEND) Treats(nila, balance) else Efforts(nila)
            Spacer(Modifier.height(2.dp))
        }
    }
}

@Composable
private fun Efforts(nila: NilaViewModel) {
    val week by nila.berryWeek.collectAsStateWithLifecycle()
    val paid by nila.paidToday.collectAsStateWithLifecycle()
    val today by nila.today.collectAsStateWithLifecycle()
    val day = today?.day
    for (e in efforts(paid, day)) Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { },
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Medal(e.source.icon, e.today > 0)
        Column(Modifier.weight(1f)) {
            Text(e.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(e.note, style = MaterialTheme.typography.bodySmall)
        }
        if (e.today > 0) Text("+${e.today} today", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = paidInk())
        else Text(e.pays, style = MaterialTheme.typography.labelLarge)
    }
    Engraving()
    Text("Last 7 days  ·  +${week.sumOf { it.berries }}", style = MaterialTheme.typography.titleMedium)
    if (week.isNotEmpty()) BountyChart(week, entrance = false)
}

@Composable
private fun Treats(nila: NilaViewModel, balance: Int) {
    val treats by nila.treats.collectAsStateWithLifecycle()
    val taken by nila.taken.collectAsStateWithLifecycle()
    val cue = LocalVoyageCue.current
    var adding by rememberSaveable { mutableStateOf(false) }
    if (treats.isEmpty()) Text("Name something you enjoy and give it a price. You take it once you have earned the berries.", style = MaterialTheme.typography.bodyMedium)
    for (t in treats) key(t.id) { TreatRow(t, balance, take = { cue(VoyageCue.BELL); nila.take(t) }, remove = { nila.deleteTreat(t.id) }) }
    RopeButton("Add a treat", { adding = true }, Modifier.fillMaxWidth(), Icons.Filled.Add)
    if (taken.isNotEmpty()) {
        Engraving()
        Text("Enjoyed", style = MaterialTheme.typography.titleSmall)
        taken.forEachIndexed { i, t ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(t.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                Text("−${t.price}", style = MaterialTheme.typography.labelLarge)
                // Only the latest can be handed back, for a slip of the finger.
                if (i == 0) TextButton({ nila.returnTreat(t.id) }) { Text("Undo", color = LocalContentColor.current) }
            }
        }
    }
    if (adding) TreatDialog({ name, price -> nila.addTreat(name, price); adding = false }, { adding = false })
}

@Composable
private fun TreatRow(t: TreatEntity, balance: Int, take: () -> Unit, remove: () -> Unit) {
    val short = t.price - balance
    var asking by rememberSaveable { mutableStateOf(false) }
    if (asking) AlertDialog(
        onDismissRequest = { asking = false },
        title = { Text("Remove “${t.name}”?") },
        text = { Text("The berries you have already spent on it stay spent.") },
        confirmButton = { TextButton({ asking = false; remove() }) { Text("Remove", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton({ asking = false }) { Text("Keep") } }
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Text(if (short > 0) "$short more to go" else "Yours when you want it", style = MaterialTheme.typography.bodySmall)
            }
            IconButton({ asking = true }) { Icon(Icons.Filled.Close, "Remove ${t.name}", Modifier.size(18.dp), tint = LocalContentColor.current.copy(alpha = .6f)) }
            BrassButton("${t.price}", take, icon = Icons.Filled.Toll, enabled = short <= 0)
        }
        if (short > 0) LinearProgressIndicator({ (balance.toFloat() / t.price).coerceIn(0f, 1f) }, Modifier.fillMaxWidth(),
            color = ShipColors.Gold, trackColor = LocalContentColor.current.copy(alpha = .14f))
    }
}

@Composable
private fun TreatDialog(add: (String, Int) -> Unit, dismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var price by rememberSaveable { mutableStateOf("") }
    val cost = price.toIntOrNull()?.takeIf { it > 0 }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Add a treat") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(name, { name = it.take(40) }, label = { Text("What is it?") }, placeholder = { Text("A film night") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences))
                OutlinedTextField(price, { price = it.filter(Char::isDigit).take(5) }, label = { Text("Price in berries") }, singleLine = true,
                    supportingText = { Text("A strong day earns about 150.") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            }
        },
        confirmButton = { TextButton({ add(name.trim(), cost!!) }, enabled = name.isNotBlank() && cost != null) { Text("Add") } },
        dismissButton = { TextButton(dismiss) { Text("Cancel") } }
    )
}

@Composable
private fun Medal(icon: ImageVector, lit: Boolean) {
    Box(Modifier.size(36.dp).background(if (lit) paidInk() else LocalContentColor.current.copy(alpha = .10f), CircleShape), contentAlignment = Alignment.Center) {
        Icon(icon, null, Modifier.size(20.dp), tint = if (lit) MaterialTheme.colorScheme.surface else LocalContentColor.current)
    }
}

@Composable
private fun paidInk() = if (MaterialTheme.colorScheme.surface.luminance() > .5f) Color(0xFF1F7A4D) else Color(0xFF7FE0A8)

private val BountySource.icon: ImageVector
    get() = when (this) {
        BountySource.TOPIC -> Icons.Filled.School
        BountySource.REVIEW -> Icons.Filled.Style
        BountySource.WATER -> Icons.Filled.WaterDrop
        BountySource.SLEEP -> Icons.Filled.Bedtime
        BountySource.CLEAN_DAY -> Icons.Filled.Shield
        BountySource.WORKOUT -> Icons.Filled.FitnessCenter
        BountySource.MEAL -> Icons.Filled.Restaurant
    }
