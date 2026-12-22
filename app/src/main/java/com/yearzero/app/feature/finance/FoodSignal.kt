package com.yearzero.app.feature.finance

import com.yearzero.app.feature.finance.data.TransactionDao
import com.yearzero.app.feature.finance.domain.MealSuggestions
import kotlinx.coroutines.flow.Flow

/**
 * All that Health and Nila may read from the Vault: when a meal was bought out (the Food category,
 * at least the meal minimum). Amounts and merchants stay behind the Vault lock.
 */
class FoodSignal(private val transactions: TransactionDao) {

    /** Meals bought in [fromMillis, toMillis), or null while the Vault holds no records at all. */
    suspend fun mealsBought(fromMillis: Long, toMillis: Long): Int? =
        if (!transactions.hasAny()) null
        else transactions.foodTimes(fromMillis, toMillis, MealSuggestions.MINIMUM_PAISE).size

    /** When each meal since [fromMillis] was bought. */
    fun observeMealTimes(fromMillis: Long): Flow<List<Long>> =
        transactions.observeFoodTimes(fromMillis, MealSuggestions.MINIMUM_PAISE)
}
