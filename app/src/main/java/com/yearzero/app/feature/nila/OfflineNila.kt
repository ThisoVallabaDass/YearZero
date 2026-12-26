package com.yearzero.app.feature.nila

import com.yearzero.app.core.time.Times
import com.yearzero.app.feature.nila.NilaRules.duration
import com.yearzero.app.feature.nila.data.DailyLifeSummaryEntity

/** What Nila may answer from when there is no AI. All of it is already on the phone and stays there. */
data class OfflineFacts(
    /** Today so far; null before the first wake-up is recorded. */
    val day: DailyLifeSummaryEntity?,
    val verdict: Verdict?,
    val waterBehindMl: Int = 0,
    /** Minutes after midnight. */
    val bedtimeMinute: Int = 23 * 60,
    val totalBerries: Int = 0,
    /** The best match in your notes and saved pages: where it is from, and the lines that matched. */
    val passage: Pair<String, String>? = null
)

/**
 * Nila without AI. She works out what a question is about and answers from your own records:
 * sleep, water, screen time, roadmaps, training, meals, berries or urges, or else the day as a
 * whole. Plain rules, so it is free, instant and private.
 */
object OfflineNila {
    enum class Topic { GREETING, THANKS, SLEEP, WATER, SCREEN, STUDY, TRAINING, FOOD, BERRIES, URGES, DAY }

    private fun words(vararg w: String) = Regex("\\b(" + w.joinToString("|") + ")\\b", RegexOption.IGNORE_CASE)

    private val topics: List<Pair<Topic, Regex>> = listOf(
        Topic.SLEEP to words("sleep\\w*", "slept", "bed\\w*", "tired", "naps?", "napping", "insomnia", "woke", "wake"),
        Topic.WATER to words("water", "drink\\w*", "drank", "hydrat\\w*", "thirst\\w*"),
        Topic.SCREEN to words("screen\\w*", "phone", "unlock\\w*", "scroll\\w*", "apps?", "instagram", "youtube", "reels", "social media"),
        Topic.STUDY to words("stud\\w*", "learn\\w*", "topics?", "lessons?", "roadmaps?", "revis\\w*", "review\\w*", "exams?", "flashcards?"),
        // "steps" alone could be "next steps", which is about the day.
        Topic.TRAINING to words("gym", "workouts?", "train\\w*", "exercis\\w*", "(?<!next )steps", "walk\\w*", "run", "running", "fitness"),
        Topic.FOOD to words("food", "eat\\w*", "ate", "meals?", "junk", "diet", "lunch", "dinner", "breakfast", "protein", "snack\\w*"),
        Topic.BERRIES to words("berr\\w*", "bounty", "points", "xp", "score"),
        Topic.URGES to words("urges?", "impulse\\w*", "craving\\w*", "relapse\\w*", "tempt\\w*")
    )
    private val greeting = Regex("^\\W*(hi|hello|hey|ahoy|yo|hola|namaste|good (morning|afternoon|evening|night))\\b", RegexOption.IGNORE_CASE)
    private val thanks = words("thanks", "thank you", "thx", "ty", "cheers")

    /** The first subject the question names; a short hello or thanks counts as one too. */
    fun topicOf(question: String): Topic {
        val q = question.trim()
        val length = q.split(Regex("\\s+")).count { it.isNotBlank() }
        if (length <= 6 && thanks.containsMatchIn(q)) return Topic.THANKS
        if (length <= 4 && greeting.containsMatchIn(q)) return Topic.GREETING
        return topics.mapNotNull { (topic, pattern) -> pattern.find(q)?.let { topic to it.range.first } }
            .minByOrNull { it.second }?.first ?: Topic.DAY
    }

    /** Whether a message touches on urges, so it can be kept from a cloud AI. */
    fun mentionsUrges(text: String): Boolean = urgeWords.containsMatchIn(text)
    private val urgeWords = words("urges?", "impulse\\w*", "craving\\w*", "relapse\\w*", "tempt\\w*", "porn\\w*", "nsfw", "lapsed?", "masturbat\\w*", "fap\\w*", "horny")

    private val aboutTheDay = words("day", "today", "next", "going", "doing", "progress", "summary", "status", "focus", "now", "week", "plan", "point")

    /** What to offer after a reply about [topic]; every one of them works without AI. */
    fun chips(topic: Topic): List<String> = when (topic) {
        Topic.WATER -> listOf("Drank 250 ml", "Drank 500 ml", "How is my day going?")
        Topic.SLEEP -> listOf("How is my screen time today?", "Explain sleep cycles")
        Topic.SCREEN -> listOf("How did I sleep?", "Quiz me", "How is my day going?")
        Topic.STUDY -> listOf("Quiz me", "Flashcards", "How many berries do I have?")
        Topic.FOOD -> listOf("How much water have I had?", "Explain protein")
        Topic.URGES -> listOf("Drank 250 ml", "Quiz me")
        else -> listOf("How is my day going?", "Quiz me", "How much water have I had?")
    }

    /** [lead] goes first, for example to say the AI could not be reached. [hour] picks the greeting. */
    fun answer(question: String, facts: OfflineFacts, lead: String? = null, hour: Int = 12): String {
        val topic = topicOf(question)
        val day = facts.day
        val body = when {
            topic == Topic.GREETING -> greet(facts, hour)
            topic == Topic.THANKS -> "Any time, captain!" + (facts.verdict?.let { " Next: ${it.nextStep}" } ?: "")
            topic == Topic.BERRIES -> berries(facts)
            topic == Topic.SLEEP -> sleep(facts)
            topic == Topic.DAY && facts.passage == null && !aboutTheDay.containsMatchIn(question) -> UNSURE
            day == null -> NOT_STARTED
            else -> when (topic) {
                Topic.WATER -> water(day, facts.waterBehindMl)
                Topic.SCREEN -> screen(day)
                Topic.STUDY -> study(day)
                Topic.TRAINING -> training(day)
                Topic.FOOD -> food(day)
                Topic.URGES -> urges(day)
                else -> wholeDay(facts.verdict)
            }
        }
        return buildString {
            lead?.let { append(it).append("\n\n") }
            append(body)
            facts.passage?.let { (title, text) -> append("\n\nFrom ").append(title).append(":\n").append(text) }
        }
    }

    const val NOT_STARTED = "Your day hasn't started yet. With Usage access, morning activity starts your day automatically."

    /** Better than reciting the day at someone who asked about something else. */
    const val UNSURE = "That one needs a real conversation, and I'm offline right now. Turn on Connected AI (tap \"Offline\" on my page) and I can talk about anything.\n\n" +
        "Without it I can still teach (\"explain black holes\"), quiz you, make flashcards, plan a course, and log things: \"drank 500 ml\", \"ate 2 dosas\", \"slept 7 hours\"."

    /** Opens with whatever matters most at this moment, so no two hellos in a day need be alike. */
    private fun greet(facts: OfflineFacts, hour: Int): String {
        val hello = when (hour) {
            in 4..11 -> "Good morning, captain!"
            in 12..16 -> "Good afternoon, captain!"
            in 17..21 -> "Good evening, captain!"
            else -> "Still up, captain?"
        }
        val day = facts.day ?: return "$hello Your day hasn't started yet. With Usage access, morning activity starts your day automatically."
        val slept = day.sleptMinutes
        val news = when {
            hour in 4..11 && slept != null -> "You slept ${duration(slept)}." + if (slept < 6 * 60) " Go easy on yourself today." else " Good start."
            facts.waterBehindMl > 250 -> "You're ${facts.waterBehindMl} ml behind on water. Had a glass lately?"
            day.topicsOverdue > 0 -> "${count(day.topicsOverdue, "topic")} ${if (day.topicsOverdue == 1) "is" else "are"} waiting in Voyage. Want a quick quiz to warm up?"
            (day.screenMinutes ?: 0) >= 180 -> "${duration(day.screenMinutes ?: 0)} on the phone so far. Shall we do something better with the next 20 minutes?"
            day.waterMl >= day.waterGoalMl -> "Water goal done already. What shall we learn?"
            else -> facts.verdict?.headline ?: "What's on your mind?"
        }
        return "$hello $news"
    }

    private fun wholeDay(verdict: Verdict?): String {
        verdict ?: return NOT_STARTED
        return buildString {
            append(verdict.headline)
            verdict.helping.forEach { append("\n+ ").append(it) }
            verdict.hurting.forEach { append("\n– ").append(it) }
            append("\n\nNext: ").append(verdict.nextStep)
        }
    }

    private fun sleep(facts: OfflineFacts): String {
        val slept = facts.day?.sleptMinutes
        return lines(
            when {
                facts.day == null -> NOT_STARTED
                slept == null -> "I couldn't tell when you fell asleep last night. You can set it on the Deck's Day cycle card."
                slept >= 7 * 60 -> "You slept ${duration(slept)} last night. That's a solid night!"
                slept < 6 * 60 -> "You slept only ${duration(slept)} last night. Try to be in bed 30 minutes earlier tonight."
                else -> "You slept ${duration(slept)} last night, close to the 7 hours that keeps you sharp."
            },
            facts.day?.lateMinutes?.takeIf { it > 0 }?.let { "You've spent ${duration(it)} on the phone since bedtime." },
            "Your bedtime is set for ${Times.formatMinuteOfDay(facts.bedtimeMinute)}. What helps most: put the phone away at bedtime, " +
                "keep the room dark and cool, and get up at the same time every day."
        )
    }

    private fun water(day: DailyLifeSummaryEntity, behindMl: Int) = lines(
        "You've had ${day.waterMl} of ${day.waterGoalMl} ml since you woke.",
        when {
            day.waterMl >= day.waterGoalMl -> "Goal reached. Well done, captain!"
            behindMl > 250 -> "You're $behindMl ml behind pace, so drink ${minOf(500, behindMl / 50 * 50)} ml now."
            else -> "You're on pace. Keep a bottle where you can see it."
        }
    )

    private fun screen(day: DailyLifeSummaryEntity): String {
        val minutes = day.screenMinutes
            ?: return "I can't see your screen time yet. Allow usage access from the permission card on the Deck and I'll keep count."
        return lines(
            "Screen time since you woke: ${duration(minutes)}" + (day.unlocks?.let { " over ${count(it, "unlock")}" } ?: "") + ".",
            day.topApp?.let { app -> "Most of it went to $app" + (day.topAppMinutes?.let { " (${duration(it)})" } ?: "") + "." },
            day.limitedAppMinutes?.takeIf { it > 0 }?.let { "${duration(it)} went to apps you chose to limit." },
            day.shieldHits.takeIf { it > 0 }?.let { "You tried to open blocked apps ${count(it, "time")}." },
            "If it's creeping up, leave the phone in another room for the next hour."
        )
    }

    private fun study(day: DailyLifeSummaryEntity) = lines(
        if (day.topicsDone > 0) "You've finished ${count(day.topicsDone, "roadmap topic")} today. Nice work!"
        else "No roadmap topics finished yet today.",
        if (day.topicsOverdue > 0) "${count(day.topicsOverdue, "topic")} ${if (day.topicsOverdue == 1) "is" else "are"} waiting. Open Voyage and start with today's."
        else "Nothing is waiting on your roadmaps.",
        "What helps most: one topic at a time, 25 minutes with the phone in another room, then explain it back in your own words."
    )

    private fun training(day: DailyLifeSummaryEntity) = lines(
        day.workoutMinutes?.let { "You trained for ${duration(it)} today. Strong work!" }
            ?: "No training logged today. If it's a rest day, enjoy it; if not, log your session in Discipline.",
        day.steps?.let { "$it steps so far" + if (it >= 8_000) ", past the 8000 mark." else "." }
    )

    private fun food(day: DailyLifeSummaryEntity): String {
        val clean = day.cleanMeals
        val junk = day.junkMeals
        return lines(
            if (clean == null && junk == null) "No meals logged today. Just tell me, like \"ate 2 dosas\", and I'll keep count."
            else "So far: ${count(clean ?: 0, "clean meal")} and ${count(junk ?: 0, "junk meal")}." + when {
                (junk ?: 0) >= 2 -> " Make the next one clean and high in protein."
                (junk ?: 0) == 0 -> " Keep it going!"
                else -> ""
            },
            day.calories?.let { "About $it kcal logged." },
            day.mealsBought?.takeIf { it > 0 }?.let { "You bought ${count(it, "meal")} out." + if (it >= 2) " Try eating the next one at home." else "" }
        )
    }

    private fun berries(facts: OfflineFacts) = lines(
        "You've earned ${facts.day?.berries ?: 0} berries today and ${facts.totalBerries} in all.",
        "Berries come from finishing roadmap topics, reviewing cards, reaching your water goal, sleeping 7 hours, " +
            "training, clean meals, and a day without giving in to an urge."
    )

    private fun urges(day: DailyLifeSummaryEntity) = lines(
        when {
            day.impulseLapses > 0 -> "${count(day.impulseLapses, "urge")} won today. It happens; what counts is the next one."
            day.impulseEvents > 0 -> "You've steered away from ${count(day.impulseEvents, "urge")} today. Proud of you, captain!"
            else -> "No urges logged today."
        },
        "When one hits: change rooms, drink some water, and start a 10-minute task."
    )

    /** One point per line reads better in a chat bubble than one long paragraph. */
    private fun lines(vararg parts: String?) = parts.filterNotNull().joinToString("\n")

    private fun count(n: Int, noun: String) = "$n $noun${if (n == 1) "" else "s"}"
}
