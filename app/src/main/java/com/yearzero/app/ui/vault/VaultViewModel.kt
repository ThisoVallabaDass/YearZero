package com.yearzero.app.ui.vault

import android.app.Activity
import android.app.Application
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yearzero.app.AppContainer
import com.yearzero.app.appContainer
import com.yearzero.app.feature.finance.InsertResult
import com.yearzero.app.feature.finance.backup.BackupRepository
import com.yearzero.app.feature.finance.backup.RestoreSummary
import com.yearzero.app.feature.finance.capture.PaymentNotifier
import com.yearzero.app.feature.finance.capture.RecentSmsImporter
import com.yearzero.app.feature.finance.capture.SmsImportResult
import com.yearzero.app.feature.finance.data.AccountEntity
import com.yearzero.app.feature.finance.data.AccountType
import com.yearzero.app.feature.finance.data.AssetEntity
import com.yearzero.app.feature.finance.data.AssetType
import com.yearzero.app.feature.finance.data.BalanceCheckpointEntity
import com.yearzero.app.feature.finance.data.BudgetEntity
import com.yearzero.app.feature.finance.data.CategoryEntity
import com.yearzero.app.feature.finance.data.LiabilityEntity
import com.yearzero.app.feature.finance.data.LiabilityType
import com.yearzero.app.feature.finance.data.NetWorthSnapshotEntity
import com.yearzero.app.feature.finance.data.PendingUpiEntity
import com.yearzero.app.feature.finance.data.RecurringBillEntity
import com.yearzero.app.feature.finance.data.SavingsGoalEntity
import com.yearzero.app.feature.finance.data.TransactionEntity
import com.yearzero.app.feature.finance.data.TransactionType
import com.yearzero.app.feature.finance.domain.CsvExport
import com.yearzero.app.feature.finance.domain.MoneyMath
import com.yearzero.app.feature.finance.lock.LockState
import java.util.UUID
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Everything the Vault shows, derived from Room. */
data class VaultState(
    val accounts: List<AccountEntity> = emptyList(),
    val categories: List<CategoryEntity> = emptyList(),
    val transactions: List<TransactionEntity> = emptyList(),
    val pendingUpi: List<PendingUpiEntity> = emptyList(),
    val isReady: Boolean = false,
    val budgets: List<BudgetEntity> = emptyList(),
    val goals: List<SavingsGoalEntity> = emptyList(),
    val bills: List<RecurringBillEntity> = emptyList(),
    val assets: List<AssetEntity> = emptyList(),
    val liabilities: List<LiabilityEntity> = emptyList(),
    val netWorthSnapshots: List<NetWorthSnapshotEntity> = emptyList(),
    val balanceCheckpoints: List<BalanceCheckpointEntity> = emptyList()
) {
    private val balances: Map<String, Long> by lazy { accounts.associate { it.id to MoneyMath.accountBalance(it, transactions) } }
    private val thisMonth by lazy { transactions.filter { MoneyMath.isThisMonth(it.occurredAtEpochMillis) } }

    fun balanceFor(account: AccountEntity): Long = balances.getValue(account.id)
    val totalBalancePaise: Long get() = balances.values.sum()
    val monthIncomePaise: Long get() = thisMonth.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPaise }
    val monthExpensesPaise: Long get() = thisMonth.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPaise }
    val spendByCategory: Map<String, Long> by lazy {
        thisMonth.filter { it.type == TransactionType.EXPENSE && it.categoryId != null }
            .groupBy { it.categoryId!! }.mapValues { (_, items) -> items.sumOf { it.amountPaise } }
    }
    val currentNetWorthPaise: Long get() = totalBalancePaise + assets.sumOf { it.valuePaise } - liabilities.sumOf { it.balancePaise }
    val dueBills: List<RecurringBillEntity> get() = bills.filter { it.isActive && it.nextDueEpochMillis <= System.currentTimeMillis() }
}

/** Shared by every Vault screen. Failures come back as a sentence to show; null means it worked. */
class VaultViewModel(private val app: Application, private val c: AppContainer) : ViewModel() {
    private val ledger = c.finance
    private val capture = c.capture
    private val ready = MutableStateFlow(false)

    val pendingDeletedTransaction = MutableStateFlow<TransactionEntity?>(null)
    val smsImportResult = MutableStateFlow<SmsImportResult?>(null)
    val smsImportError = MutableStateFlow<String?>(null)
    val smsImportRunning = MutableStateFlow(false)

    private val recorded = combine(ledger.accounts, ledger.categories, ledger.transactions, capture.pendingUpi, ready) { accounts, categories, transactions, pending, ready ->
        VaultState(accounts, categories, transactions, pending, ready)
    }
    private val planned = combine(recorded, ledger.budgets, ledger.goals, ledger.bills) { state, budgets, goals, bills ->
        state.copy(budgets = budgets, goals = goals, bills = bills)
    }
    val state: StateFlow<VaultState> = combine(
        planned, ledger.assets, ledger.liabilities, ledger.netWorthSnapshots, ledger.balanceCheckpoints
    ) { state, assets, liabilities, snapshots, checkpoints ->
        state.copy(assets = assets, liabilities = liabilities, netWorthSnapshots = snapshots, balanceCheckpoints = checkpoints)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), VaultState())

    init {
        viewModelScope.launch {
            ledger.initialize()
            ready.value = true
        }
    }

    /** The write finishes even if the screen is left; the screen only hears about it while it is open. */
    private fun <T> run(action: suspend () -> T, onResult: (T?, String?) -> Unit) {
        val work = c.appScope.async { runCatching { action() } }
        viewModelScope.launch {
            val result = work.await()
            onResult(result.getOrNull(), result.exceptionOrNull()?.let(::explain))
        }
    }

    private fun change(onResult: (String?) -> Unit, action: suspend () -> Unit) = run(action) { _, failure -> onResult(failure) }

    private fun explain(error: Throwable): String = when (error) {
        is IllegalArgumentException, is IllegalStateException -> error.message ?: "That could not be saved."
        else -> "That did not work. Nothing was changed; please try again."
    }

    // Transactions
    fun addTransaction(type: TransactionType, amount: String, accountId: String, categoryId: String?, destinationAccountId: String?,
                       note: String, saveAnyway: Boolean = false, transactionId: String = UUID.randomUUID().toString(),
                       onResult: (InsertResult?, String?) -> Unit) =
        run({ ledger.addTransaction(type, amount, accountId, categoryId, destinationAccountId, note, saveAnyway, transactionId) }, onResult)

    fun updateTransaction(existing: TransactionEntity, amount: String, accountId: String, categoryId: String?,
                          destinationAccountId: String?, note: String, onResult: (String?) -> Unit) = change(onResult) {
        ledger.updateTransaction(existing, amount, accountId, categoryId, destinationAccountId, note)
    }

    fun deleteTransaction(existing: TransactionEntity, onResult: (String?) -> Unit) = change(onResult) {
        ledger.deleteTransaction(existing)
        pendingDeletedTransaction.value = existing
    }

    fun restoreTransaction(deleted: TransactionEntity, onResult: (String?) -> Unit) = change(onResult) {
        ledger.restoreTransaction(deleted)
        dismissTransactionUndo(deleted.id)
    }

    fun dismissTransactionUndo(id: String) {
        if (pendingDeletedTransaction.value?.id == id) pendingDeletedTransaction.value = null
    }

    // Review inbox
    fun suggestCategory(item: PendingUpiEntity): String? = c.captureProcessor.suggest(item)

    fun payingAccount(accounts: List<AccountEntity>): AccountEntity? = c.financePreferences.payingAccount(accounts) ?: accounts.firstOrNull()

    fun confirmUpi(item: PendingUpiEntity, amount: String, accountId: String, categoryId: String, note: String,
                   saveAnyway: Boolean = false, linkedAssetId: String? = null, linkedLiabilityId: String? = null,
                   principalText: String = "0", onResult: (InsertResult?, String?) -> Unit) = run({
        val result = capture.confirmPendingUpi(item.id, amount, accountId, categoryId, note, saveAnyway, linkedAssetId, linkedLiabilityId, principalText)
        if (result == InsertResult.Inserted) {
            if (item.type == TransactionType.EXPENSE) c.financePreferences.learn(item.payee, categoryId)
            PaymentNotifier.cancel(app, item.id)
        }
        result
    }, onResult)

    fun dismissUpi(id: String, onResult: (String?) -> Unit) = change(onResult) {
        capture.dismissPendingUpi(id)
        PaymentNotifier.cancel(app, id)
    }

    fun importRecentSms() {
        if (smsImportRunning.value) return
        smsImportRunning.value = true
        smsImportError.value = null
        viewModelScope.launch {
            try {
                smsImportResult.value = c.appScope.async { RecentSmsImporter.importLatest(app, capture) }.await()
            } catch (_: SecurityException) {
                smsImportError.value = "SMS access is needed. Allow it in Android's app settings, then try again."
            } catch (_: IllegalStateException) {
                smsImportError.value = "The SMS inbox could not be read. You can safely try again."
            } finally {
                smsImportRunning.value = false
            }
        }
    }

    // Accounts and planning
    fun saveAccount(name: String, type: AccountType, balance: String, existing: AccountEntity?, onResult: (String?) -> Unit) =
        change(onResult) { ledger.saveAccount(name, type, balance, existing) }

    fun saveBudget(categoryId: String, limit: String, yearMonth: String, existing: BudgetEntity?, onResult: (String?) -> Unit) =
        change(onResult) { ledger.saveBudget(categoryId, limit, yearMonth, existing) }

    fun saveGoal(name: String, target: String, targetDate: String?, onResult: (String?) -> Unit) =
        change(onResult) { ledger.saveGoal(name, target, targetDate) }

    fun contributeToGoal(id: String, amount: String, onResult: (String?) -> Unit) =
        change(onResult) { ledger.contributeToGoal(id, amount) }

    fun saveBill(name: String, amount: String, accountId: String, categoryId: String, dayOfMonth: Int, onResult: (String?) -> Unit) =
        change(onResult) { ledger.saveBill(name, amount, accountId, categoryId, dayOfMonth) }

    fun confirmBill(id: String, saveAnyway: Boolean, onResult: (InsertResult?, String?) -> Unit) =
        run({ ledger.confirmBill(id, saveAnyway) }, onResult)

    fun stopBill(id: String, onResult: (String?) -> Unit) = change(onResult) { ledger.stopBill(id) }

    fun saveAsset(name: String, type: AssetType, value: String, onResult: (String?) -> Unit) =
        change(onResult) { ledger.saveAsset(name, type, value) }

    fun saveLiability(name: String, type: LiabilityType, balance: String, onResult: (String?) -> Unit) =
        change(onResult) { ledger.saveLiability(name, type, balance) }

    // Files. The picker counts as leaving the app, so the lock is told to expect a return.
    fun aboutToPickFile() = c.vaultLock.expectReturn()

    fun exportBackup(to: Uri, passphrase: String, onResult: (String?) -> Unit) = change(onResult) {
        val blob = c.financeBackup.export(passphrase)
        write(to, blob)
    }

    fun exportCsv(to: Uri, onResult: (String?) -> Unit) = change(onResult) {
        val s = state.value
        write(to, CsvExport.of(s.transactions, s.accounts, s.categories).toByteArray(Charsets.UTF_8))
    }

    private fun write(to: Uri, bytes: ByteArray) =
        app.contentResolver.openOutputStream(to, "wt")?.use { it.write(bytes) } ?: error("That place could not be opened for saving.")

    fun restoreBackup(from: Uri, passphrase: String, onResult: (RestoreSummary?, String?) -> Unit) = run({
        val blob = app.contentResolver.openInputStream(from)?.use { input ->
            // One byte over the limit is enough to know that it is too large.
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(64 * 1024)
            while (out.size() <= BackupRepository.MAX_BYTES) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
            }
            out.toByteArray()
        } ?: error("That file could not be opened.")
        c.financeBackup.restore(blob, passphrase).also { pendingDeletedTransaction.value = null }
    }, onResult)

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]!!
                VaultViewModel(app, app.appContainer)
            }
        }
    }
}

/** Every Vault screen goes through here, so none can be reached around the lock. */
@Composable
fun VaultRoute(content: @Composable (VaultState, VaultViewModel) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lock = context.appContainer.vaultLock
    val lockState by lock.state.collectAsStateWithLifecycle()
    LaunchedEffect(lock) { lock.load() }
    // With a PIN set, the recent-apps picture must not show what the PIN protects.
    if (lockState == LockState.OPEN && Build.VERSION.SDK_INT >= 33) DisposableEffect(context) {
        val activity = context as? Activity
        activity?.setRecentsScreenshotEnabled(false)
        onDispose { activity?.setRecentsScreenshotEnabled(true) }
    }
    when (lockState) {
        LockState.LOADING -> Unit
        LockState.LOCKED -> UnlockScreen(lock)
        LockState.OFF, LockState.OPEN -> {
            val vm: VaultViewModel = viewModel(factory = VaultViewModel.Factory)
            val state by vm.state.collectAsStateWithLifecycle()
            if (state.isReady) content(state, vm)
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
    }
}
