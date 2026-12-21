package com.yearzero.app.feature.finance

import com.yearzero.app.feature.finance.data.TransactionEntity
import com.yearzero.app.feature.finance.data.TransactionType
import com.yearzero.app.feature.finance.domain.Meal
import com.yearzero.app.feature.finance.domain.MealSuggestions
import java.time.LocalDateTime
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class MealSuggestionsTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(day: Int, hour: Int, minute: Int = 0) = LocalDateTime.of(2026, 11, day, hour, minute).atZone(zone).toInstant().toEpochMilli()
    private fun recorded(note: String, day: Int = 8, category: String = "expense_food") = TransactionEntity(
        id = "tx", type = TransactionType.EXPENSE, amountPaise = 10000, accountId = "bank", categoryId = category,
        note = note, occurredAtEpochMillis = at(day, 8, 30))
    @Test fun amountAndTimeBoundaries() {
        assertNull(MealSuggestions.suggest(-5000, at(8, 8), emptyList(), zone = zone))
        assertNull(MealSuggestions.suggest(0, at(8, 8), emptyList(), zone = zone))
        assertNull(MealSuggestions.suggest(2000, at(8, 8), emptyList(), zone = zone))
        assertNull(MealSuggestions.suggest(4999, at(8, 8), emptyList(), zone = zone))
        assertNull(MealSuggestions.suggest(null, at(8, 8), emptyList(), zone = zone))
        assertNull(MealSuggestions.suggest(5000, at(8, 7, 59), emptyList(), zone = zone))
        assertEquals(Meal.BREAKFAST, MealSuggestions.suggest(5000, at(8, 8), emptyList(), zone = zone))
        assertEquals(Meal.BREAKFAST, MealSuggestions.suggest(5000, at(8, 9, 59), emptyList(), zone = zone))
        assertNull(MealSuggestions.suggest(5000, at(8, 10), emptyList(), zone = zone))
        assertNull(MealSuggestions.suggest(5000, at(8, 11, 59), emptyList(), zone = zone))
        assertEquals(Meal.LUNCH, MealSuggestions.suggest(5000, at(8, 12), emptyList(), zone = zone))
        assertEquals(Meal.LUNCH, MealSuggestions.suggest(5000, at(8, 14, 59), emptyList(), zone = zone))
        assertNull(MealSuggestions.suggest(5000, at(8, 15), emptyList(), zone = zone))
        assertNull(MealSuggestions.suggest(5000, at(8, 18, 59), emptyList(), zone = zone))
        assertEquals(Meal.DINNER, MealSuggestions.suggest(5000, at(8, 19), emptyList(), zone = zone))
        assertEquals(Meal.DINNER, MealSuggestions.suggest(5000, at(8, 21, 59), emptyList(), zone = zone))
        assertNull(MealSuggestions.suggest(5000, at(8, 22), emptyList(), zone = zone))
    }
    @Test fun onlyConfirmedMatchingMealOnSameDaySuppressesSuggestion() {
        assertNull(MealSuggestions.suggest(7000, at(8, 9), listOf(recorded("Breakfast")), zone = zone))
        assertEquals(Meal.BREAKFAST, MealSuggestions.suggest(7000, at(8, 9), listOf(recorded("Breakfast", 7)), zone = zone))
        assertEquals(Meal.BREAKFAST, MealSuggestions.suggest(7000, at(8, 9), listOf(recorded("Breakfast", category="expense_shopping")), zone = zone))
        assertEquals(Meal.BREAKFAST, MealSuggestions.suggest(7000, at(8, 9), listOf(recorded("Groceries")), zone = zone))
        assertEquals(Meal.LUNCH, MealSuggestions.suggest(7000, at(8, 12), listOf(recorded("Breakfast")), zone = zone))
    }
    @Test fun mealLabelsSurviveCaseWhitespaceAndReadableNoteSeparators() {
        listOf(" breakfast ", "Breakfast - Paid to Cafe", "Breakfast—Cafe", "Breakfast: Cafe",
            "Breakfast - Cafe\nWith a friend").forEach { note ->
            assertNull(note, MealSuggestions.suggest(7000, at(8, 9), listOf(recorded(note)), zone = zone))
        }
        assertEquals(Meal.BREAKFAST, MealSuggestions.suggest(7000, at(8, 9),
            listOf(recorded("Breakfast cereal for tomorrow")), zone = zone))
    }

    @Test fun incomeAndTransfersDoNotCountAsConfirmedMeals() {
        listOf(TransactionType.INCOME, TransactionType.TRANSFER).forEach { type ->
            assertEquals(Meal.BREAKFAST, MealSuggestions.suggest(7000, at(8, 9),
                listOf(recorded("Breakfast").copy(type = type)), zone = zone))
        }
    }

    @Test fun sameDayMeansLocalDayEvenWhenUtcDateDiffers() {
        // 00:15 and 08:15 IST are different UTC dates but the same local day.
        val earlyBreakfast = recorded("Breakfast").copy(occurredAtEpochMillis = at(8, 0, 15))
        assertNull(MealSuggestions.suggest(7000, at(8, 8, 15), listOf(earlyBreakfast), zone = zone))
        val yesterday = recorded("Breakfast").copy(occurredAtEpochMillis = at(7, 23, 59))
        assertEquals(Meal.BREAKFAST,
            MealSuggestions.suggest(7000, at(8, 8, 15), listOf(yesterday), zone = zone))
    }

    @Test fun clearNonMealMerchantsDoNotBecomeMealsBecauseOfTheClock() {
        listOf("ABC Petrol Pump", "City Pharmacy", "Electricity Board", "Metro", "Uber",
            "Airtel recharge", "Star Electronics", "Rent", "Express Toll").forEach { payee ->
            assertNull(payee, MealSuggestions.suggest(15000, at(8, 9), emptyList(), zone = zone, payee = payee))
        }
    }

    @Test fun merchantMatchingUsesWholeWordsAndKeepsFoodAndUnknownRecipientsEligible() {
        listOf("Parent Cafe", "Ola Kitchen", "Uber Eats", "Local Canteen", "Friend", "", null).forEach { payee ->
            assertEquals(payee, Meal.BREAKFAST,
                MealSuggestions.suggest(7000, at(8, 9), emptyList(), zone = zone, payee = payee))
        }
        // A restaurant name cannot override either the amount threshold or a completed meal.
        assertNull(MealSuggestions.suggest(2000, at(8, 9), emptyList(), zone = zone, payee = "Cafe"))
        assertNull(MealSuggestions.suggest(7000, at(8, 9), listOf(recorded("Breakfast")),
            zone = zone, payee = "Cafe"))
    }
}
