package com.yearzero.app.feature.finance

import com.yearzero.app.feature.finance.domain.LocalInsights
import com.yearzero.app.feature.finance.data.BudgetEntity
import com.yearzero.app.feature.finance.data.CategoryEntity
import com.yearzero.app.feature.finance.data.CategoryType
import com.yearzero.app.feature.finance.data.TransactionEntity
import com.yearzero.app.feature.finance.data.TransactionType
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalInsightsTest {
    @Test fun projectsCategoryBudgetFromElapsedMonth() {
        val date = LocalDate.of(2026, 11, 15)
        val spent = TransactionEntity("tx", TransactionType.EXPENSE, 60000, "bank", categoryId = "food",
            occurredAtEpochMillis = date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
        val notes = LocalInsights.messages(listOf(spent), listOf(BudgetEntity("budget", "food", 100000, "2026-11")),
            listOf(CategoryEntity("food", "Food", CategoryType.EXPENSE, "🍽")), emptyList(), emptyList(), date)
        assertTrue(notes.any { it.contains("Food") && it.contains("over budget") })
    }
}
