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

@RunWith(AndroidJUnit4::class)
class TransactionChangesTest {
    @Test fun editsIncomeExpenseAndTransferWithoutLosingIdentity() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, YearZeroDatabase::class.java).build()
        try {
            val repo = FinanceRepository(db)
            val capture = CaptureRepository(db, repo)
            repo.initialize()
            val accounts = repo.accounts.first()
            val bank = accounts.first { it.name == "Bank / UPI" }
            val cash = accounts.first { it.name == "Cash" }
            repo.addTransaction(TransactionType.INCOME, "1000", bank.id, "income_salary", null, "Pay")
            repo.addTransaction(TransactionType.EXPENSE, "100", bank.id, "expense_food", null, "Lunch")
            repo.addTransaction(TransactionType.TRANSFER, "200", bank.id, null, cash.id, "Cash withdrawal")
            val original = repo.transactions.first()
            val income = original.single { it.type == TransactionType.INCOME }
            val expense = original.single { it.type == TransactionType.EXPENSE }
            val transfer = original.single { it.type == TransactionType.TRANSFER }
            repo.updateTransaction(income, "1200", bank.id, "income_salary", null, "Corrected pay")
            repo.updateTransaction(expense, "150", cash.id, "expense_shopping", null, "Corrected category")
            repo.updateTransaction(transfer, "250", bank.id, null, cash.id, "Corrected transfer")
            val edited = repo.transactions.first()
            assertEquals(95000L, MoneyMath.accountBalance(bank, edited))
            assertEquals(10000L, MoneyMath.accountBalance(cash, edited))
            edited.forEach { tx ->
                val before = original.single { it.id == tx.id }
                assertEquals(before.type, tx.type)
                assertEquals(before.occurredAtEpochMillis, tx.occurredAtEpochMillis)
                assertEquals(before.createdAtEpochMillis, tx.createdAtEpochMillis)
                assertEquals(before.source, tx.source)
            }
        } finally { db.close() }
    }

    @Test fun staleEditsAndInvalidFieldsCannotOverwriteTheLedger() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, YearZeroDatabase::class.java).build()
        try {
            val repo = FinanceRepository(db)
            val capture = CaptureRepository(db, repo)
            repo.initialize()
            val bank = repo.accounts.first().first { it.name == "Bank / UPI" }
            repo.addTransaction(TransactionType.EXPENSE, "75", bank.id, "expense_food", null, "Original")
            val original = repo.transactions.first().single()
            assertTrue(runCatching { repo.updateTransaction(original, "0", bank.id, "expense_food", null, "Bad") }.isFailure)
            assertTrue(runCatching { repo.updateTransaction(original, "80", "missing", "expense_food", null, "Bad") }.isFailure)
            assertTrue(runCatching { repo.updateTransaction(original, "80", bank.id, "income_salary", null, "Bad") }.isFailure)
            assertEquals(original, repo.transactions.first().single())
            repo.updateTransaction(original, "80", bank.id, "expense_food", null, "Updated")
            val updated = repo.transactions.first().single()
            assertTrue(runCatching { repo.updateTransaction(original, "90", bank.id, "expense_food", null, "Stale") }.isFailure)
            assertTrue(runCatching { repo.deleteTransaction(original) }.isFailure)
            assertEquals(updated, repo.transactions.first().single())
            repo.deleteTransaction(updated)
            repo.restoreTransaction(updated)
            assertTrue(runCatching { repo.restoreTransaction(updated) }.isFailure)
            assertEquals(updated, repo.transactions.first().single())
        } finally { db.close() }
    }

    @Test fun capturedPaymentDeleteUndoAndRetryDoNotCreateDuplicates() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, YearZeroDatabase::class.java).build()
        try {
            val repo = FinanceRepository(db)
            val capture = CaptureRepository(db, repo)
            repo.initialize()
            val bank = repo.accounts.first().first { it.name == "Bank / UPI" }
            val pending = PendingUpiEntity("capture-edit-test", "com.google.android.apps.nbu.paisa.user", 7600L,
                "Test Cafe", System.currentTimeMillis(), createdAtEpochMillis = 1L)
            capture.enqueueUpi(pending)
            capture.confirmPendingUpi(pending.id, "76", bank.id, "expense_food", "Lunch")
            capture.purgeOldProcessed()
            assertNull(db.pendingUpi().get(pending.id))
            val original = repo.transactions.first().single()
            repo.updateTransaction(original, "78", bank.id, "expense_shopping", null, "Corrected")
            val edited = repo.transactions.first().single()
            assertEquals(original.externalReferenceHash, edited.externalReferenceHash)
            repo.deleteTransaction(edited)
            assertFalse(capture.enqueueUpi(pending))
            assertTrue(repo.transactions.first().isEmpty())
            repo.restoreTransaction(edited)
            assertEquals(edited, repo.transactions.first().single())
            assertFalse(capture.enqueueUpi(pending))
            assertTrue(capture.pendingUpi.first().isEmpty())
        } finally { db.close() }
    }
}
