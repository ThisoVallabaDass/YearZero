package com.yearzero.app.feature.finance.domain

import com.yearzero.app.feature.finance.data.TransactionEntity
import com.yearzero.app.feature.finance.data.TransactionType
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

enum class Meal(val label: String, val start: LocalTime, val end: LocalTime) {
    BREAKFAST("Breakfast", LocalTime.of(8, 0), LocalTime.of(10, 0)),
    LUNCH("Lunch", LocalTime.of(12, 0), LocalTime.of(15, 0)),
    DINNER("Dinner", LocalTime.of(19, 0), LocalTime.of(22, 0))
}

object MealSuggestions {
    const val MINIMUM_PAISE = 5_000L

    // Time alone must not turn an identifiable bill, commute or pharmacy payment into a meal.
    // Match whole words so names such as "Parent Cafe" do not accidentally match "rent".
    private val nonMealPayee = Regex(
        """\b(?:petrol|diesel|fuel|pharmacy|pharmacies|medical|hospital|electricity|broadband|insurance|recharge|telecom|toll|metro|railways?|irctc|parking|jewell?ers?|electronics|hardware|rent|uber|ola|rapido)\b""",
        RegexOption.IGNORE_CASE
    )
    private val foodPayee = Regex(
        """\b(?:restaurant|cafe|café|canteen|mess|eatery|dhaba|diner|kitchen|bakery|biryani|tiffin|meals?|foods?|eats)\b""",
        RegexOption.IGNORE_CASE
    )

    fun suggest(amountPaise: Long?, occurredAt: Long, transactions: List<TransactionEntity>,
                zone: ZoneId = ZoneId.systemDefault(),
                payee: String? = null): Meal? {
        if (amountPaise == null || amountPaise < MINIMUM_PAISE) return null
        if (!payee.isNullOrBlank() && nonMealPayee.containsMatchIn(payee) && !foodPayee.containsMatchIn(payee)) return null
        val local = Instant.ofEpochMilli(occurredAt).atZone(zone)
        val meal = Meal.entries.firstOrNull { local.toLocalTime() >= it.start && local.toLocalTime() < it.end } ?: return null
        val mealNote = Regex("""^${meal.label}(?:\s*[-–—:]\s*.+)?$""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        val alreadyConfirmed = transactions.any { tx ->
            tx.type == TransactionType.EXPENSE && tx.categoryId == "expense_food" &&
                Instant.ofEpochMilli(tx.occurredAtEpochMillis).atZone(zone).toLocalDate() == local.toLocalDate() &&
                mealNote.matches(tx.note.trim())
        }
        return meal.takeUnless { alreadyConfirmed }
    }
}
