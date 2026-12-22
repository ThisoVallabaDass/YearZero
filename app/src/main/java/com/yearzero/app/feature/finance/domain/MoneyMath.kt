package com.yearzero.app.feature.finance.domain

import com.yearzero.app.feature.finance.data.AccountEntity
import com.yearzero.app.feature.finance.data.TransactionEntity
import com.yearzero.app.feature.finance.data.TransactionType
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

object MoneyMath {
    fun parsePaise(input: String, allowZero: Boolean = false): Long {
        val cleaned = input.trim().replace(",", "").removePrefix("₹").trim()
        require(cleaned.isNotEmpty()) { "Enter an amount." }
        val value = try { BigDecimal(cleaned) }
                    catch (_: NumberFormatException) { throw IllegalArgumentException("Enter a valid amount.") }
        require(value.signum() >= 0 && (allowZero || value.signum() > 0)) {
            "Amount must be ${if (allowZero) "zero or more" else "greater than zero"}."
        }
        val paise = try { value.movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).longValueExact() }
                    catch (_: ArithmeticException) { throw IllegalArgumentException("Use at most 2 decimals and a smaller amount.") }
        return paise
    }

    /** "₹1,234.50"; a negative amount puts its minus sign before the rupee sign: "−₹180.00". */
    fun format(paise: Long): String = (if (paise < 0) "−₹" else "₹") + NumberFormat.getNumberInstance(
        Locale.forLanguageTag("en-IN")
    ).apply {
        minimumFractionDigits = 2
        maximumFractionDigits = 2
    }.format(BigDecimal.valueOf(paise, 2).abs())

    fun accountBalance(account: AccountEntity, transactions: List<TransactionEntity>): Long {
        var total = account.openingBalancePaise
        transactions.forEach { tx ->
            when (tx.type) {
                TransactionType.INCOME -> if (tx.accountId == account.id) total = Math.addExact(total, tx.amountPaise)
                TransactionType.EXPENSE -> if (tx.accountId == account.id) total = Math.subtractExact(total, tx.amountPaise)
                TransactionType.TRANSFER -> {
                    if (tx.accountId == account.id) total = Math.subtractExact(total, tx.amountPaise)
                    if (tx.destinationAccountId == account.id) total = Math.addExact(total, tx.amountPaise)
                }
            }
        }
        return total
    }

    fun isThisMonth(epochMillis: Long, now: YearMonth = YearMonth.now(), zone: ZoneId = ZoneId.systemDefault()): Boolean =
        YearMonth.from(Instant.ofEpochMilli(epochMillis).atZone(zone)) == now
}
