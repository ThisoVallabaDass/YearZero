package com.yearzero.app.feature.finance.domain

import com.yearzero.app.feature.finance.data.AccountEntity
import com.yearzero.app.feature.finance.data.CategoryEntity
import com.yearzero.app.feature.finance.data.TransactionEntity
import com.yearzero.app.feature.finance.data.TransactionType
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId

/** Expenses up to [maxPaise] are saved under [categoryId] without asking. */
data class SmallTicketRule(val maxPaise: Long, val categoryId: String)

/** Favors recent spending in this part of the day, then all-time frequency. */
fun rankQuickCategories(categories: List<CategoryEntity>, transactions: List<TransactionEntity>,
                        nowMillis: Long = System.currentTimeMillis()): List<CategoryEntity> {
    val zone = ZoneId.systemDefault()
    val hour = Instant.ofEpochMilli(nowMillis).atZone(zone).hour
    val scores = mutableMapOf<String, Int>()
    transactions.asSequence().filter { it.type == TransactionType.EXPENSE }.forEach { item ->
        val id = item.categoryId ?: return@forEach
        val itemHour = Instant.ofEpochMilli(item.occurredAtEpochMillis).atZone(zone).hour
        val sameDayPart = itemHour / 4 == hour / 4
        val recent = nowMillis - item.occurredAtEpochMillis in 0..(30L * 24 * 60 * 60 * 1000)
        scores[id] = (scores[id] ?: 0) + 1 + (if (sameDayPart) 2 else 0) + (if (recent) 2 else 0)
    }
    return categories.sortedWith(compareByDescending<CategoryEntity> { scores[it.id] ?: 0 }.thenBy { it.name })
}

/** A spreadsheet copy of the ledger, with names and rupees so it reads on its own. */
object CsvExport {
    fun of(transactions: List<TransactionEntity>, accounts: List<AccountEntity>, categories: List<CategoryEntity>,
           zone: ZoneId = ZoneId.systemDefault()): String {
        val accountNames = accounts.associate { it.id to it.name }
        val categoryNames = categories.associate { it.id to it.name }
        return buildString {
            append("date,time,type,amount,account,to_account,category,note,source,id\n")
            transactions.sortedByDescending { it.occurredAtEpochMillis }.forEach { tx ->
                val at = Instant.ofEpochMilli(tx.occurredAtEpochMillis).atZone(zone)
                append(listOf(
                    at.toLocalDate().toString(), "%02d:%02d".format(at.hour, at.minute), tx.type.name,
                    BigDecimal.valueOf(tx.amountPaise, 2).toPlainString(), accountNames[tx.accountId] ?: tx.accountId,
                    tx.destinationAccountId?.let { accountNames[it] ?: it }.orEmpty(),
                    tx.categoryId?.let { categoryNames[it] ?: it }.orEmpty(), tx.note, tx.source.name, tx.id
                ).joinToString(",") { cell(it) }).append('\n')
            }
        }
    }

    /** Quoted, and a leading =, +, - or @ is defused so a spreadsheet never runs a note as a formula. */
    fun cell(value: String): String {
        val safe = if (value.trimStart().firstOrNull() in listOf('=', '+', '-', '@')) "'$value" else value
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }
}
