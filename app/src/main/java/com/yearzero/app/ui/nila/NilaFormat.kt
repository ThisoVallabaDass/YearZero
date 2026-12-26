package com.yearzero.app.ui.nila

import com.yearzero.app.feature.nila.Verdict
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Nila's face. */
enum class NilaMood { SLEEPY, CALM, CONTENT, HAPPY, WORRIED }

/** From the day's verdict: what went well against what didn't. Before the day starts she is asleep. */
fun moodOf(verdict: Verdict?): NilaMood = when {
    verdict == null -> NilaMood.SLEEPY
    verdict.helping.isEmpty() && verdict.hurting.isEmpty() -> NilaMood.CALM
    verdict.hurting.isEmpty() -> NilaMood.HAPPY
    verdict.helping.size >= verdict.hurting.size -> NilaMood.CONTENT
    else -> NilaMood.WORRIED
}

/** A headline as Nila says it: with a smile, unless the day needs a word of warning. */
fun spoken(headline: String, mood: NilaMood): String =
    if (mood == NilaMood.WORRIED || !headline.endsWith('.')) headline else headline.dropLast(1) + "!"

/** "Today", "Yesterday", or a short date such as "Mon 21 Dec". */
fun dayLabel(date: LocalDate, today: LocalDate, locale: Locale = Locale.getDefault()): String = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> "${date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)} ${date.dayOfMonth} ${date.month.getDisplayName(TextStyle.SHORT, locale)}"
}

/** How long ago, briefly: "Just now", "5m ago", "3h ago", "Yesterday", "Mon", then "21 Dec". */
fun ago(millis: Long, now: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String {
    val minutes = (now - millis) / 60_000
    val then = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return when {
        minutes < 1 -> "Just now"
        minutes < 60 -> "${minutes}m ago"
        then == today -> "${minutes / 60}h ago"
        then == today.minusDays(1) -> "Yesterday"
        ChronoUnit.DAYS.between(then, today) < 7 -> then.dayOfWeek.getDisplayName(TextStyle.SHORT, locale)
        else -> "${then.dayOfMonth} ${then.month.getDisplayName(TextStyle.SHORT, locale)}"
    }
}

/** "Edited just now", "Edited 3h ago", "Edited yesterday", "Edited Mon", "Edited 21 Dec". */
fun edited(millis: Long, now: Long, zone: ZoneId = ZoneId.systemDefault(), locale: Locale = Locale.getDefault()): String =
    "Edited " + when (val a = ago(millis, now, zone, locale)) {
        "Just now" -> "just now"
        "Yesterday" -> "yesterday"
        else -> a
    }

/** The first words of a Markdown note as plain text, for a preview. */
fun notePreview(body: String, maxLength: Int = 160): String {
    var code = false
    return body.lineSequence()
        .filter { line ->
            if (line.trim().startsWith("```")) { code = !code; false } else !code
        }
        .map { it.trim().trimStart('#', '>', '-', '*', '+', ' ').replace("**", "").replace("__", "").trim() }
        .filter { it.isNotEmpty() }
        .joinToString(" ")
        .let { if (it.length > maxLength) it.take(maxLength).trimEnd() + "…" else it }
}

/** Things Nila says when you tap her. */
val Cheers = listOf(
    "Aye aye, captain!",
    "Fair winds today!",
    "Small steps sail far.",
    "Steady as she goes.",
    "I'll keep the lantern lit.",
    "One wave at a time, captain."
)
