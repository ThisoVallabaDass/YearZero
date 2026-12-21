package com.yearzero.app.feature.finance

import androidx.room.withTransaction
import com.yearzero.app.feature.finance.data.AccountEntity
import com.yearzero.app.feature.finance.data.AccountType
import com.yearzero.app.feature.finance.data.CategoryEntity
import com.yearzero.app.feature.finance.data.CategoryType
import com.yearzero.app.core.database.YearZeroDatabase
import com.yearzero.app.feature.finance.data.PendingUpiEntity
import com.yearzero.app.feature.finance.data.PendingUpiStatus
import com.yearzero.app.feature.finance.data.TransactionEntity
import com.yearzero.app.feature.finance.data.TransactionSource
import com.yearzero.app.feature.finance.data.TransactionType
import com.yearzero.app.feature.finance.data.BudgetEntity
import com.yearzero.app.feature.finance.data.SavingsGoalEntity
import com.yearzero.app.feature.finance.data.GoalContributionEntity
import com.yearzero.app.feature.finance.data.RecurringBillEntity
import com.yearzero.app.feature.finance.data.AssetEntity
import com.yearzero.app.feature.finance.data.AssetType
import com.yearzero.app.feature.finance.data.LiabilityEntity
import com.yearzero.app.feature.finance.data.LiabilityType
import com.yearzero.app.feature.finance.data.NetWorthSnapshotEntity
import com.yearzero.app.feature.finance.data.BalanceCheckpointEntity
import com.yearzero.app.feature.finance.domain.MoneyMath
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.util.UUID

sealed interface InsertResult {
    data object Inserted : InsertResult
    data class PossibleDuplicate(val existingId: String, val minutesAgo: Long) : InsertResult
}

/**
 * The Vault's ledger, moved over from Money OS: accounts, transactions, budgets, goals, bills and net worth.
 * Money is always integer paise. Payment detection lives in capture/, backups in backup/.
 */
class FinanceRepository(private val db: YearZeroDatabase) {
    val accounts: Flow<List<AccountEntity>> = db.accounts().observeActive()
    val categories: Flow<List<CategoryEntity>> = db.categories().observeAll()
    val transactions: Flow<List<TransactionEntity>> = db.transactions().observeAll()
    val balanceCheckpoints: Flow<List<BalanceCheckpointEntity>> = db.balanceCheckpoints().observeAll()
    val budgets: Flow<List<BudgetEntity>> = db.budgets().observeAll()
    val goals: Flow<List<SavingsGoalEntity>> = db.goals().observeActive()
    val contributions: Flow<List<GoalContributionEntity>> = db.goals().observeContributions()
    val bills: Flow<List<RecurringBillEntity>> = db.bills().observeAll()
    val assets: Flow<List<AssetEntity>> = db.netWorth().observeAssets()
    val liabilities: Flow<List<LiabilityEntity>> = db.netWorth().observeLiabilities()
    val netWorthSnapshots: Flow<List<NetWorthSnapshotEntity>> = db.netWorth().observeSnapshots()
    fun spendByCategoryThisMonth(): Flow<Map<String, Long>> = transactions.map { items ->
        items.filter { it.type == TransactionType.EXPENSE && it.categoryId != null &&
            MoneyMath.isThisMonth(it.occurredAtEpochMillis) }
            .groupBy { it.categoryId!! }.mapValues { (_, group) -> group.sumOf { it.amountPaise } }
    }

    suspend fun saveBudget(categoryId: String, limitText: String, yearMonth: String, existing: BudgetEntity? = null) {
        require(Regex("\\d{4}-(0[1-9]|1[0-2])").matches(yearMonth)) { "Use YYYY-MM." }
        require(db.categories().observeAll().first().any { it.id == categoryId && it.type == CategoryType.EXPENSE }) { "Choose a category." }
        db.budgets().upsert(BudgetEntity(existing?.id ?: UUID.randomUUID().toString(), categoryId,
            MoneyMath.parsePaise(limitText), yearMonth))
    }

    suspend fun saveGoal(name: String, targetText: String, targetDateText: String? = null) {
        requireName(name)
        val date = targetDateText?.trim()?.takeIf { it.isNotEmpty() }?.let { text ->
            val parsed = try { LocalDate.parse(text) }
                catch (_: Exception) { throw IllegalArgumentException("Use a date like 2027-03-31.") }
            require(parsed.isAfter(LocalDate.now())) { "Choose a future target date." }
            parsed.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        db.goals().upsert(SavingsGoalEntity(UUID.randomUUID().toString(), name.trim(),
            MoneyMath.parsePaise(targetText), targetDateEpochMillis = date))
    }

    suspend fun contributeToGoal(goalId: String, amountText: String) {
        val amount = MoneyMath.parsePaise(amountText)
        db.withTransaction {
            val goal = requireNotNull(db.goals().get(goalId))
            require(!goal.isArchived)
            db.goals().insertContribution(GoalContributionEntity(UUID.randomUUID().toString(), goalId, amount))
            db.goals().upsert(goal.copy(currentPaise = Math.addExact(goal.currentPaise, amount)))
        }
    }

    suspend fun saveBill(name: String, amountText: String, accountId: String, categoryId: String, dayOfMonth: Int) {
        requireName(name)
        require(dayOfMonth in 1..31) { "Use a day from 1 to 31." }
        require(db.accounts().observeActive().first().any { it.id == accountId }) { "Choose an account." }
        require(db.categories().observeAll().first().any { it.id == categoryId && it.type == CategoryType.EXPENSE }) { "Choose a category." }
        val today = LocalDate.now()
        fun due(month: YearMonth): LocalDate = month.atDay(dayOfMonth.coerceAtMost(month.lengthOfMonth()))
        val month = YearMonth.from(today)
        val next = if (due(month).isBefore(today)) due(month.plusMonths(1)) else due(month)
        db.bills().upsert(RecurringBillEntity(UUID.randomUUID().toString(), name.trim(),
            MoneyMath.parsePaise(amountText), accountId, categoryId, dayOfMonth,
            next.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()))
    }

    suspend fun confirmBill(id: String, saveAnyway: Boolean = false): InsertResult = db.withTransaction {
        val bill = requireNotNull(db.bills().get(id))
        require(bill.isActive && bill.nextDueEpochMillis <= System.currentTimeMillis()) { "Bill is not due." }
        val result = addTransaction(TransactionType.EXPENSE,
            java.math.BigDecimal.valueOf(bill.amountPaise, 2).toPlainString(),
            bill.accountId, bill.categoryId, null, bill.name, saveAnyway)
        if (result == InsertResult.Inserted) {
            val current = Instant.ofEpochMilli(bill.nextDueEpochMillis).atZone(ZoneId.systemDefault()).toLocalDate()
            val month = YearMonth.from(current).plusMonths(1)
            val next = month.atDay(bill.dayOfMonth.coerceAtMost(month.lengthOfMonth()))
            db.bills().upsert(bill.copy(nextDueEpochMillis = next.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()))
        }
        result
    }

    /** Ends a bill's reminders; what was already paid stays in history. */
    suspend fun stopBill(id: String) = db.withTransaction {
        db.bills().get(id)?.let { db.bills().upsert(it.copy(isActive = false)) }
    }

    suspend fun dueBills(now: Long = System.currentTimeMillis()): List<RecurringBillEntity> =
        bills.first().filter { it.isActive && it.nextDueEpochMillis <= now }

    private fun requireName(name: String) = require(name.isNotBlank() && name.trim().length <= 60) { "Use a name of 1 to 60 characters." }

    /** Default accounts and categories, and this month's net-worth snapshot. Safe to call often. */
    suspend fun initialize() {
        db.withTransaction {
            if (db.accounts().count() == 0) {
                db.accounts().upsert(AccountEntity(UUID.randomUUID().toString(), "Bank / UPI", AccountType.BANK))
                db.accounts().upsert(AccountEntity(UUID.randomUUID().toString(), "Cash", AccountType.CASH))
            }
            if (db.categories().count() == 0) {
                val expense = listOf("Food" to "🍜", "Groceries" to "🛒", "Transport" to "🚌",
                    "Shopping" to "🛍️", "Bills" to "🧾", "Health" to "💊", "Education" to "📚",
                    "Entertainment" to "🎬", "Other" to "📦")
                val income = listOf("Salary" to "💼", "Freelance" to "💻", "Gift" to "🎁", "Other" to "💰")
                db.categories().insertAll(
                    expense.map { (n, emoji) -> CategoryEntity("expense_${n.lowercase()}", n, CategoryType.EXPENSE, emoji) } +
                    income.map { (n, emoji) -> CategoryEntity("income_${n.lowercase()}", n, CategoryType.INCOME, emoji) }
                )
            }
            db.categories().insertAll(listOf(
                CategoryEntity("expense_fuel", "Fuel", CategoryType.EXPENSE, "⛽"),
                CategoryEntity("expense_investment", "Investment", CategoryType.EXPENSE, "📈"),
                CategoryEntity("expense_debt_payment", "Debt payment", CategoryType.EXPENSE, "🏦")
            ))
        }
        recordMonthlyNetWorthSnapshot()
    }

    private suspend fun recordMonthlyNetWorthSnapshot() {
        val month = YearMonth.now().toString()
        db.withTransaction {
            if (db.netWorth().snapshot(month) == null) {
                val accountsNow = db.accounts().observeActive().first()
                val transactionsNow = db.transactions().observeAll().first()
                val balances = accountsNow.sumOf { MoneyMath.accountBalance(it, transactionsNow) }
                val assetsNow = db.netWorth().observeAssets().first().sumOf { it.valuePaise }
                val liabilitiesNow = db.netWorth().observeLiabilities().first().sumOf { it.balancePaise }
                db.netWorth().upsertSnapshot(NetWorthSnapshotEntity(UUID.randomUUID().toString(), month,
                    Math.subtractExact(Math.addExact(balances, assetsNow), liabilitiesNow)))
            }
        }
    }

    suspend fun saveAsset(name: String, type: AssetType, valueText: String) {
        requireName(name)
        db.netWorth().upsertAsset(AssetEntity(UUID.randomUUID().toString(), name.trim(), type, MoneyMath.parsePaise(valueText)))
    }

    suspend fun saveLiability(name: String, type: LiabilityType, balanceText: String) {
        requireName(name)
        db.netWorth().upsertLiability(LiabilityEntity(UUID.randomUUID().toString(), name.trim(), type, MoneyMath.parsePaise(balanceText)))
    }

    suspend fun saveAccount(
        name: String, type: AccountType, openingBalanceText: String, existing: AccountEntity? = null
    ) {
        require(name.isNotBlank()) { "Account name is required." }
        require(name.trim().length <= 60) { "Use an account name shorter than 60 characters." }
        val openingPaise = MoneyMath.parsePaise(openingBalanceText, allowZero = true)
        db.accounts().upsert(
            (existing ?: AccountEntity(UUID.randomUUID().toString(), name.trim(), type)).copy(
                name = name.trim(), type = type, openingBalancePaise = openingPaise
            )
        )
    }

    internal suspend fun duplicate(accountId: String, amountPaise: Long, atMillis: Long): InsertResult.PossibleDuplicate? {
        val existing = db.transactions().possibleDuplicate(
            accountId, amountPaise, atMillis - 120_000L, atMillis + 120_000L, atMillis
        ) ?: return null
        return InsertResult.PossibleDuplicate(existing.id, kotlin.math.abs(atMillis - existing.occurredAtEpochMillis) / 60_000L)
    }

    /** Edits preserve the original event date, type, source and duplicate-detection identity. */
    suspend fun updateTransaction(
        existing: TransactionEntity, amount: String, accountId: String,
        categoryId: String?, destinationAccountId: String?, note: String
    ) = db.withTransaction {
        require(db.transactions().get(existing.id) == existing) {
            "This transaction changed or was deleted. Close the editor and open it again."
        }
        val paise = MoneyMath.parsePaise(amount)
        validateTransactionFields(existing.type, accountId, categoryId, destinationAccountId, note)
        if (existing.linkedAssetId != null) {
            require(categoryId == "expense_investment") { "Linked investments must keep the Investment category." }
            val asset = db.netWorth().observeAssets().first().firstOrNull { it.id == existing.linkedAssetId }
                ?: error("Linked asset was not found.")
            val updated = Math.addExact(asset.valuePaise, paise - existing.amountPaise)
            require(updated >= 0L) { "Asset value would become negative." }
            db.netWorth().upsertAsset(asset.copy(valuePaise = updated))
        }
        if (existing.linkedLiabilityId != null) {
            require(categoryId == "expense_debt_payment") { "Linked debt must keep the Debt payment category." }
            require(paise >= existing.principalPaise) { "Amount cannot be less than the recorded principal." }
        }
        check(db.transactions().update(existing.copy(
            amountPaise = paise, accountId = accountId,
            categoryId = if (existing.type == TransactionType.TRANSFER) null else categoryId,
            destinationAccountId = if (existing.type == TransactionType.TRANSFER) destinationAccountId else null,
            note = note.trim()
        )) == 1)
    }

    suspend fun deleteTransaction(existing: TransactionEntity) = db.withTransaction {
        require(db.transactions().get(existing.id) == existing) {
            "This transaction changed or was deleted. Close the editor and open it again."
        }
        check(db.transactions().delete(existing.id) == 1)
        adjustLinkedValue(existing, reverse = true)
        existing.externalReferenceHash?.let { reference ->
            db.pendingUpi().insertIfAbsent(PendingUpiEntity(
                id = reference, sourcePackage = "moneyos.history", amountPaise = existing.amountPaise,
                payee = null, occurredAtEpochMillis = existing.occurredAtEpochMillis,
                status = PendingUpiStatus.DISMISSED
            ))
            db.pendingUpi().retainProcessedReference(reference, System.currentTimeMillis())
        }
    }

    /** Undo reinserts the exact snapshot; it never overwrites a later edit or restore. */
    suspend fun restoreTransaction(deleted: TransactionEntity) = db.withTransaction {
        require(db.transactions().get(deleted.id) == null) { "This transaction is already restored." }
        require(deleted.amountPaise > 0 && deleted.note.length <= 300) { "Invalid transaction." }
        deleted.externalReferenceHash?.let { reference ->
            require(!db.transactions().hasExternalReference(reference)) { "This payment is already recorded." }
        }
        // Foreign keys validate the original accounts/category, including any archived account.
        db.transactions().insert(deleted)
        adjustLinkedValue(deleted, reverse = false)
    }

    private suspend fun adjustLinkedValue(transaction: TransactionEntity, reverse: Boolean) {
        transaction.linkedAssetId?.let { id ->
            val asset = db.netWorth().observeAssets().first().firstOrNull { it.id == id }
                ?: error("Linked asset was not found.")
            val delta = if (reverse) -transaction.amountPaise else transaction.amountPaise
            val value = Math.addExact(asset.valuePaise, delta)
            require(value >= 0L) { "Asset value would become negative." }
            db.netWorth().upsertAsset(asset.copy(valuePaise = value))
        }
        transaction.linkedLiabilityId?.let { id ->
            val liability = db.netWorth().observeLiabilities().first().firstOrNull { it.id == id }
                ?: error("Linked liability was not found.")
            val delta = if (reverse) transaction.principalPaise else -transaction.principalPaise
            val balance = Math.addExact(liability.balancePaise, delta)
            require(balance >= 0L) { "Liability balance would become negative." }
            db.netWorth().upsertLiability(liability.copy(balancePaise = balance))
        }
    }

    private suspend fun validateTransactionFields(
        type: TransactionType, accountId: String, categoryId: String?, destinationAccountId: String?, note: String
    ) {
        require(note.length <= 300) { "Note must be 300 characters or less." }
        val accounts = db.accounts().observeActive().first()
        require(accounts.any { it.id == accountId }) { "Select a valid account." }
        if (type == TransactionType.TRANSFER) {
            require(destinationAccountId != null && destinationAccountId != accountId) { "Choose a different destination account." }
            require(accounts.any { it.id == destinationAccountId }) { "Destination account was not found." }
        } else {
            val expected = if (type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
            require(db.categories().observeAll().first().any { it.id == categoryId && it.type == expected }) { "Choose a category." }
        }
    }

    suspend fun addTransaction(
        type: TransactionType,
        amountText: String,
        accountId: String,
        categoryId: String?,
        destinationAccountId: String?,
        note: String,
        saveAnyway: Boolean = false,
        transactionId: String = UUID.randomUUID().toString()
    ): InsertResult {
        val amountPaise = MoneyMath.parsePaise(amountText)
        require(note.length <= 300) { "Note must be 300 characters or less." }
        val activeAccounts = db.accounts().observeActive().first()
        require(activeAccounts.any { it.id == accountId }) { "Select a valid account." }
        if (type == TransactionType.TRANSFER) {
            require(destinationAccountId != null && destinationAccountId != accountId) {
                "Choose a different destination account."
            }
            require(activeAccounts.any { it.id == destinationAccountId }) { "Destination account was not found." }
        } else {
            val allCategories = db.categories().observeAll().first()
            val expected = if (type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
            require(allCategories.any { it.id == categoryId && it.type == expected }) { "Choose a category." }
        }
        return db.withTransaction {
            val occurredAt = System.currentTimeMillis()
            if (type == TransactionType.EXPENSE && !saveAnyway) {
                duplicate(accountId, amountPaise, occurredAt)?.let { return@withTransaction it }
            }
            db.transactions().insert(TransactionEntity(
                id = transactionId, type = type, amountPaise = amountPaise,
                accountId = accountId,
                destinationAccountId = if (type == TransactionType.TRANSFER) destinationAccountId else null,
                categoryId = if (type == TransactionType.TRANSFER) null else categoryId,
                note = note.trim(), occurredAtEpochMillis = occurredAt, source = TransactionSource.MANUAL
            ))
            InsertResult.Inserted
        }
    }
}
