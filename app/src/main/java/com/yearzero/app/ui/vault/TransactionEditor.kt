package com.yearzero.app.ui.vault

import com.yearzero.app.core.ui.motion.HoldToConfirmButton
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yearzero.app.feature.finance.data.AccountEntity
import com.yearzero.app.feature.finance.data.CategoryType
import com.yearzero.app.feature.finance.data.TransactionEntity
import com.yearzero.app.feature.finance.data.TransactionType
import com.yearzero.app.feature.finance.domain.MoneyMath
import java.math.BigDecimal
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Edits the original snapshot so a concurrent change cannot silently overwrite the ledger. */
@Composable
fun TransactionEditor(
    existing: TransactionEntity,
    state: VaultState,
    viewModel: VaultViewModel,
    onDismiss: () -> Unit,
    onSaved: () -> Unit,
    onDeleted: () -> Unit
) {
    var amount by rememberSaveable(existing.id) {
        mutableStateOf(BigDecimal.valueOf(existing.amountPaise, 2).toPlainString())
    }
    var accountId by rememberSaveable(existing.id) { mutableStateOf(existing.accountId) }
    var destinationId by rememberSaveable(existing.id) { mutableStateOf(existing.destinationAccountId.orEmpty()) }
    var categoryId by rememberSaveable(existing.id) { mutableStateOf(existing.categoryId.orEmpty()) }
    var note by rememberSaveable(existing.id) { mutableStateOf(existing.note) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var confirmingDelete by rememberSaveable(existing.id) { mutableStateOf(false) }
    val isTransfer = existing.type == TransactionType.TRANSFER
    val typeLabel = existing.type.name.lowercase(Locale.ENGLISH)
    val categories = state.categories.filter {
        it.type == if (existing.type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE
    }
    val validAmount = runCatching { MoneyMath.parsePaise(amount) }.isSuccess
    val canSave = validAmount && state.accounts.any { it.id == accountId } &&
        if (isTransfer) state.accounts.any { it.id == destinationId && it.id != accountId }
        else categories.any { it.id == categoryId }

    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { if (!saving) confirmingDelete = false },
            title = { Text("Delete transaction?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Remove this ${MoneyMath.format(existing.amountPaise)} $typeLabel from History? Your account balances will update.")
                    Text("You can undo immediately after deleting.", style = MaterialTheme.typography.bodySmall)
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                HoldToConfirmButton(text = if (saving) "Deleting…" else "Hold to delete", enabled = !saving,
                    onConfirm = {
                        saving = true
                        error = null
                        viewModel.deleteTransaction(existing) { failure ->
                            saving = false
                            if (failure == null) onDeleted() else error = failure
                        }
                    })
            },
            dismissButton = { TextButton(enabled = !saving, onClick = { confirmingDelete = false; error = null }) { Text("Keep transaction") } }
        )
        return
    }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        title = { Text("Edit $typeLabel") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).testTag("transaction_editor"),
                verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(Instant.ofEpochMilli(existing.occurredAtEpochMillis).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("d MMM yyyy · h:mm a", Locale.ENGLISH)),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedTextField(
                    value = amount, onValueChange = { amount = it; error = null }, enabled = !saving,
                    label = { Text("Amount") }, prefix = { Text("₹") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = amount.isNotBlank() && !validAmount,
                    supportingText = if (amount.isNotBlank() && !validAmount) ({ Text("Enter a positive amount with at most 2 decimals.") }) else null,
                    modifier = Modifier.fillMaxWidth().testTag("edit_transaction_amount")
                )
                EditorAccountPicker(if (isTransfer) "From account" else "Account", state.accounts, accountId, !saving) {
                    accountId = it
                    if (destinationId == it) destinationId = ""
                    error = null
                }
                if (isTransfer) {
                    EditorAccountPicker("To account", state.accounts.filter { it.id != accountId }, destinationId, !saving) {
                        destinationId = it; error = null
                    }
                    Text("Transfers move money between your accounts.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Category", style = MaterialTheme.typography.titleSmall)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            categories.forEach { category ->
                                FilterChip(selected = categoryId == category.id, enabled = !saving,
                                    onClick = { categoryId = category.id; error = null },
                                    label = { Text("${category.emoji} ${category.name}") })
                            }
                        }
                    }
                }
                OutlinedTextField(value = note, onValueChange = { if (it.length <= 300) { note = it; error = null } },
                    enabled = !saving, label = { Text("Note (optional)") }, maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("edit_transaction_note"))
                error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                TextButton(enabled = !saving, modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    onClick = { confirmingDelete = true; error = null }) { Text("Delete transaction") }
            }
        },
        confirmButton = {
            Button(enabled = !saving && canSave, onClick = {
                saving = true
                error = null
                viewModel.updateTransaction(existing, amount, accountId,
                    if (isTransfer) null else categoryId,
                    if (isTransfer) destinationId else null, note) { failure ->
                    saving = false
                    if (failure == null) onSaved() else error = failure
                }
            }) { Text(if (saving) "Saving…" else "Save changes") }
        },
        dismissButton = { TextButton(enabled = !saving, onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun EditorAccountPicker(label: String, accounts: List<AccountEntity>, selectedId: String,
                                enabled: Boolean, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Box {
            OutlinedButton(onClick = { expanded = true }, enabled = enabled && accounts.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
                Text(accounts.firstOrNull { it.id == selectedId }?.name ?: "Choose account")
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                accounts.forEach { account ->
                    DropdownMenuItem(text = { Text(account.name) }, onClick = { onSelect(account.id); expanded = false })
                }
            }
        }
    }
}
