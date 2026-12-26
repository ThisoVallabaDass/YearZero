package com.yearzero.app.feature.nila

import com.yearzero.app.feature.health.MealEstimate
import com.yearzero.app.feature.health.data.MealQuality
import com.yearzero.app.feature.health.data.MealSlot
import kotlin.math.roundToInt

/** Something Nila can do herself, on the phone, without any AI. */
sealed interface NilaCommand {
    data class Water(val ml: Int) : NilaCommand
    data class Meal(val description: String, val slot: MealSlot, val calories: Int?) : NilaCommand
    data class Slept(val minutes: Int) : NilaCommand
    data class Weight(val kg: Double) : NilaCommand
    data class Note(val text: String) : NilaCommand
    /** Keeps Nila's last reply as a Captain's Log note. */
    data object SaveReply : NilaCommand
    /** A null subject means "whatever we were just talking about". */
    data class Quiz(val subject: String?) : NilaCommand
    data class Cards(val subject: String?) : NilaCommand
    data class Plan(val subject: String, val days: Int) : NilaCommand
    data class Learn(val subject: String) : NilaCommand

    /** What a learning command is about, so "quiz me" can carry on from it. */
    val topic: String?
        get() = when (this) {
            is Quiz -> subject
            is Cards -> subject
            is Plan -> subject
            is Learn -> subject
            else -> null
        }
}

/**
 * Reads plain sentences such as "drank 500 ml", "ate 2 dosas and slept 7 hours", "quiz me on SQL".
 * It only acts on things stated as done; questions and plans ("should I drink 1 litre?") are left to the chat.
 */
object NilaCommands {
    private fun rx(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

    private const val COUNT = """(\d+(?:\.\d+)?|half(?: an?)?|an?|one|two|three|four|five|six)"""
    private const val WATER_UNIT = """(ml|millilit(?:er|re)s?|l|lit(?:er|re)s?|glass(?:es)?|cups?|bottles?)"""
    private val amount = rx("""\b$COUNT\s*$WATER_UNIT\b""")
    private val bareWater = rx("""^(?:i(?:'ve| have)? )?(?:just )?(?:drank|had|log|logged|add|added|\+)?\s*$COUNT\s*$WATER_UNIT(?: (?:now|today|just now))?$""")
    private val drinkVerb = rx("""\b(drank|drunk|had|log|logged|add|added|finished)\b""")

    private val question = rx("""\?\s*$|^(how|should|can|could|would|do|does|did|is|are|was|am|what|when|why|which|who|where|will)\b""")
    private val notDone = rx("""\b(not|never|don't|dont|didn't|didnt|haven't|havent|should|will|going to|gonna|want|need|wanna|plan to|forgot|if|yesterday|tomorrow)\b|n't\b|'ll\b""")

    private val ate = rx("""^(?:i(?:'ve| have)? )?(?:just |also )?(ate|eaten|had|log(?:ged)?(?: (?:a |my )?meal)?:?)\s+(.+)$""")
    private val kcal = rx("""\(?\b(?:about |around |~)?(\d{2,4})\s*(?:k?cals?|calories)\b\)?""")
    private val slotWords = rx("""\b(?:for |as |my )?(breakfast|lunch|dinner|supper|snack|post[- ]workout)\b""")

    private val slept = rx("""\bslept (?:for |about |around )*(\d+(?:\.\d+)?)\s*(?:h|hrs?|hours?)\b(?:\s*(?:and\s*)?(\d{1,2})\s*(?:m|mins?|minutes?)\b)?""")
    private val weight = rx("""\b(?:i weigh(?:ed)?|my weight is|weight:?|log weight)\s*(\d{2,3}(?:\.\d+)?)\s*(?:kgs?|kilos?)?\b""")

    private val note = rx("""^(?:please )?(?:note(?: down)?|remember|write down|save (?:a )?note)(?: that|:)?\s+(.{3,})$""")
    private val saveReply = rx("""^(?:please )?(?:save|note|keep) (?:that|this|it)(?: (?:as|in|to) .*)?[.!]?$""")

    private const val PLEASE = """^(?:(?:hey |ok |okay )?nila,? )?(?:can you |could you |please |let's |lets |i want to |i want you to )*"""
    private val quiz = rx(PLEASE + """(?:quiz|test) me(?: again)?(?:(?: on| about| in)? (.+))?$""")
    private val quizOn = rx(PLEASE + """(?:make |create |give me |start )?(?:a |an )?quiz (?:on|about|for) (.+)$""")
    private val cards = rx(PLEASE + """(?:make |create |give me |show me |start )?(?:some )?(?:flash ?cards)(?: (?:on|about|for) (.+))?$""")
    private val planDays = rx("""\b(\d{1,2})[- ]?(day|week)s?\b""")
    private val planWord = rx("""\b(roadmap|course|study plan|learning plan|plan (?:for|to learn|on)|(?:learn|study|master) .+ in \d+)\b""")
    private val planNoise = rx("""\b(?:please|can you|could you|make|create|build|give|start|chart|me|a|an|the|i want to|help me|roadmap|course|study plan|learning plan|plan|learn|study|master|for|about|on|to|in|of|new)\b""")
    private val notStudy = rx("""\b(gym|workout|diet|meal|sleep|water|budget|money)\b""")
    private val learn = rx(PLEASE + """(?:teach me(?: about)?|explain(?: to me)?|research|look up|help me understand|define|tell me about|what(?:'s| is| are| was| were)|who(?:'s| is| was)|how (?:does|do|did)) (.+)$""")
    private val personal = rx("""\b(i|i'm|i've|my|me|mine|we|our|you|your|nila|today|tonight|yesterday|right now|time is it|the time|this|that|it|next)\b""")

    /** Everything [text] asks for, in order. Empty means it is ordinary conversation. */
    fun parse(text: String, minuteOfDay: Int): List<NilaCommand> {
        val clean = text.trim().replace('’', '\'').replace(Regex("""\s+"""), " ")
        if (clean.isEmpty()) return emptyList()
        if (saveReply.matches(clean)) return listOf(NilaCommand.SaveReply)
        note.find(clean)?.let { m -> if (!question.containsMatchIn(clean)) return listOf(NilaCommand.Note(m.groupValues[1].trim())) }
        learning(clean)?.let { return listOf(it) }
        return clauses(clean).mapNotNull { log(it, minuteOfDay) }
    }

    /** "ate 2 idlis and drank 500 ml" is two things, but "rice and dal" is one meal. */
    private fun clauses(text: String): List<String> =
        text.split(rx("""[;\n]|(?<!\d)\.(?=\s|$)|,?\s+(?:and|then|also)\s+(?=(?:i |then |also |just )*(?:drank|slept|ate|had|weigh|logged)\b)|,\s*(?=(?:i |then |also |just )*(?:drank|slept|ate|had|weigh|logged)\b)"""))
            .map { it.trim().trimEnd('!', ',') }.filter { it.isNotEmpty() }

    private fun log(clause: String, minuteOfDay: Int): NilaCommand? {
        if (question.containsMatchIn(clause) || notDone.containsMatchIn(clause)) return null
        slept.find(clause)?.let { m ->
            val minutes = (m.groupValues[1].toDouble() * 60).roundToInt() + (m.groupValues[2].toIntOrNull() ?: 0)
            return if (minutes in 30..16 * 60) NilaCommand.Slept(minutes) else null
        }
        weight.find(clause)?.let { m -> return m.groupValues[1].toDouble().takeIf { it in 25.0..350.0 }?.let(NilaCommand::Weight) }
        water(clause)?.let { return it }
        return meal(clause, minuteOfDay)
    }

    private fun water(clause: String): NilaCommand.Water? {
        val stated = rx("""\bwater\b""").containsMatchIn(clause) && (drinkVerb.containsMatchIn(clause) || clause.split(' ').size <= 5)
        if (!stated && !bareWater.matches(clause)) return null
        val m = amount.find(clause) ?: return null
        val count = count(m.groupValues[1])
        val unit = m.groupValues[2].lowercase()
        val ml = count * when {
            unit == "ml" || unit.startsWith("milli") -> 1.0
            unit.startsWith("l") -> 1000.0
            unit.startsWith("glass") -> 250.0
            unit.startsWith("cup") -> 200.0
            else -> 500.0
        }
        return ml.roundToInt().takeIf { it in 10..3_000 }?.let(NilaCommand::Water)
    }

    private fun meal(clause: String, minuteOfDay: Int): NilaCommand.Meal? {
        val m = ate.find(clause) ?: return null
        val verb = m.groupValues[1].lowercase()
        val rest = m.groupValues[2]
        val calories = kcal.find(rest)?.groupValues?.get(1)?.toIntOrNull()
        val slotWord = slotWords.find(rest)?.groupValues?.get(1)?.lowercase()
        // "had a long day" is not a meal, so "had" needs something that is clearly food.
        if (verb == "had" || verb.startsWith("log") && "meal" !in verb) {
            if (calories == null && slotWord == null && Foods.estimate(rest) == null) return null
        }
        val description = rest.replace(kcal, " ").replace(slotWords, " ").replace(Regex("""\s+"""), " ").trim(' ', ',', '.', '-', ':')
            .removeSuffix(" for").trim()
        if (description.equals("nothing", true) || description.equals("well", true)) return null
        if (description.isEmpty() && calories == null) return null
        return NilaCommand.Meal(description.ifEmpty { slotWord ?: "Meal" }.replaceFirstChar(Char::uppercase), slotOf(slotWord, minuteOfDay), calories?.takeIf { it <= 5_000 })
    }

    private fun slotOf(word: String?, minuteOfDay: Int): MealSlot = when {
        word == "breakfast" -> MealSlot.BREAKFAST
        word == "lunch" -> MealSlot.LUNCH
        word == "dinner" || word == "supper" -> MealSlot.DINNER
        word == "snack" -> MealSlot.SNACK
        word != null -> MealSlot.POST_WORKOUT
        minuteOfDay in 4 * 60 until 11 * 60 -> MealSlot.BREAKFAST
        minuteOfDay in 11 * 60 until 16 * 60 -> MealSlot.LUNCH
        minuteOfDay in 19 * 60 until 24 * 60 -> MealSlot.DINNER
        else -> MealSlot.SNACK
    }

    private fun learning(text: String): NilaCommand? {
        val t = text.trimEnd('?', '!', '.', ' ')
        quiz.find(t)?.let { return NilaCommand.Quiz(subject(it.groupValues[1])) }
        quizOn.find(t)?.let { return NilaCommand.Quiz(subject(it.groupValues[1])) }
        cards.find(t)?.let { return NilaCommand.Cards(subject(it.groupValues[1])) }
        if (planWord.containsMatchIn(t) && !notStudy.containsMatchIn(t) && !rx("""^(how|what|is|are|did|why|when)\b""").containsMatchIn(t)) {
            val span = planDays.find(t)
            val days = span?.let { it.groupValues[1].toInt() * if (it.groupValues[2].equals("week", true)) 7 else 1 } ?: DEFAULT_DAYS
            val subject = t.replace(planDays, " ").replace(planNoise, " ").replace(Regex("""\s+"""), " ").trim(' ', ',', '-')
            if (subject.length >= 2 && !rx("""\b(my|this|that)\b""").containsMatchIn(subject)) return NilaCommand.Plan(subject, days.coerceIn(1, 90))
        }
        learn.find(t)?.let { m ->
            val about = m.groupValues[1].trim()
            if (about.length >= 2 && !personal.containsMatchIn(about)) return NilaCommand.Learn(about.replace(rx("""^(?:the concept of|the idea of|about)\s+"""), ""))
        }
        return null
    }

    private fun subject(raw: String): String? =
        raw.trim().removePrefix("on ").trim().takeIf { it.length >= 2 && !rx("""^(this|that|it|again|now|please|something|anything|the same)$""").matches(it) }

    fun count(word: String): Double = word.toDoubleOrNull() ?: when (word.lowercase().substringBefore(' ')) {
        "half" -> 0.5
        "two" -> 2.0
        "three" -> 3.0
        "four" -> 4.0
        "five" -> 5.0
        "six" -> 6.0
        else -> 1.0
    }

    private const val DEFAULT_DAYS = 7
}

/** Rough nutrition for common foods, so calories can be tracked with no AI. Per piece or usual home portion. */
object Foods {
    private class Food(names: String, val kcal: Int, val protein: Int, val quality: MealQuality) {
        val pattern = Regex("""(?:\b(\d+(?:\.\d+)?|half(?: an?)?|an?|one|two|three|four|five|six)\s+(?:(?:plates?|bowls?|cups?|slices?|pieces?|glass(?:es)?)\s+(?:of\s+)?)?)?\b(?:$names)(?:e?s)?\b""", RegexOption.IGNORE_CASE)
    }

    private val C = MealQuality.CLEAN
    private val B = MealQuality.BALANCED
    private val J = MealQuality.JUNK

    /** Longer names first: "chicken biryani" must not also count as plain chicken. */
    private val foods = listOf(
        Food("(?:chicken|mutton|veg|egg) biryani|biryani", 650, 25, B), Food("fried rice", 500, 12, B), Food("curd rice", 320, 8, B),
        Food("(?:sambar|lemon|tomato) rice", 350, 8, B), Food("butter chicken|chicken curry", 400, 28, B), Food("fried chicken", 480, 30, J),
        Food("masala dosa", 300, 6, B), Food("ice ?cream", 250, 4, J), Food("french fries|fries", 350, 4, J), Food("peanut butter", 190, 7, C),
        Food("idl[iy]", 60, 2, B), Food("dosa", 170, 4, B), Food("vada|vadai", 140, 4, J), Food("chapath?i|roti|phulka", 100, 3, B),
        Food("parotta|paratha|naan", 260, 6, B), Food("poori|puri", 120, 2, J), Food("pongal|upma|poha", 270, 7, B),
        Food("sambar|rasam", 120, 5, B), Food("dal|daal|lentil", 150, 9, C), Food("rice", 200, 4, B), Food("egg|omelette?", 78, 6, C),
        Food("chicken", 250, 35, C), Food("fish", 220, 30, C), Food("mutton", 290, 25, B), Food("paneer", 290, 18, C), Food("tofu", 140, 15, C),
        Food("curd|yogh?urt", 110, 6, C), Food("milk", 150, 8, C), Food("oats|oatmeal", 300, 10, C), Food("whey|protein shake", 130, 24, C),
        Food("banana", 100, 1, C), Food("apple", 95, 0, C), Food("orange", 60, 1, C), Food("mango(?:e)?", 150, 1, C), Food("salad", 150, 4, C),
        Food("almond", 7, 0, C), Food("nuts", 170, 6, C), Food("bread|toast", 80, 3, B), Food("sandwich", 300, 12, B), Food("pasta", 450, 14, B),
        Food("noodles|maggi", 380, 9, J), Food("pizza", 285, 12, J), Food("burger", 500, 22, J), Food("samosa", 260, 4, J), Food("puff", 280, 5, J),
        Food("chips|crisps", 270, 3, J), Food("chocolate", 230, 3, J), Food("biscuit|cookie", 60, 1, J), Food("cake|donut|doughnut", 320, 4, J),
        Food("coke|pepsi|soda|soft drink", 140, 0, J), Food("juice", 120, 1, B), Food("tea|chai", 90, 2, B), Food("coffee", 90, 2, B)
    )

    /** Null when nothing in [description] is recognised. */
    fun estimate(description: String): MealEstimate? {
        var rest = description
        var calories = 0.0
        var protein = 0.0
        val seen = ArrayList<MealQuality>()
        for (food in foods) {
            food.pattern.findAll(rest).forEach { m ->
                val n = m.groupValues[1].ifEmpty { null }?.let(NilaCommands::count) ?: 1.0
                // Grams are not a number of pieces.
                val portions = if (n > 20 && food.kcal > 20) 1.0 else n
                calories += portions * food.kcal
                protein += portions * food.protein
                seen += food.quality
            }
            rest = food.pattern.replace(rest, " ")
        }
        if (seen.isEmpty()) return null
        val quality = when {
            J in seen -> J
            seen.all { it == C } -> C
            else -> B
        }
        return MealEstimate(protein.roundToInt().coerceAtMost(300), calories.roundToInt().coerceAtMost(5_000), quality)
    }
}
