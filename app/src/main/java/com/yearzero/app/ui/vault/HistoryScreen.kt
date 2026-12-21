package com.yearzero.app.ui.vault

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import com.yearzero.app.core.ui.motion.ExpandingSearchField
import com.yearzero.app.core.ui.motion.magnetic
import com.yearzero.app.core.ui.motion.rememberScrollTilt
import com.yearzero.app.core.ui.motion.velocityTilt
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yearzero.app.ui.voyage.BackTitle
import com.yearzero.app.feature.finance.data.TransactionType
import com.yearzero.app.feature.finance.data.TransactionEntity
import com.yearzero.app.feature.finance.domain.MoneyMath
import kotlinx.coroutines.launch
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private enum class HistoryFilter(val label: String, val type: TransactionType?) {
    ALL("All", null), EXPENSE("Expenses", TransactionType.EXPENSE),
    INCOME("Income", TransactionType.INCOME), TRANSFER("Transfers", TransactionType.TRANSFER)
}

@Composable
fun HistoryScreen(state: VaultState, viewModel: VaultViewModel?, onAdd: () -> Unit, onBack: () -> Unit) {
    if (!state.isReady) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(HistoryFilter.ALL) }
    // Keep the row snapshot taken when editing starts for repository concurrency checks.
    var editing by remember { mutableStateOf<TransactionEntity?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val deleted = viewModel?.pendingDeletedTransaction?.collectAsStateWithLifecycle()?.value
    LaunchedEffect(deleted?.id) {
        if (deleted != null && viewModel != null) {
            snackbar.currentSnackbarData?.dismiss()
            val result = snackbar.showSnackbar("Transaction deleted", actionLabel = "Undo",
                withDismissAction = true, duration = SnackbarDuration.Indefinite)
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.restoreTransaction(deleted) { failure ->
                    scope.launch { snackbar.showSnackbar(failure ?: "Transaction restored", withDismissAction = true) }
                }
            } else viewModel.dismissTransactionUndo(deleted.id)
        }
    }
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val grouped = remember(state.transactions, state.categories, state.accounts, query, filter, zone) {
        val categories = state.categories.associateBy { it.id }
        val accounts = state.accounts.associateBy { it.id }
        val search = query.trim()
        state.transactions.asSequence()
            .filter { filter.type == null || it.type == filter.type }
            .filter { tx ->
                search.isEmpty() || listOfNotNull(
                    tx.note, categories[tx.categoryId]?.name, accounts[tx.accountId]?.name,
                    accounts[tx.destinationAccountId]?.name, MoneyMath.format(tx.amountPaise),
                    BigDecimal.valueOf(tx.amountPaise, 2).toPlainString()
                ).any { it.contains(search, ignoreCase = true) }
            }
            .sortedByDescending { it.occurredAtEpochMillis }
            .groupBy { Instant.ofEpochMilli(it.occurredAtEpochMillis).atZone(zone).toLocalDate() }
    }
    val matchCount = grouped.values.sumOf { it.size }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val tilt = rememberScrollTilt(listState)
    Box(Modifier.fillMaxSize()) {
    LazyColumn(state = listState, modifier = Modifier.fillMaxSize().testTag("transaction_history"), contentPadding = PaddingValues(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                BackTitle("History", onBack)
                Text("Your income, expenses and transfers", color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (viewModel != null && state.transactions.isNotEmpty()) Text("Tap a transaction to edit",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
        if (state.transactions.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ExpandingSearchField(
                    query = query, onQueryChange = { query = it },
                    label = "Search history", placeholder = "Category, note, account or amount"
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    HistoryFilter.entries.forEach { choice ->
                        FilterChip(selected = filter == choice, onClick = { filter = choice },
                            label = { Text(choice.label) })
                    }
                }
                Text("$matchCount ${if (matchCount == 1) "transaction" else "transactions"}",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).magnetic(), shape = RoundedCornerShape(14.dp)) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Add transaction")
            }
        }
        if (state.transactions.isEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.ReceiptLong, null, tint = MaterialTheme.colorScheme.primary)
                        Text("No transactions yet", fontWeight = FontWeight.SemiBold)
                        Text("Add an income, expense or transfer to get started.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = onAdd) { Text("Add your first transaction") }
                    }
                }
            }
        } else if (grouped.isEmpty()) {
            item {
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("No matching transactions", fontWeight = FontWeight.SemiBold)
                        Text("Try another search or transaction type.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { query = ""; filter = HistoryFilter.ALL }) { Text("Clear filters") }
                    }
                }
            }
        } else {
            grouped.forEach { (date, transactions) ->
                item(key = "date_$date") {
                    val label = when (date) {
                        today -> "Today"
                        today.minusDays(1) -> "Yesterday"
                        else -> date.format(DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH))
                    }
                    Text(label, modifier = Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                items(transactions, key = { it.id }) { item ->
                    Surface(onClick = { editing = item }, enabled = viewModel != null,
                        modifier = Modifier.velocityTilt(tilt).testTag("history_transaction_${item.id}"),
                        shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        color = MaterialTheme.colorScheme.surface) {
                        Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp)) {
                            MoneyTransactionRow(item, state.accounts, state.categories)
                        }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(if (snackbar.currentSnackbarData != null) 88.dp else 4.dp)) }
    }
    SnackbarHost(snackbar, modifier = Modifier.align(Alignment.BottomCenter).imePadding().padding(16.dp))
    }
    val snapshot = editing
    if (snapshot != null && viewModel != null) {
        TransactionEditor(existing = snapshot, state = state, viewModel = viewModel,
            onDismiss = { editing = null },
            onSaved = {
                editing = null
                snackbar.currentSnackbarData?.dismiss()
                scope.launch { snackbar.showSnackbar("Transaction updated") }
            },
            onDeleted = {
                editing = null
            })
    }
}
