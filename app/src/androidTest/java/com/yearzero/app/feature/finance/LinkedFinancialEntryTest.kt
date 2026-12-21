package com.yearzero.app.feature.finance

import com.yearzero.app.feature.finance.capture.CaptureRepository
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yearzero.app.feature.finance.data.AssetType
import com.yearzero.app.feature.finance.data.LiabilityType
import com.yearzero.app.core.database.YearZeroDatabase
import com.yearzero.app.feature.finance.data.PendingUpiEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LinkedFinancialEntryTest {
    @Test fun investmentAndDebtLinksSurviveEditDeleteAndUndo() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext,
            YearZeroDatabase::class.java).build()
        try {
            val repo = FinanceRepository(db)
            val capture = CaptureRepository(db, repo)
            repo.initialize()
            val bankId = repo.accounts.first().first { it.name == "Bank / UPI" }.id
            repo.saveAsset("Fund", AssetType.INVESTMENT, "100")
            repo.saveLiability("Loan", LiabilityType.LOAN, "500")
            val assetId = repo.assets.first().single().id
            val liabilityId = repo.liabilities.first().single().id
            val investment = PendingUpiEntity("sip-test", "sms", 5000L, null, 1L, purposeHint = "INVESTMENT")
            capture.enqueueUpi(investment)
            assertEquals(InsertResult.Inserted, capture.confirmPendingUpi(investment.id, "50", bankId,
                "expense_investment", "SIP", linkedAssetId = assetId))
            var transaction = repo.transactions.first().single()
            assertEquals(15000L, repo.assets.first().single().valuePaise)
            repo.updateTransaction(transaction, "60", bankId, "expense_investment", null, "SIP")
            transaction = repo.transactions.first().single()
            assertEquals(16000L, repo.assets.first().single().valuePaise)
            repo.deleteTransaction(transaction)
            assertEquals(10000L, repo.assets.first().single().valuePaise)
            repo.restoreTransaction(transaction)
            assertEquals(16000L, repo.assets.first().single().valuePaise)

            val debt = PendingUpiEntity("emi-test", "sms", 8000L, null, 200_000L, purposeHint = "DEBT")
            capture.enqueueUpi(debt)
            assertEquals(InsertResult.Inserted, capture.confirmPendingUpi(debt.id, "80", bankId,
                "expense_debt_payment", "EMI", linkedLiabilityId = liabilityId, principalText = "65"))
            val debtTx = repo.transactions.first().first { it.externalReferenceHash == debt.id }
            assertEquals(43500L, repo.liabilities.first().single().balancePaise)
            repo.deleteTransaction(debtTx)
            assertEquals(50000L, repo.liabilities.first().single().balancePaise)
            repo.restoreTransaction(debtTx)
            assertEquals(43500L, repo.liabilities.first().single().balancePaise)
        } finally { db.close() }
    }
}
