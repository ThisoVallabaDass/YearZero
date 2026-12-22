package com.yearzero.app.feature.finance

import com.yearzero.app.feature.finance.domain.MoneyMath
import com.yearzero.app.feature.finance.data.AccountEntity
import com.yearzero.app.feature.finance.data.AccountType
import com.yearzero.app.feature.finance.data.TransactionEntity
import com.yearzero.app.feature.finance.data.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class MoneyMathTest {
    @Test
    fun negativeAmountsPutTheMinusBeforeTheRupeeSign() {
        // Digit grouping differs between the JVM and Android, so only small amounts are compared.
        assertEquals("₹180.50", MoneyMath.format(18_050))
        assertEquals("−₹180.00", MoneyMath.format(-18_000))
        assertEquals("₹0.00", MoneyMath.format(0))
    }

    @Test fun parsesExactPaise() {
        assertEquals(12995L, MoneyMath.parsePaise("129.95"))
        assertEquals(100000L, MoneyMath.parsePaise("₹1,000"))
        assertEquals(0L, MoneyMath.parsePaise("0", allowZero = true))
    }

    @Test fun disallowsFractionalPaise() {
        assertThrows(IllegalArgumentException::class.java) { MoneyMath.parsePaise("1.005") }
        assertThrows(IllegalArgumentException::class.java) { MoneyMath.parsePaise("0") }
    }

    @Test fun transfersDoNotCreateIncomeOrExpense() {
        val bank = AccountEntity("bank", "Bank", AccountType.BANK, 100000)
        val cash = AccountEntity("cash", "Cash", AccountType.CASH, 10000)
        val transfer = TransactionEntity(
            "t1", TransactionType.TRANSFER, 25000, "bank", destinationAccountId = "cash"
        )
        val expense = TransactionEntity(
            "t2", TransactionType.EXPENSE, 5000, "cash", categoryId = "expense_food"
        )
        val transactions = listOf(transfer, expense)
        assertEquals(75000L, MoneyMath.accountBalance(bank, transactions))
        assertEquals(30000L, MoneyMath.accountBalance(cash, transactions))
        assertEquals(105000L, MoneyMath.accountBalance(bank, transactions) + MoneyMath.accountBalance(cash, transactions))
    }
}
