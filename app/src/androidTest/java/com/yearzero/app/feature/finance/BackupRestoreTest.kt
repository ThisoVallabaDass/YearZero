package com.yearzero.app.feature.finance

import android.content.Context
import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yearzero.app.core.database.YearZeroDatabase
import com.yearzero.app.feature.finance.backup.BackupCodec
import com.yearzero.app.feature.finance.backup.BackupRepository
import com.yearzero.app.feature.finance.backup.RestoreSummary
import com.yearzero.app.feature.finance.capture.CaptureProcessor
import com.yearzero.app.feature.finance.capture.CaptureOutcome
import com.yearzero.app.feature.finance.capture.CaptureRepository
import com.yearzero.app.feature.finance.data.PendingUpiEntity
import com.yearzero.app.feature.finance.data.TransactionType
import com.yearzero.app.feature.finance.domain.MoneyMath
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Runs on the PC emulator only; it clears the Vault's settings. */
@RunWith(AndroidJUnit4::class)
class BackupRestoreTest {
    @get:Rule val migrations = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), YearZeroDatabase::class.java)

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var db: YearZeroDatabase
    private lateinit var prefs: FinancePreferences
    private lateinit var ledger: FinanceRepository
    private lateinit var capture: CaptureRepository
    private lateinit var backups: BackupRepository

    @Before fun open() {
        context.getSharedPreferences("finance", Context.MODE_PRIVATE).edit().clear().commit()
        db = Room.inMemoryDatabaseBuilder(context, YearZeroDatabase::class.java).build()
        prefs = FinancePreferences(context)
        ledger = FinanceRepository(db)
        capture = CaptureRepository(db, ledger)
        backups = BackupRepository(db, prefs)
    }

    @After fun close() = db.close()

    private fun rows(vararg rows: JSONObject) = JSONArray(rows.toList())
    private fun row(vararg values: Pair<String, Any?>) = JSONObject().apply { values.forEach { (k, v) -> put(k, v ?: JSONObject.NULL) } }

    /** Built with org.json, the library Money OS writes its backups with. */
    private fun moneyOsBackup(version: Int, categoryOfPayment: String = "expense_food"): JSONObject = JSONObject().apply {
        put("schemaVersion", version)
        put("accounts", rows(
            row("id" to "bank", "name" to "Axis / UPI", "type" to "BANK", "openingBalancePaise" to 100_000L, "currencyCode" to "INR", "isArchived" to 0L, "createdAtEpochMillis" to 1L),
            row("id" to "cash", "name" to "Cash", "type" to "CASH", "openingBalancePaise" to 0L, "currencyCode" to "INR", "isArchived" to 0L, "createdAtEpochMillis" to 1L)))
        put("categories", rows(
            row("id" to "expense_food", "name" to "Food", "type" to "EXPENSE", "emoji" to "🍜", "isSystem" to 1L),
            row("id" to "expense_other", "name" to "Other", "type" to "EXPENSE", "emoji" to "📦", "isSystem" to 1L)))
        put("savings_goals", rows(row("id" to "g", "name" to "Trip", "targetPaise" to 500_000L, "currentPaise" to 1_000L, "targetDateEpochMillis" to null, "isArchived" to 0L)))
        put("assets", rows(row("id" to "fund", "name" to "Fund", "type" to "INVESTMENT", "valuePaise" to 7_000L, "updatedAtEpochMillis" to 1L)))
        put("liabilities", rows())
        val payment = row("id" to "t1", "type" to "EXPENSE", "amountPaise" to 12_550L, "accountId" to "bank", "destinationAccountId" to null,
            "categoryId" to categoryOfPayment, "note" to "Paid to Ravi Tea Stall", "occurredAtEpochMillis" to 1_000L, "createdAtEpochMillis" to 1_000L,
            "source" to "UPI_NOTIFICATION", "externalReferenceHash" to "known-payment")
        val transfer = row("id" to "t2", "type" to "TRANSFER", "amountPaise" to 20_000L, "accountId" to "bank", "destinationAccountId" to "cash",
            "categoryId" to null, "note" to "", "occurredAtEpochMillis" to 2_000L, "createdAtEpochMillis" to 2_000L, "source" to "MANUAL", "externalReferenceHash" to null)
        if (version >= 7) listOf(payment, transfer).forEach { it.put("linkedAssetId", JSONObject.NULL).put("linkedLiabilityId", JSONObject.NULL).put("principalPaise", 0L) }
        put("transactions", rows(payment, transfer))
        val waiting = row("id" to "p1", "sourcePackage" to "com.google.android.apps.messaging", "amountPaise" to 5_000L, "payee" to null,
            "occurredAtEpochMillis" to 3_000L, "createdAtEpochMillis" to 3_000L, "status" to "PENDING")
        if (version >= 5) waiting.put("type", "EXPENSE")
        if (version >= 6) waiting.put("bankBalancePaise", 60_000L).put("purposeHint", JSONObject.NULL)
        put("pending_upi", rows(waiting))
        put("budgets", rows(row("id" to "b", "categoryId" to "expense_food", "limitPaise" to 300_000L, "yearMonth" to "2026-12")))
        put("goal_contributions", rows(row("id" to "c", "goalId" to "g", "amountPaise" to 1_000L, "occurredAtEpochMillis" to 1L)))
        put("recurring_bills", rows(row("id" to "r", "name" to "Rent", "amountPaise" to 900_000L, "accountId" to "bank", "categoryId" to "expense_other",
            "dayOfMonth" to 1L, "nextDueEpochMillis" to 1L, "isActive" to 1L)))
        put("net_worth_snapshots", rows(row("id" to "n", "yearMonth" to "2026-11", "netWorthPaise" to -5L)))
        if (version >= 6) put("balance_checkpoints", rows(row("id" to "k", "accountId" to "bank", "balancePaise" to 67_450L, "observedAtEpochMillis" to 2_500L, "sourceHash" to "h")))
    }

    private fun seal(json: JSONObject) = BackupCodec.encrypt(json.toString().toByteArray(), PASS)

    @Test fun everySupportedMoneyOsVersionRestores() = runBlocking {
        for (version in 4..7) {
            ledger.initialize()
            assertEquals(RestoreSummary(2, 2, 1, 4), backups.restore(seal(moneyOsBackup(version)), PASS))
            val transactions = ledger.transactions.first()
            val accounts = ledger.accounts.first().associateBy { it.id }
            assertEquals("Axis / UPI", accounts.getValue("bank").name)
            assertEquals(67_450L, MoneyMath.accountBalance(accounts.getValue("bank"), transactions))
            assertEquals(20_000L, MoneyMath.accountBalance(accounts.getValue("cash"), transactions))
            assertEquals(TransactionType.EXPENSE, capture.pendingUpi.first().single().type)
            assertEquals(1, ledger.dueBills().size)
            assertEquals(if (version >= 6) 1 else 0, ledger.balanceCheckpoints.first().size)
            // A payment Money OS already recorded is not detected again.
            assertTrue(!capture.enqueueUpi(PendingUpiEntity("known-payment", "x", 12_550L, null, 1_000L)))
            assertEquals("expense_food", prefs.learnedCategory("RAVI TEA STALL 99"))
        }
    }

    @Test fun ownBackupReturnsTheSameLedger() = runBlocking {
        backups.restore(seal(moneyOsBackup(7)), PASS)
        val before = ledger.transactions.first() to ledger.bills.first()
        val blob = backups.export("another passphrase")
        ledger.deleteTransaction(ledger.transactions.first().first { it.id == "t2" })
        backups.restore(blob, "another passphrase")
        assertEquals(before, ledger.transactions.first() to ledger.bills.first())
    }

    @Test fun aFailedRestoreChangesNothing() = runBlocking {
        backups.restore(seal(moneyOsBackup(7)), PASS)
        val before = ledger.transactions.first()
        val unknownColumn = moneyOsBackup(7).apply { getJSONArray("budgets").getJSONObject(0).put("x` TEXT); --", 1L) }
        val missingColumn = moneyOsBackup(7).apply { getJSONArray("recurring_bills").getJSONObject(0).remove("name") }
        val orphan = moneyOsBackup(7, categoryOfPayment = "no_such_category")
        listOf(unknownColumn, missingColumn, orphan).forEach { broken ->
            assertTrue(runCatching { backups.restore(seal(broken), PASS) }.exceptionOrNull() is IllegalArgumentException)
        }
        assertTrue(runCatching { backups.restore(seal(moneyOsBackup(7)), "the wrong passphrase") }.exceptionOrNull() is IllegalArgumentException)
        assertEquals(before, ledger.transactions.first())
    }

    @Test fun knownMerchantsAreBookedToTheChosenAccountAndOthersWait() = runBlocking {
        backups.restore(seal(moneyOsBackup(7)), PASS)
        prefs.defaultAccountId = "cash"
        val processor = CaptureProcessor(context, ledger, capture, prefs)
        assertEquals(CaptureOutcome.CAPTURED, processor.payment(PendingUpiEntity("new1", "x", 4_000L, "Ravi Tea Stall", 900_000L)))
        assertEquals(CaptureOutcome.CAPTURED, processor.payment(PendingUpiEntity("new2", "x", 4_100L, "Someone New", 900_000L)))
        assertEquals(CaptureOutcome.ALREADY_IN_REVIEW, processor.payment(PendingUpiEntity("new1", "x", 4_000L, "Ravi Tea Stall", 900_000L)))
        val saved = ledger.transactions.first().single { it.externalReferenceHash == "new1" }
        assertEquals("cash" to "expense_food", saved.accountId to saved.categoryId)
        assertEquals(setOf("p1", "new2"), capture.pendingUpi.first().map { it.id }.toSet())
        assertNull(processor.bankMessage("VM-INDBNK-S", "Your OTP is 123456", 900_000L))
    }

    @Test fun aStoppedBillIsNoLongerDue() = runBlocking {
        backups.restore(seal(moneyOsBackup(7)), PASS)
        ledger.stopBill("r")
        assertTrue(ledger.dueBills().isEmpty())
    }

    @Test fun versionFourDatabaseGainsTheVault() {
        migrations.createDatabase(NAME, 4).use { old ->
            old.execSQL("INSERT INTO water_intake (day_cycle_id, amount_ml, logged_at_millis) SELECT 1, 250, 5 WHERE 0")
        }
        migrations.runMigrationsAndValidate(NAME, 5, true).use { migrated ->
            migrated.query("SELECT COUNT(*) FROM transactions").use { it.moveToFirst(); assertEquals(0, it.getInt(0)) }
        }
    }

    @Test fun droppingTriggerWordsKeepsTheStreakHistory() {
        migrations.createDatabase(NAME, 6).use { old ->
            old.execSQL("INSERT INTO trigger_keywords (phrase) VALUES ('reels')")
            old.execSQL("INSERT INTO impulse_events (day_cycle_id, occurred_at_millis, outcome) VALUES (NULL, 5, 'REDIRECTED')")
        }
        migrations.runMigrationsAndValidate(NAME, 7, true).use { migrated ->
            migrated.query("SELECT outcome FROM impulse_events").use { it.moveToFirst(); assertEquals("REDIRECTED", it.getString(0)) }
        }
    }

    private companion object {
        const val PASS = "money os passphrase"
        const val NAME = "migration-test"
    }
}
