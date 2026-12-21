package com.yearzero.app.feature.finance.capture

import androidx.room.withTransaction
import com.yearzero.app.core.database.YearZeroDatabase
import com.yearzero.app.feature.finance.FinanceRepository
import com.yearzero.app.feature.finance.InsertResult
import com.yearzero.app.feature.finance.data.BalanceCheckpointEntity
import com.yearzero.app.feature.finance.data.CategoryType
import com.yearzero.app.feature.finance.data.PendingUpiEntity
import com.yearzero.app.feature.finance.data.PendingUpiStatus
import com.yearzero.app.feature.finance.data.TransactionEntity
import com.yearzero.app.feature.finance.data.TransactionSource
import com.yearzero.app.feature.finance.data.TransactionType
import com.yearzero.app.feature.finance.domain.MoneyMath
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/** The review inbox: detected payments wait here and only change a balance once confirmed. */
class CaptureRepository(private val db: YearZeroDatabase, private val ledger: FinanceRepository) {
    val pendingUpi: Flow<List<PendingUpiEntity>> = db.pendingUpi().observePending()

    /** Inserts a suggestion; no account balance is affected until explicitly confirmed. */
    suspend fun enqueueUpi(item: PendingUpiEntity): Boolean = db.withTransaction {
        // Confirmed ledger references outlive the 90-day processed-inbox cleanup.
        if (db.transactions().hasExternalReference(item.id)) return@withTransaction false
        val inserted = db.pendingUpi().insertIfAbsent(item) != -1L
        db.pendingUpi().purgeOldProcessed(System.currentTimeMillis() - 90L * 24 * 60 * 60 * 1000)
        inserted
    }

    /** Same atomic insertion path for the receiver, notification listener and manual SMS scan. */
    suspend fun enqueueBankSms(sender: String, body: String, time: Long, amountPaise: Long,
                               type: TransactionType = TransactionType.EXPENSE,
                               bankBalancePaise: Long? = null,
                               purposeHint: String? = null,
                               payee: String? = null): PendingUpiEntity? = db.withTransaction {
        val id = BankSmsIdentity.id(sender, body, time)
        val legacyId = BankSmsIdentity.legacyId(sender, body, time)
        val knownIds = setOf(id, legacyId, BankSmsIdentity.previousId(sender, body, time))
        if (knownIds.any { db.pendingUpi().get(it) != null || db.transactions().hasExternalReference(it) }) return@withTransaction null
        val item = PendingUpiEntity(id = id, sourcePackage = BankSmsIdentity.SOURCE,
            amountPaise = amountPaise, payee = payee?.take(60), occurredAtEpochMillis = time, type = type,
            bankBalancePaise = bankBalancePaise, purposeHint = purposeHint)
        if (db.pendingUpi().insertIfAbsent(item) == -1L) null else item
    }

    suspend fun purgeOldProcessed() {
        db.pendingUpi().purgeOldProcessed(System.currentTimeMillis() - 90L * 24 * 60 * 60 * 1000)
    }

    suspend fun dismissPendingUpi(id: String) {
        db.pendingUpi().setStatus(id, PendingUpiStatus.DISMISSED)
    }

    /** Atomic: a pending item can become an expense at most once. */
    suspend fun confirmPendingUpi(
        id: String, amountText: String, accountId: String, categoryId: String, note: String,
        saveAnyway: Boolean = false, linkedAssetId: String? = null,
        linkedLiabilityId: String? = null, principalText: String = "0"
    ): InsertResult {
        val paise = MoneyMath.parsePaise(amountText)
        require(note.length <= 300) { "Note must be 300 characters or less." }
        return db.withTransaction {
            val pending = db.pendingUpi().get(id)
            require(pending?.status == PendingUpiStatus.PENDING) { "Already reviewed or missing payment." }
            require(db.accounts().observeActive().first().any { it.id == accountId }) { "Select a valid account." }
            val categoryType = if (pending.type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
            require(db.categories().observeAll().first().any {
                it.id == categoryId && it.type == categoryType
            }) { "Select a category." }
            if (pending.type == TransactionType.EXPENSE && !saveAnyway)
                ledger.duplicate(accountId, paise, pending.occurredAtEpochMillis)?.let { return@withTransaction it }
            val assetLink = linkedAssetId.takeIf { pending.purposeHint == "INVESTMENT" }
            val liabilityLink = linkedLiabilityId.takeIf { pending.purposeHint == "DEBT" }
            val principal = if (liabilityLink != null) MoneyMath.parsePaise(principalText, allowZero = true) else 0L
            require(principal <= paise) { "Principal cannot exceed the payment." }
            if (assetLink != null) require(categoryId == "expense_investment") { "Choose Investment to link an asset." }
            if (liabilityLink != null) require(categoryId == "expense_debt_payment") { "Choose Debt payment to link a liability." }
            db.transactions().insert(
                TransactionEntity(
                    id = UUID.randomUUID().toString(),
                    type = pending.type,
                    amountPaise = paise,
                    accountId = accountId,
                    categoryId = categoryId,
                    note = note.trim(),
                    occurredAtEpochMillis = pending.occurredAtEpochMillis,
                    source = TransactionSource.UPI_NOTIFICATION,
                    externalReferenceHash = pending.id,
                    linkedAssetId = assetLink, linkedLiabilityId = liabilityLink, principalPaise = principal
                )
            )
            if (assetLink != null) {
                val asset = db.netWorth().observeAssets().first().firstOrNull { it.id == assetLink }
                    ?: throw IllegalArgumentException("Investment asset was not found.")
                db.netWorth().upsertAsset(asset.copy(valuePaise = Math.addExact(asset.valuePaise, paise)))
            }
            if (liabilityLink != null) {
                val liability = db.netWorth().observeLiabilities().first().firstOrNull { it.id == liabilityLink }
                    ?: throw IllegalArgumentException("Liability was not found.")
                require(principal <= liability.balancePaise) { "Principal exceeds the liability balance." }
                db.netWorth().upsertLiability(liability.copy(balancePaise = liability.balancePaise - principal))
            }
            check(db.pendingUpi().setStatus(id, PendingUpiStatus.CONFIRMED) == 1)
            pending.bankBalancePaise?.let { balance ->
                db.balanceCheckpoints().insert(BalanceCheckpointEntity(
                    id = UUID.randomUUID().toString(), accountId = accountId,
                    balancePaise = balance, observedAtEpochMillis = pending.occurredAtEpochMillis,
                    sourceHash = pending.id))
            }
            InsertResult.Inserted
        }
    }
}
