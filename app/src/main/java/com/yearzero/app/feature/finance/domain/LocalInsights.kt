package com.yearzero.app.feature.finance.domain

import com.yearzero.app.feature.finance.data.BudgetEntity
import com.yearzero.app.feature.finance.data.CategoryEntity
import com.yearzero.app.feature.finance.data.RecurringBillEntity
import com.yearzero.app.feature.finance.data.SavingsGoalEntity
import com.yearzero.app.feature.finance.data.TransactionEntity
import com.yearzero.app.feature.finance.data.TransactionType
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt

/** Derived entirely from the local ledger; estimates are informational. */
object LocalInsights {
    fun messages(transactions: List<TransactionEntity>, budgets: List<BudgetEntity>,
                 categories: List<CategoryEntity>, bills: List<RecurringBillEntity>,
                 goals: List<SavingsGoalEntity>, now: LocalDate = LocalDate.now()): List<String> {
        val month = YearMonth.from(now)
        val zone = ZoneId.systemDefault()
        fun inMonth(tx: TransactionEntity, target: YearMonth) =
            YearMonth.from(Instant.ofEpochMilli(tx.occurredAtEpochMillis).atZone(zone)) == target
        val current = transactions.filter { inMonth(it, month) }
        val previous = transactions.filter { inMonth(it, month.minusMonths(1)) }
        val income = current.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPaise }
        val expense = current.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPaise }
        val notes = mutableListOf<String>()
        budgets.filter { it.yearMonth == month.toString() && it.limitPaise > 0L }.forEach { budget ->
            val spent = current.filter { it.type == TransactionType.EXPENSE && it.categoryId == budget.categoryId }
                .sumOf { it.amountPaise }
            val projected = spent.toDouble() * month.lengthOfMonth() / now.dayOfMonth.coerceAtLeast(1)
            if (projected > budget.limitPaise) {
                val excess = ((projected / budget.limitPaise - 1.0) * 100).roundToInt()
                val label = categories.firstOrNull { it.id == budget.categoryId }?.name ?: "a category"
                notes += "$label may finish $excess% over budget at this pace."
            }
        }
        fun savingsRate(items: List<TransactionEntity>): Int? {
            val earned = items.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPaise }
            if (earned <= 0) return null
            val spent = items.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPaise }
            return ((earned - spent).toDouble() * 100 / earned).roundToInt()
        }
        val currentRate = savingsRate(current)
        val previousRate = savingsRate(previous)
        if (currentRate != null && previousRate != null)
            notes += "Savings rate: $currentRate% this month, $previousRate% last month."
        val debtBills = bills.filter { it.isActive && Regex("""\b(?:emi|loan|credit card|card bill)\b""",
            RegexOption.IGNORE_CASE).containsMatchIn(it.name) }.sumOf { it.amountPaise }
        if (income > 0L && debtBills > 0L)
            notes += "Scheduled debt payments are ${((debtBills.toDouble() / income) * 100).roundToInt()}% of this month's income."
        goals.filter { !it.isArchived && it.targetDateEpochMillis != null && it.currentPaise < it.targetPaise }
            .forEach { goal ->
                val deadline = Instant.ofEpochMilli(goal.targetDateEpochMillis!!).atZone(zone).toLocalDate()
                val monthsLeft = java.time.temporal.ChronoUnit.MONTHS.between(month, YearMonth.from(deadline)) + 1
                if (monthsLeft > 0) {
                    val required = (goal.targetPaise - goal.currentPaise) / monthsLeft
                    val monthlySurplus = (income - expense).coerceAtLeast(0L)
                    if (required > monthlySurplus)
                        notes += "${goal.name} needs about ${MoneyMath.format(required)} per month to reach its target date."
                }
            }
        return notes
    }
}
