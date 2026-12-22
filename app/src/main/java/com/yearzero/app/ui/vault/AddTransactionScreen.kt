package com.yearzero.app.ui.vault

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yearzero.app.feature.finance.InsertResult
import com.yearzero.app.feature.finance.data.AccountEntity
import com.yearzero.app.feature.finance.data.CategoryEntity
import com.yearzero.app.feature.finance.data.CategoryType
import com.yearzero.app.feature.finance.data.TransactionType
import com.yearzero.app.feature.finance.domain.MoneyMath
import com.yearzero.app.appContainer
import com.yearzero.app.feature.finance.FinancePreferences
import com.yearzero.app.feature.finance.domain.rankQuickCategories
import com.yearzero.app.core.ui.motion.ProgressButton
import com.yearzero.app.core.ui.motion.LocalVoyageCue
import com.yearzero.app.core.ui.motion.VoyageCue
import com.yearzero.app.core.ui.motion.magnetic
import kotlinx.coroutines.delay
import java.util.UUID

/**
 * Amount-first quick add. Pressing Done on a small expense saves it straight away using the local
 * amount rules and leaves a ten-second Edit/Undo strip on screen.
 */
@Composable
fun AddTransactionScreen(state: VaultState, viewModel: VaultViewModel, onBack: () -> Unit, onSaved: () -> Unit) {
    val context = LocalContext.current
    val playCue = LocalVoyageCue.current
    val focusManager = LocalFocusManager.current
    val amountFocus = remember { FocusRequester() }
    val prefs = remember { context.appContainer.financePreferences }
    var selectedType by rememberSaveable { mutableStateOf(TransactionType.EXPENSE) }
    var amount by rememberSaveable { mutableStateOf("") }
    var accountId by rememberSaveable { mutableStateOf("") }
    var destinationId by rememberSaveable { mutableStateOf("") }
    var categoryId by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var noteVisible by rememberSaveable { mutableStateOf(false) }
    var attemptId by rememberSaveable { mutableStateOf(UUID.randomUUID().toString()) }
    var savedId by rememberSaveable { mutableStateOf<String?>(null) }
    var editingSaved by rememberSaveable { mutableStateOf(false) }
    var showQuickSettings by rememberSaveable { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var duplicate by remember { mutableStateOf<InsertResult.PossibleDuplicate?>(null) }
    var duplicateStaysOnScreen by remember { mutableStateOf(false) }

    val categories = remember(state.categories, state.transactions, selectedType) {
        val ofType = state.categories.filter {
            it.type == if (selectedType == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
        }
        if (selectedType == TransactionType.EXPENSE) rankQuickCategories(ofType, state.transactions) else ofType
    }
    val saved = state.transactions.firstOrNull { it.id == savedId }

    LaunchedEffect(Unit) { runCatching { amountFocus.requestFocus() } }
    LaunchedEffect(state.accounts) {
        if (state.accounts.none { it.id == accountId }) {
            accountId = prefs.recentAccountId.takeIf { id -> state.accounts.any { it.id == id } }
                ?: state.accounts.firstOrNull()?.id.orEmpty()
        }
        if (state.accounts.none { it.id == destinationId } || destinationId == accountId) {
            destinationId = state.accounts.firstOrNull { it.id != accountId }?.id.orEmpty()
        }
    }
    LaunchedEffect(selectedType, categories) {
        if (categories.none { it.id == categoryId }) categoryId = categories.firstOrNull()?.id.orEmpty()
    }
    // The Edit/Undo strip lasts ten seconds after a quick save.
    LaunchedEffect(savedId) {
        if (savedId != null) {
            delay(10_000)
            savedId = null
        }
    }

    fun submit(saveAnyway: Boolean, stay: Boolean) {
        saving = true
        error = null
        duplicateStaysOnScreen = stay
        val id = attemptId
        viewModel.addTransaction(
            selectedType, amount, accountId,
            if (selectedType == TransactionType.TRANSFER) null else categoryId,
            if (selectedType == TransactionType.TRANSFER) destinationId else null,
            note, saveAnyway, id
        ) { result, failure ->
            saving = false
            when (result) {
                InsertResult.Inserted -> {
                    playCue(VoyageCue.BELL)
                    prefs.recentAccountId = accountId
                    duplicate = null
                    attemptId = UUID.randomUUID().toString()
                    if (stay) {
                        savedId = id
                        amount = ""
                        note = ""
                        noteVisible = false
                    } else onSaved()
                }
                is InsertResult.PossibleDuplicate -> duplicate = result
                null -> error = failure
            }
        }
    }

    // Done on the keyboard: small expenses are saved immediately, anything else just closes the keyboard.
    fun onDone() {
        val paise = runCatching { MoneyMath.parsePaise(amount) }.getOrNull()
        val ruleCategory = if (selectedType == TransactionType.EXPENSE && paise != null)
            prefs.categoryFor(paise, categories.mapTo(mutableSetOf()) { it.id }) else null
        if (ruleCategory != null && state.accounts.isNotEmpty() && !saving) {
            categoryId = ruleCategory
            submit(saveAnyway = false, stay = true)
        } else focusManager.clearFocus()
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, contentDescription = "Go back") }
            Text("New transaction", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TransactionType.entries.forEach { type ->
                FilterChip(
                    selected = selectedType == type,
                    onClick = { selectedType = type; error = null },
                    label = { Text(type.name.lowercase().replaceFirstChar { it.titlecase() }) },
                    leadingIcon = if (selectedType == type) { { Icon(Icons.Default.Check, null) } } else null
                )
            }
        }
        OutlinedTextField(
            value = amount,
            onValueChange = { amount = it; error = null },
            label = { Text("Amount") },
            prefix = { Text("₹") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().focusRequester(amountFocus)
        )
        if (selectedType != TransactionType.TRANSFER) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Category", style = MaterialTheme.typography.titleMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.forEach { category ->
                        FilterChip(
                            selected = categoryId == category.id,
                            onClick = { categoryId = category.id },
                            label = { Text("${category.emoji} ${category.name}") }
                        )
                    }
                }
            }
        }
        AccountPicker(
            label = if (selectedType == TransactionType.TRANSFER) "From account" else "Account",
            accounts = state.accounts,
            selectedId = accountId,
            onSelect = {
                accountId = it
                if (it == destinationId) destinationId = state.accounts.firstOrNull { a -> a.id != it }?.id.orEmpty()
            }
        )
        if (selectedType == TransactionType.TRANSFER) {
            AccountPicker(
                label = "To account",
                accounts = state.accounts.filter { it.id != accountId },
                selectedId = destinationId,
                onSelect = { destinationId = it }
            )
        }
        if (noteVisible) {
            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 300) note = it },
                label = { Text("Note (optional)") },
                modifier = Modifier.fillMaxWidth(),
                maxLines = 3
            )
        } else {
            TextButton(onClick = { noteVisible = true }) { Text("Add note") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { showQuickSettings = true }) { Text("Quick add settings") }
            if (saved != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Saved ${MoneyMath.format(saved.amountPaise)}", style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { editingSaved = true }) { Text("Edit") }
                    TextButton(onClick = {
                        viewModel.deleteTransaction(saved) { failure ->
                            if (failure == null) savedId = null else error = failure
                        }
                    }) { Text("Undo") }
                }
            }
        }
        if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
        ProgressButton(
            text = "Save transaction", loading = saving, enabled = state.accounts.isNotEmpty(),
            onClick = { submit(saveAnyway = false, stay = false) }, modifier = Modifier.magnetic()
        )
        if (selectedType == TransactionType.TRANSFER) {
            Text("Transfers move money between your accounts and do not count as expenses.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }

    duplicate?.let { match ->
        AlertDialog(
            onDismissRequest = { duplicate = null },
            title = { Text("Possible duplicate") },
            text = { Text("Looks like a duplicate from ${match.minutesAgo}m ago. Save anyway?") },
            confirmButton = { Button(onClick = { submit(saveAnyway = true, stay = duplicateStaysOnScreen) }) { Text("Save anyway") } },
            dismissButton = { OutlinedButton(onClick = { duplicate = null }) { Text("Cancel") } }
        )
    }
    if (editingSaved && saved != null) {
        TransactionEditor(
            existing = saved, state = state, viewModel = viewModel,
            onDismiss = { editingSaved = false },
            onSaved = { editingSaved = false },
            onDeleted = { editingSaved = false; savedId = null }
        )
    }
    if (showQuickSettings) {
        QuickAddSettingsDialog(prefs, state.categories.filter { it.type == CategoryType.EXPENSE }) {
            showQuickSettings = false
        }
    }
}

@Composable
private fun AccountPicker(
    label: String,
    accounts: List<AccountEntity>,
    selectedId: String,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.titleMedium)
        Box {
            OutlinedButton(onClick = { expanded = true }, enabled = accounts.isNotEmpty()) {
                Text(accounts.firstOrNull { it.id == selectedId }?.name ?: "Select account")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                accounts.forEach { account ->
                    DropdownMenuItem(text = { Text(account.name) }, onClick = {
                        onSelect(account.id); expanded = false
                    })
                }
            }
        }
    }
}

@Composable
private fun QuickAddSettingsDialog(prefs: FinancePreferences, categories: List<CategoryEntity>, onDismiss: () -> Unit) {
    var revision by remember { mutableIntStateOf(0) }
    var threshold by remember { mutableStateOf(java.math.BigDecimal.valueOf(prefs.thresholdPaise, 2).toPlainString()) }
    var defaultCategory by remember { mutableStateOf(prefs.defaultCategoryId) }
    var ruleLimit by remember { mutableStateOf("") }
    var ruleCategory by remember { mutableStateOf("") }
    val validThreshold = runCatching { MoneyMath.parsePaise(threshold, allowZero = true) }.isSuccess
    val rules = remember(revision) { prefs.rules() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Quick add settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Press Done for a small expense to add it immediately. You can edit or undo it on this screen.",
                    style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(value = threshold, onValueChange = { threshold = it },
                    label = { Text("Small amount limit (₹)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = !validThreshold, modifier = Modifier.fillMaxWidth())
                Text("Default category", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.forEach { category ->
                        FilterChip(selected = defaultCategory == category.id,
                            onClick = { defaultCategory = if (defaultCategory == category.id) "" else category.id },
                            label = { Text("${category.emoji} ${category.name}") })
                    }
                }
                Text("Amount rules", style = MaterialTheme.typography.titleSmall)
                rules.forEach { rule ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        val name = categories.firstOrNull { it.id == rule.categoryId }?.name ?: "Unknown"
                        Text("Up to ${MoneyMath.format(rule.maxPaise)} → $name", modifier = Modifier.weight(1f))
                        TextButton(onClick = { prefs.removeRule(rule.maxPaise); revision++ }) { Text("Remove") }
                    }
                }
                OutlinedTextField(value = ruleLimit, onValueChange = { ruleLimit = it },
                    label = { Text("Rule up to (₹)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth())
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    categories.forEach { category ->
                        FilterChip(selected = ruleCategory == category.id, onClick = { ruleCategory = category.id },
                            label = { Text("${category.emoji} ${category.name}") })
                    }
                }
                TextButton(
                    enabled = ruleCategory.isNotBlank() && runCatching { MoneyMath.parsePaise(ruleLimit) }.isSuccess,
                    onClick = {
                        prefs.putRule(MoneyMath.parsePaise(ruleLimit), ruleCategory)
                        ruleLimit = ""; ruleCategory = ""; revision++
                    }
                ) { Text("Add rule") }
            }
        },
        confirmButton = {
            Button(enabled = validThreshold, onClick = {
                prefs.thresholdPaise = MoneyMath.parsePaise(threshold, allowZero = true)
                prefs.defaultCategoryId = defaultCategory
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Close") } }
    )
}
