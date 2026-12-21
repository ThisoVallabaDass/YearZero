package com.yearzero.app.feature.finance

import com.yearzero.app.feature.finance.capture.CaptureRepository
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yearzero.app.core.database.YearZeroDatabase
import com.yearzero.app.feature.finance.data.PendingUpiEntity
import com.yearzero.app.feature.finance.data.TransactionType
import com.yearzero.app.feature.finance.domain.MoneyMath
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class LedgerSmokeTest {
    @Test fun manualAndUpiFlowsUpdateBalances() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, YearZeroDatabase::class.java).build()
        try {
            val repository = FinanceRepository(db)
            val capture = CaptureRepository(db, repository)
            repository.initialize()
            val accounts = repository.accounts.first()
            val bank = accounts.first { it.name == "Bank / UPI" }
            val cash = accounts.first { it.name == "Cash" }
            repository.saveAccount(bank.name, bank.type, "1000", bank)
            val categories = repository.categories.first()
            val expense = categories.first { it.id == "expense_food" }.id
            val income = categories.first { it.id == "income_salary" }.id
            assertEquals(InsertResult.Inserted, repository.addTransaction(TransactionType.EXPENSE, "150", bank.id, expense, null, "Food"))
            assertEquals(InsertResult.Inserted, repository.addTransaction(TransactionType.INCOME, "500", bank.id, income, null, "Salary"))
            assertEquals(InsertResult.Inserted, repository.addTransaction(TransactionType.TRANSFER, "200", bank.id, null, cash.id, "Cash"))
            var transactions = repository.transactions.first()
            assertEquals(115000L, MoneyMath.accountBalance(bank.copy(openingBalancePaise = 100000L), transactions))
            assertEquals(20000L, MoneyMath.accountBalance(cash, transactions))

            val pending = PendingUpiEntity(UUID.randomUUID().toString(), "com.google.android.apps.nbu.paisa.user", 12500L,
                "Sample Canteen", System.currentTimeMillis())
            capture.enqueueUpi(pending)
            assertEquals(1, capture.pendingUpi.first().size)
            assertEquals(InsertResult.Inserted, capture.confirmPendingUpi(pending.id, "125", bank.id, expense, "Canteen"))
            assertTrue(capture.pendingUpi.first().isEmpty())
            transactions = repository.transactions.first()
            assertEquals(102500L, MoneyMath.accountBalance(bank.copy(openingBalancePaise = 100000L), transactions))
            assertTrue(runCatching { capture.confirmPendingUpi(pending.id, "125", bank.id, expense, "Canteen") }.isFailure)
        } finally { db.close() }
    }

    @Test fun confirmedPaymentIsNotRecreatedAfterInboxCleanup() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, YearZeroDatabase::class.java).build()
        try {
            val repository = FinanceRepository(db)
            val capture = CaptureRepository(db, repository)
            repository.initialize()
            val bank = repository.accounts.first().first { it.name == "Bank / UPI" }
            val pending = PendingUpiEntity("old-confirmed-payment", "com.google.android.apps.nbu.paisa.user",
                7600L, "Test Canteen", System.currentTimeMillis(), createdAtEpochMillis = 1L)
            assertTrue(capture.enqueueUpi(pending))
            assertEquals(InsertResult.Inserted,
                capture.confirmPendingUpi(pending.id, "76", bank.id, "expense_food", "Lunch"))
            capture.purgeOldProcessed()
            assertNull(db.pendingUpi().get(pending.id))
            assertFalse(capture.enqueueUpi(pending))
            assertTrue(capture.pendingUpi.first().isEmpty())
            assertEquals(1, repository.transactions.first().size)
        } finally { db.close() }
    }
}
