package com.yearzero.app.ui.vault

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.yearzero.app.appContainer
import com.yearzero.app.core.notifications.OpenTab
import com.yearzero.app.core.ui.components.SectionCard
import com.yearzero.app.core.ui.components.HarborBanner
import com.yearzero.app.core.ui.components.HarborScene
import com.yearzero.app.core.ui.components.StatRow
import com.yearzero.app.core.ui.motion.LiquidHeart
import com.yearzero.app.core.ui.motion.ProgressButton
import com.yearzero.app.feature.finance.InsertResult
import com.yearzero.app.feature.finance.backup.RestoreSummary
import com.yearzero.app.feature.finance.data.AccountEntity
import com.yearzero.app.feature.finance.data.AccountType
import com.yearzero.app.feature.finance.data.AssetType
import com.yearzero.app.feature.finance.data.CategoryType
import com.yearzero.app.feature.finance.data.LiabilityType
import com.yearzero.app.feature.finance.data.TransactionType
import com.yearzero.app.feature.finance.domain.LocalInsights
import com.yearzero.app.feature.finance.domain.MoneyMath
import com.yearzero.app.feature.finance.lock.LockState
import com.yearzero.app.feature.finance.lock.VaultBiometrics
import com.yearzero.app.feature.finance.lock.VaultLock
import com.yearzero.app.ui.navigation.ROUTE_VAULT_ACCOUNTS
import com.yearzero.app.ui.navigation.ROUTE_VAULT_ADD
import com.yearzero.app.ui.navigation.ROUTE_VAULT_BACKUP
import com.yearzero.app.ui.navigation.ROUTE_VAULT_BUDGETS
import com.yearzero.app.ui.navigation.ROUTE_VAULT_CAPTURE
import com.yearzero.app.ui.navigation.ROUTE_VAULT_GOALS
import com.yearzero.app.ui.navigation.ROUTE_VAULT_LOCK
import com.yearzero.app.ui.navigation.ROUTE_VAULT_WORTH
import com.yearzero.app.ui.voyage.BackTitle
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlinx.coroutines.launch

private fun dateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
private fun Enum<*>.label(): String = name.lowercase().replace('_', ' ').replaceFirstChar { it.titlecase() }

/** The plain scrolling page every simple Vault screen uses. */
@Composable
internal fun VaultPage(title: String, onBack: (() -> Unit)?, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (onBack != null) BackTitle(title, onBack) else HarborBanner(title, "Manage your treasure", HarborScene.TREASURE)
        content()
    }
}

@Composable
internal fun MoneyField(label: String, value: String, onChange: (String) -> Unit) = OutlinedTextField(
    value = value, onValueChange = onChange, label = { Text(label) }, prefix = { Text("₹") }, singleLine = true,
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), modifier = Modifier.fillMaxWidth()
)

@Composable
private fun NameField(label: String, value: String, onChange: (String) -> Unit) = OutlinedTextField(
    value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth()
)

@Composable
internal fun Failure(text: String?) {
    if (text != null) Text(text, color = MaterialTheme.colorScheme.error)
}

@Composable
internal fun <T> Choices(items: List<T>, selected: T?, label: (T) -> String, onSelect: (T) -> Unit) =
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { item -> FilterChip(selected = item == selected, onClick = { onSelect(item) }, label = { Text(label(item)) }) }
    }

@Composable
fun VaultHomeScreen(state: VaultState, viewModel: VaultViewModel, onOpen: (String) -> Unit) = VaultPage("Vault", onBack = null) {
    SectionCard(MoneyMath.format(state.totalBalancePaise), subtitle = "Across ${state.accounts.size} accounts") {
        StatRow(MoneyMath.format(state.monthIncomePaise) to "in this month", MoneyMath.format(state.monthExpensesPaise) to "spent this month")
        Button(onClick = { onOpen(ROUTE_VAULT_ADD) }, modifier = Modifier.fillMaxWidth()) { Text("Add a transaction") }
    }
    if (state.pendingUpi.isNotEmpty()) SectionCard(
        "${state.pendingUpi.size} to review", subtitle = "Detected payments waiting for a category",
        containerColor = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.clickable { onOpen(OpenTab.VAULT_REVIEW) }
    ) {}
    if (state.dueBills.isNotEmpty()) SectionCard(
        "${state.dueBills.size} ${if (state.dueBills.size == 1) "bill" else "bills"} due",
        subtitle = state.dueBills.joinToString { it.name }, modifier = Modifier.clickable { onOpen(OpenTab.VAULT_BILLS) }
    ) {}
    SectionCard("Recent", action = { TextButton(onClick = { onOpen(OpenTab.VAULT_HISTORY) }) { Text("All history") } }) {
        if (state.transactions.isEmpty()) Text("Nothing recorded yet. To bring your Money OS data over, open Backup and import.")
        state.transactions.take(3).forEach { MoneyTransactionRow(it, state.accounts, state.categories) }
    }
    SectionCard("Accounts", action = { TextButton(onClick = { onOpen(ROUTE_VAULT_ACCOUNTS) }) { Text("Manage") } }) {
        state.accounts.forEach { account ->
            Row { Text(account.name, Modifier.weight(1f)); Text(MoneyMath.format(state.balanceFor(account))) }
        }
    }
    SectionCard("Plan and protect") {
        listOf(
            "Budgets" to ROUTE_VAULT_BUDGETS, "Savings goals" to ROUTE_VAULT_GOALS, "Recurring bills" to OpenTab.VAULT_BILLS,
            "Insights and net worth" to ROUTE_VAULT_WORTH, "Review inbox" to OpenTab.VAULT_REVIEW,
            "Payment detection" to ROUTE_VAULT_CAPTURE, "Backup and import" to ROUTE_VAULT_BACKUP, "Vault lock" to ROUTE_VAULT_LOCK
        ).forEach { (label, route) ->
            OutlinedButton(onClick = { onOpen(route) }, modifier = Modifier.fillMaxWidth()) { Text(label) }
        }
    }
}

@Composable
fun AccountsScreen(state: VaultState, viewModel: VaultViewModel, onBack: () -> Unit) {
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var dialogOpen by rememberSaveable { mutableStateOf(false) }
    VaultPage("Accounts", onBack) {
        Text("Total ${MoneyMath.format(state.totalBalancePaise)}", style = MaterialTheme.typography.titleLarge)
        Button(onClick = { editingId = null; dialogOpen = true }, modifier = Modifier.fillMaxWidth()) { Text("Add account") }
        state.accounts.forEach { account ->
            SectionCard(account.name, subtitle = account.type.label(),
                action = { TextButton(onClick = { editingId = account.id; dialogOpen = true }) { Text("Edit") } }) {
                Text(MoneyMath.format(state.balanceFor(account)), style = MaterialTheme.typography.headlineSmall)
                state.balanceCheckpoints.firstOrNull { it.accountId == account.id }?.let { checkpoint ->
                    val ledger = MoneyMath.accountBalance(account, state.transactions.filter { it.occurredAtEpochMillis <= checkpoint.observedAtEpochMillis })
                    if (ledger == checkpoint.balancePaise) Text("Matched your bank at its last alert.", style = MaterialTheme.typography.bodySmall)
                    else Failure("At its last alert your bank showed ${MoneyMath.format(checkpoint.balancePaise)}, the ledger ${MoneyMath.format(ledger)}. An entry may be missing.")
                }
            }
        }
        Text("The opening balance is the money you already had when you started. It does not count as income.", style = MaterialTheme.typography.bodySmall)
    }
    if (dialogOpen) AccountDialog(state.accounts.firstOrNull { it.id == editingId }, viewModel) { dialogOpen = false }
}

@Composable
private fun AccountDialog(existing: AccountEntity?, viewModel: VaultViewModel, onDismiss: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var type by rememberSaveable { mutableStateOf(existing?.type ?: AccountType.BANK) }
    var opening by rememberSaveable { mutableStateOf(existing?.let { BigDecimal.valueOf(it.openingBalancePaise, 2).toPlainString() } ?: "0") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add account" else "Edit account") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NameField("Account name", name) { name = it }
                Choices(AccountType.entries, type, { it.label() }) { type = it }
                MoneyField("Opening balance", opening) { opening = it }
                Failure(error)
            }
        },
        confirmButton = {
            Button(onClick = { viewModel.saveAccount(name, type, opening, existing) { failure -> if (failure == null) onDismiss() else error = failure } }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun BudgetsScreen(state: VaultState, viewModel: VaultViewModel, onBack: () -> Unit) {
    val month = YearMonth.now().toString()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var amount by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    VaultPage("Budgets · $month", onBack) {
        state.categories.filter { it.type == CategoryType.EXPENSE }.forEach { category ->
            val budget = state.budgets.firstOrNull { it.categoryId == category.id && it.yearMonth == month }
            val spent = state.spendByCategory[category.id] ?: 0L
            SectionCard("${category.emoji} ${category.name}", action = {
                TextButton(onClick = {
                    editing = category.id; error = null
                    amount = budget?.let { BigDecimal.valueOf(it.limitPaise, 2).toPlainString() }.orEmpty()
                }) { Text(if (budget == null) "Set limit" else "Edit") }
            }) {
                if (budget == null) Text("${MoneyMath.format(spent)} spent, no limit")
                else {
                    LinearProgressIndicator(progress = { (spent.toDouble() / budget.limitPaise).coerceIn(0.0, 1.0).toFloat() }, modifier = Modifier.fillMaxWidth())
                    Text("${MoneyMath.format(spent)} of ${MoneyMath.format(budget.limitPaise)}")
                    if (spent > budget.limitPaise) Failure("Over by ${MoneyMath.format(spent - budget.limitPaise)}")
                    else Text("${MoneyMath.format(budget.limitPaise - spent)} left")
                }
            }
        }
    }
    val category = state.categories.firstOrNull { it.id == editing }
    if (category != null) AlertDialog(
        onDismissRequest = { editing = null },
        title = { Text("${category.name} limit") },
        text = { Column { MoneyField("Limit this month", amount) { amount = it }; Failure(error) } },
        confirmButton = {
            Button(onClick = {
                val existing = state.budgets.firstOrNull { it.categoryId == category.id && it.yearMonth == month }
                viewModel.saveBudget(category.id, amount, month, existing) { failure -> error = failure; if (failure == null) editing = null }
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = { editing = null }) { Text("Cancel") } }
    )
}

@Composable
fun GoalsScreen(state: VaultState, viewModel: VaultViewModel, onBack: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var target by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf<String?>(null) }
    var amount by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    VaultPage("Savings goals", onBack) {
        Text("Progress only. It does not move money between accounts; record the real transfer separately.", style = MaterialTheme.typography.bodySmall)
        state.goals.forEach { goal ->
            val progress = (goal.currentPaise.toDouble() / goal.targetPaise).coerceIn(0.0, 1.0).toFloat()
            SectionCard(goal.name, subtitle = goal.targetDateEpochMillis?.let { "By ${dateOf(it)}" },
                action = { TextButton(onClick = { adding = goal.id; amount = ""; error = null }) { Text("Add progress") } }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LiquidHeart(progress = progress)
                    Text("${MoneyMath.format(goal.currentPaise)} of ${MoneyMath.format(goal.targetPaise)} (${(progress * 100).toInt()}%)")
                }
            }
        }
        SectionCard("New goal") {
            NameField("Name", name) { name = it }
            MoneyField("Target", target) { target = it }
            NameField("Target date, like 2027-03-31 (optional)", date) { date = it }
            Button(onClick = {
                viewModel.saveGoal(name, target, date) { failure -> error = failure; if (failure == null) { name = ""; target = ""; date = "" } }
            }) { Text("Create goal") }
            if (adding == null) Failure(error)
        }
    }
    adding?.let { id ->
        AlertDialog(
            onDismissRequest = { adding = null; error = null },
            title = { Text("Add progress") },
            text = { Column { MoneyField("Amount", amount) { amount = it }; Failure(error) } },
            confirmButton = { Button(onClick = { viewModel.contributeToGoal(id, amount) { failure -> error = failure; if (failure == null) adding = null } }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { adding = null; error = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun BillsScreen(state: VaultState, viewModel: VaultViewModel, onBack: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var day by rememberSaveable { mutableStateOf("") }
    var accountId by rememberSaveable { mutableStateOf("") }
    var categoryId by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var duplicate by remember { mutableStateOf<Pair<String, InsertResult.PossibleDuplicate>?>(null) }
    var stopping by rememberSaveable { mutableStateOf<String?>(null) }

    fun confirm(id: String, saveAnyway: Boolean) = viewModel.confirmBill(id, saveAnyway) { result, failure ->
        duplicate = (result as? InsertResult.PossibleDuplicate)?.let { id to it }
        error = failure
    }

    VaultPage("Recurring bills", onBack) {
        Text("You get one reminder a day while a bill is due. It becomes an expense only when you confirm it.", style = MaterialTheme.typography.bodySmall)
        Failure(error)
        state.bills.filter { it.isActive }.forEach { bill ->
            SectionCard("${bill.name} · ${MoneyMath.format(bill.amountPaise)}", subtitle = "Next due ${dateOf(bill.nextDueEpochMillis)}",
                action = { TextButton(onClick = { stopping = bill.id }) { Text("Stop") } }) {
                if (bill in state.dueBills) Button(onClick = { confirm(bill.id, false) }) { Text("I paid this") }
            }
        }
        SectionCard("New bill") {
            NameField("Bill name", name) { name = it }
            MoneyField("Amount", amount) { amount = it }
            OutlinedTextField(value = day, onValueChange = { day = it.filter(Char::isDigit).take(2) }, label = { Text("Day of the month (1 to 31)") },
                singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
            Text("Paid from")
            Choices(state.accounts, state.accounts.firstOrNull { it.id == accountId }, { it.name }) { accountId = it.id }
            Text("Category")
            val categories = state.categories.filter { it.type == CategoryType.EXPENSE }
            Choices(categories, categories.firstOrNull { it.id == categoryId }, { "${it.emoji} ${it.name}" }) { categoryId = it.id }
            Button(onClick = {
                viewModel.saveBill(name, amount, accountId, categoryId, day.toIntOrNull() ?: 0) { failure ->
                    error = failure
                    if (failure == null) { name = ""; amount = ""; day = "" }
                }
            }) { Text("Save bill") }
            Failure(error)
        }
    }
    duplicate?.let { (id, match) ->
        AlertDialog(onDismissRequest = { duplicate = null }, title = { Text("Already recorded?") },
            text = { Text("The same amount left this account ${match.minutesAgo} min ago. Save it anyway?") },
            confirmButton = { Button(onClick = { duplicate = null; confirm(id, true) }) { Text("Save anyway") } },
            dismissButton = { TextButton(onClick = { duplicate = null }) { Text("Cancel") } })
    }
    state.bills.firstOrNull { it.id == stopping }?.let { bill ->
        AlertDialog(onDismissRequest = { stopping = null }, title = { Text("Stop ${bill.name}?") },
            text = { Text("Its reminders end. Payments already recorded stay in your history.") },
            confirmButton = { Button(onClick = { stopping = null; viewModel.stopBill(bill.id) { error = it } }) { Text("Stop reminders") } },
            dismissButton = { TextButton(onClick = { stopping = null }) { Text("Keep") } })
    }
}

@Composable
fun NetWorthScreen(state: VaultState, viewModel: VaultViewModel, onBack: () -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var asset by rememberSaveable { mutableStateOf<AssetType?>(AssetType.INVESTMENT) }
    var liability by rememberSaveable { mutableStateOf<LiabilityType?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) viewModel.exportCsv(uri) { message = it ?: "History saved." }
    }
    VaultPage("Insights and net worth", onBack) {
        SectionCard(MoneyMath.format(state.currentNetWorthPaise), subtitle = "Net worth now") {
            state.netWorthSnapshots.sortedByDescending { it.yearMonth }.take(12).forEach {
                Row { Text(it.yearMonth, Modifier.weight(1f)); Text(MoneyMath.format(it.netWorthPaise)) }
            }
        }
        SectionCard("Insights", subtitle = "Worked out on this phone") {
            val insights = remember(state) { LocalInsights.messages(state.transactions, state.budgets, state.categories, state.bills, state.goals) }
            if (insights.isEmpty()) Text("Record income, budgets or dated goals to see estimates here.")
            insights.forEach { Text("• $it") }
        }
        SectionCard("Spending by month") {
            val months = remember(state.transactions) {
                state.transactions.groupBy { YearMonth.from(dateOf(it.occurredAtEpochMillis)) }.toSortedMap(reverseOrder()).entries.take(12).map { (month, items) ->
                    Triple(month, items.filter { it.type == TransactionType.INCOME }.sumOf { it.amountPaise }, items.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPaise })
                }
            }
            val highest = months.maxOfOrNull { it.third } ?: 0L
            if (months.isEmpty()) Text("No transactions yet.")
            months.forEach { (month, income, spent) ->
                val rate = if (income <= 0L) null else BigDecimal.valueOf(income - spent).multiply(BigDecimal(100)).divide(BigDecimal.valueOf(income), 0, RoundingMode.HALF_UP)
                Text("$month · ${MoneyMath.format(spent)} spent" + (rate?.let { " · saved $it%" } ?: ""))
                LinearProgressIndicator(progress = { if (highest == 0L) 0f else (spent.toDouble() / highest).toFloat() }, modifier = Modifier.fillMaxWidth())
            }
        }
        SectionCard("This month by category") {
            if (state.spendByCategory.isEmpty()) Text("Nothing spent yet.")
            state.spendByCategory.entries.sortedByDescending { it.value }.forEach { (id, paise) ->
                val category = state.categories.firstOrNull { it.id == id }
                Row { Text("${category?.emoji.orEmpty()} ${category?.name ?: "Other"}", Modifier.weight(1f)); Text(MoneyMath.format(paise)) }
            }
        }
        SectionCard("What you own and owe") {
            state.assets.forEach { Row { Text("${it.name} · ${it.type.label()}", Modifier.weight(1f)); Text(MoneyMath.format(it.valuePaise)) } }
            state.liabilities.forEach { Row { Text("${it.name} · ${it.type.label()}", Modifier.weight(1f)); Text("−" + MoneyMath.format(it.balancePaise)) } }
            NameField("Name", name) { name = it }
            MoneyField("Value", amount) { amount = it }
            Text("Something you own")
            Choices(AssetType.entries, asset, { it.label() }) { asset = it; liability = null }
            Text("Something you owe")
            Choices(LiabilityType.entries, liability, { it.label() }) { liability = it; asset = null }
            Button(onClick = {
                val done: (String?) -> Unit = { failure -> message = failure; if (failure == null) { name = ""; amount = "" } }
                asset?.let { viewModel.saveAsset(name, it, amount, done) } ?: liability?.let { viewModel.saveLiability(name, it, amount, done) }
            }) { Text("Add") }
        }
        OutlinedButton(onClick = { viewModel.aboutToPickFile(); export.launch("yearzero-history.csv") }, modifier = Modifier.fillMaxWidth()) { Text("Export history as CSV") }
        Text("The CSV is not encrypted. Anyone who gets the file can read it.", style = MaterialTheme.typography.bodySmall)
        message?.let { Text(it) }
    }
}

@Composable
fun BackupScreen(state: VaultState, viewModel: VaultViewModel, onBack: () -> Unit) {
    // Never saved with the screen state: a passphrase must not reach disk.
    var passphrase by remember { mutableStateOf("") }
    var status by remember { mutableStateOf<String?>(null) }
    var summary by remember { mutableStateOf<RestoreSummary?>(null) }
    var busy by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf(false) }
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        if (uri != null) {
            busy = true
            viewModel.exportBackup(uri, passphrase) { failure -> busy = false; status = failure ?: "Encrypted backup saved." }
        }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            busy = true
            viewModel.restoreBackup(uri, passphrase) { result, failure -> busy = false; summary = result; status = failure }
        }
    }
    VaultPage("Backup and import", onBack) {
        SectionCard("Passphrase", subtitle = "At least 12 characters. It cannot be recovered if you forget it.") {
            OutlinedTextField(value = passphrase, onValueChange = { passphrase = it }, label = { Text("Passphrase") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false), modifier = Modifier.fillMaxWidth())
        }
        SectionCard("Save a backup", subtitle = "Everything in the Vault, encrypted with the passphrase.") {
            ProgressButton("Create backup", loading = busy, enabled = passphrase.length >= 12, onClick = {
                status = null; summary = null
                viewModel.aboutToPickFile()
                create.launch("yearzero-vault-${LocalDate.now()}.mosb")
            })
        }
        SectionCard("Import or restore", subtitle = "Opens a .mosb file from YearZero or Money OS. In Money OS: Home, settings, Encrypted backup & restore, Create encrypted backup.") {
            OutlinedButton(onClick = { confirming = true }, enabled = passphrase.isNotEmpty() && !busy, modifier = Modifier.fillMaxWidth()) { Text("Choose a backup file") }
        }
        summary?.let {
            SectionCard("Import complete") {
                Text("${it.accounts} accounts, ${it.transactions} transactions, ${it.waiting} payments to review, ${it.planned} budgets, goals, bills, assets and debts.")
                Text("Total balance now ${MoneyMath.format(state.totalBalancePaise)}. Compare it with the app the backup came from.")
            }
        }
        status?.let { Text(it) }
    }
    if (confirming) AlertDialog(
        onDismissRequest = { confirming = false },
        title = { Text("Replace what is in the Vault?") },
        text = { Text("The Vault has ${state.transactions.size} transactions now. The backup replaces them and all accounts, budgets, goals and bills. The rest of YearZero is not touched.") },
        confirmButton = {
            Button(onClick = {
                confirming = false; status = null; summary = null
                viewModel.aboutToPickFile()
                open.launch(arrayOf("*/*"))
            }) { Text("Choose file") }
        },
        dismissButton = { TextButton(onClick = { confirming = false }) { Text("Cancel") } }
    )
}

@Composable
private fun PinField(pin: String, onChange: (String) -> Unit) = OutlinedTextField(
    value = pin, onValueChange = { onChange(it.filter { c -> c in '0'..'9' }.take(12)) }, label = { Text("PIN") }, singleLine = true,
    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
    modifier = Modifier.fillMaxWidth()
)

@Composable
fun UnlockScreen(lock: VaultLock) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    VaultPage("The Vault is locked", onBack = null) {
        PinField(pin) { pin = it; wrong = false }
        if (wrong) Failure("That is not the PIN.")
        ProgressButton("Unlock", loading = busy, enabled = pin.length >= 4, onClick = {
            busy = true
            scope.launch { wrong = !lock.unlock(pin); busy = false; pin = "" }
        })
        if (remember { VaultBiometrics.available(context) }) OutlinedButton(
            onClick = { VaultBiometrics.ask(context, "Unlock the Vault") { lock.unlockedByBiometrics() } }, modifier = Modifier.fillMaxWidth()
        ) { Text("Use fingerprint") }
    }
}

@Composable
fun LockSettingsScreen(viewModel: VaultViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val lock = context.appContainer.vaultLock
    val scope = rememberCoroutineScope()
    val on = remember { lock.state.value == LockState.OPEN }
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun attempt(action: suspend () -> String?) {
        busy = true
        scope.launch { error = action(); busy = false; if (error == null) onBack() }
    }
    VaultPage("Vault lock", onBack) {
        Text("The PIN covers the Vault tab and comes back each time you leave YearZero.")
        PinField(pin) { pin = it; error = null }
        if (on) {
            ProgressButton("Remove the lock", loading = busy, enabled = pin.length >= 4,
                onClick = { attempt { if (lock.removeWithPin(pin)) null else "That is not the PIN." } })
            if (remember { VaultBiometrics.available(context) }) OutlinedButton(
                onClick = { VaultBiometrics.ask(context, "Remove the Vault lock") { attempt { lock.remove(); null } } }, modifier = Modifier.fillMaxWidth()
            ) { Text("Remove with fingerprint") }
        } else {
            OutlinedTextField(value = again, onValueChange = { again = it.filter { c -> c in '0'..'9' }.take(12); error = null }, label = { Text("PIN again") },
                singleLine = true, visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword), modifier = Modifier.fillMaxWidth())
            Text("4 to 12 digits. If you forget it, only your fingerprint can open the Vault.", style = MaterialTheme.typography.bodySmall)
            ProgressButton("Lock the Vault", loading = busy, enabled = pin.length >= 4, onClick = {
                attempt { if (pin != again) "The two PINs are different." else { lock.setPin(pin); null } }
            })
        }
        Failure(error)
    }
}
