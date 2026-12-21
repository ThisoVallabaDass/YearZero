package com.yearzero.app.ui.vault

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.DateFormat
import java.util.Date
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yearzero.app.ui.voyage.BackTitle
import com.yearzero.app.feature.finance.data.CategoryType
import com.yearzero.app.feature.finance.InsertResult
import com.yearzero.app.feature.finance.data.PendingUpiEntity
import com.yearzero.app.feature.finance.data.TransactionType
import com.yearzero.app.feature.finance.domain.MoneyMath
import com.yearzero.app.feature.finance.domain.MealSuggestions
import com.yearzero.app.core.ui.motion.ProgressButton
import com.yearzero.app.feature.finance.capture.CaptureSources
import java.math.BigDecimal

@Composable
fun ReviewScreen(state: VaultState, viewModel: VaultViewModel, onBack: () -> Unit, onSettings: () -> Unit,
                   reviewPaymentId: String? = null, onReviewPaymentShown: () -> Unit = {}) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    var highlightedPayment by rememberSaveable { mutableStateOf<String?>(null) }
    var quickChoicePayment by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedPayment by rememberSaveable { mutableStateOf<String?>(null) }
    var preselectedPayment by rememberSaveable { mutableStateOf<String?>(null) }
    var preselectedCategory by rememberSaveable { mutableStateOf<String?>(null) }
    var preselectedMeal by rememberSaveable { mutableStateOf<String?>(null) }
    var alreadyReviewed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(reviewPaymentId, state.isReady, state.pendingUpi) {
        if (reviewPaymentId != null && state.isReady) {
            val index = state.pendingUpi.indexOfFirst { it.id == reviewPaymentId }
            if (index >= 0) {
                highlightedPayment = reviewPaymentId
                quickChoicePayment = reviewPaymentId
                preselectedPayment = null
                preselectedCategory = null
                preselectedMeal = null
                alreadyReviewed = false
                // Header, import tools, and section heading precede pending payment cards.
                listState.scrollToItem(index + 3)
            } else alreadyReviewed = true
            onReviewPaymentShown()
        }
    }
    val quickPayment = state.pendingUpi.firstOrNull { it.id == quickChoicePayment }
    if (quickPayment != null) {
        val suggestedMeal = MealSuggestions.suggest(quickPayment.amountPaise, quickPayment.occurredAtEpochMillis,
            state.transactions, payee = quickPayment.payee)
        val largeText = LocalDensity.current.fontScale > 1.25f || LocalConfiguration.current.screenWidthDp < 360
        val choices = listOf("Food", "Shopping", "Transport", "Other")
            .mapNotNull { name -> state.categories.firstOrNull { it.name == name && it.type == CategoryType.EXPENSE } }
        AlertDialog(
            onDismissRequest = { quickChoicePayment = null },
            title = { Text("What was it for?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(quickPayment.amountPaise?.let(MoneyMath::format) ?: "Amount not shown",
                        style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface)
                    quickPayment.payee?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    if (suggestedMeal != null) Text("Possible ${suggestedMeal.label.lowercase()} based on time and amount",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                    choices.chunked(if (largeText) 1 else 2).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            row.forEach { category ->
                                OutlinedButton(onClick = {
                                    preselectedPayment = quickPayment.id
                                    preselectedCategory = category.id
                                    preselectedMeal = if (category.name == "Food") suggestedMeal?.label else null
                                    expandedPayment = quickPayment.id
                                    quickChoicePayment = null
                                }, modifier = Modifier.weight(1f).heightIn(min = 56.dp)) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(category.emoji)
                                        Text(if (category.name == "Food" && suggestedMeal != null) suggestedMeal.label else category.name)
                                    }
                                }
                            }
                            if (row.size == 1 && !largeText) androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                        }
                    }
                    Text("Review the payment before saving.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = {
                expandedPayment = quickPayment.id; quickChoicePayment = null
            }) { Text("Review details") } },
            dismissButton = { TextButton(onClick = { quickChoicePayment = null }) { Text("Later") } }
        )
    }
    val importResult by viewModel.smsImportResult.collectAsStateWithLifecycle()
    val importing by viewModel.smsImportRunning.collectAsStateWithLifecycle()
    val importError by viewModel.smsImportError.collectAsStateWithLifecycle()
    var showSmsDisclosure by rememberSaveable { mutableStateOf(false) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    val smsPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permissionDenied = !granted
        if (granted) viewModel.importRecentSms()
    }
    if (showSmsDisclosure) SmsDisclosure(automatic = false, onDismiss = { showSmsDisclosure = false },
        onAccept = { showSmsDisclosure = false; smsPermission.launch(Manifest.permission.READ_SMS) })
    if (!state.isReady) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag("payment_inbox"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp)
    ) {
        item {
            if (alreadyReviewed) Text("This payment has already been reviewed.", color = MaterialTheme.colorScheme.primary)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                BackTitle("Review payments", onBack)
                Text("Your balance updates only after you confirm.", color = MaterialTheme.colorScheme.onSurfaceVariant)
                CaptureStatusCard(onSettings = onSettings)
            }
        }
        item {
            Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
                colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Missing a payment?", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    Text("Check the 10 newest SMS on this phone.", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedButton(onClick = {
                        permissionDenied = false
                        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED)
                            viewModel.importRecentSms()
                        else showSmsDisclosure = true
                    }, enabled = !importing) { Text(if (importing) "Checking messages…" else "Review last 10 SMS") }
                    importResult?.let { result ->
                        Text("${result.scanned} checked · ${result.added} new transactions · ${result.alreadySeen} already reviewed or detected")
                        Text("${result.credits} credit messages · ${result.skipped} other / unrecognized messages")
                    }
                    if (permissionDenied) Text("Allow SMS access to scan your inbox. Notification capture remains available.")
                    if (importError != null) Text(importError!!, color = MaterialTheme.colorScheme.error)
                    if (permissionDenied || importError != null) {
                        TextButton(onClick = {
                            context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                android.net.Uri.parse("package:${context.packageName}")))
                        }) { Text("Open Android app settings") }
                    }
                }
            }
        }
        if (state.pendingUpi.isEmpty()) {
            item {
                Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp)) {
                    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                        Text("All caught up", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("New detected payments appear here. You can also scan recent SMS above.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        } else {
            item { Text("${state.pendingUpi.size} to review · newest first", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold) }
            items(state.pendingUpi, key = { it.id }) { item ->
                PendingUpiCard(item, state, viewModel, item.id == highlightedPayment,
                    if (item.id == preselectedPayment) preselectedCategory else null,
                    if (item.id == preselectedPayment) preselectedMeal else null,
                    expanded = item.id == expandedPayment,
                    onReview = {
                        highlightedPayment = item.id; quickChoicePayment = item.id
                        preselectedPayment = null; preselectedCategory = null; preselectedMeal = null
                    },
                    onCollapse = { expandedPayment = null })
            }
        }
    }
}

@Composable
private fun PendingUpiCard(item: PendingUpiEntity, state: VaultState, viewModel: VaultViewModel,
                           highlighted: Boolean = false, preselectedCategory: String? = null, preselectedMeal: String? = null,
                           expanded: Boolean, onReview: () -> Unit, onCollapse: () -> Unit) {
    val name = CaptureSources.label(item.sourcePackage)
    var amount by rememberSaveable(item.id) { mutableStateOf(item.amountPaise?.let { BigDecimal.valueOf(it, 2).toPlainString() }.orEmpty()) }
    var selectedAccount by rememberSaveable(item.id) { mutableStateOf("") }
    var selectedCategory by rememberSaveable(item.id) { mutableStateOf("") }
    var selectedMeal by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    var selectedAssetId by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    var selectedLiabilityId by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    var principal by rememberSaveable(item.id) { mutableStateOf("0") }
    var note by rememberSaveable(item.id) { mutableStateOf(item.payee?.let { "Paid to $it" }.orEmpty()) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var duplicate by remember { mutableStateOf<InsertResult.PossibleDuplicate?>(null) }
    var menuExpanded by remember { mutableStateOf(false) }
    val suggestedMeal = if (item.type == TransactionType.EXPENSE)
        MealSuggestions.suggest(item.amountPaise, item.occurredAtEpochMillis,
            state.transactions, payee = item.payee) else null
    val categories = state.categories.filter { it.type == if (item.type == TransactionType.INCOME) CategoryType.INCOME else CategoryType.EXPENSE }
    val submit: (Boolean) -> Unit = { saveAnyway ->
        saving = true
        error = null
        val recordedNote = if (selectedCategory == "expense_food" && selectedMeal != null)
            listOfNotNull(selectedMeal, note.trim().takeIf { it.isNotEmpty() }).joinToString(" - ").take(300)
            else note
        viewModel.confirmUpi(item, amount, selectedAccount, selectedCategory, recordedNote,
            saveAnyway, selectedAssetId, selectedLiabilityId, principal) { result, failure ->
            saving = false
            when (result) {
                InsertResult.Inserted -> duplicate = null
                is InsertResult.PossibleDuplicate -> duplicate = result
                null -> error = failure
            }
        }
    }

    LaunchedEffect(preselectedCategory, preselectedMeal) {
        if (preselectedCategory != null && categories.any { it.id == preselectedCategory }) {
            selectedCategory = preselectedCategory
            selectedMeal = preselectedMeal
        }
    }
    LaunchedEffect(item.id, categories) {
        val suggested = when (item.purposeHint) {
            "INVESTMENT" -> "expense_investment"
            "DEBT" -> "expense_debt_payment"
            else -> null
        }
        if (selectedCategory.isBlank()) {
            val fromRules = viewModel.suggestCategory(item)
                ?.takeIf { id -> categories.any { it.id == id } }
            selectedCategory = suggested?.takeIf { id -> categories.any { it.id == id } }
                ?: fromRules.orEmpty()
        }
    }

    LaunchedEffect(state.accounts) {
        if (state.accounts.none { it.id == selectedAccount }) {
            selectedAccount = viewModel.payingAccount(state.accounts)?.id.orEmpty()
        }
    }

    Card(Modifier.fillMaxWidth().testTag("payment_${item.id}"), shape = RoundedCornerShape(16.dp),
        colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(name.uppercase(), fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(item.amountPaise?.let(MoneyMath::format) ?: "Amount not shown",
                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(item.occurredAtEpochMillis)),
                style = MaterialTheme.typography.bodySmall)
            if (!item.payee.isNullOrBlank()) Text("Recipient: ${item.payee}")
            if (suggestedMeal != null && !expanded) {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(10.dp)) {
                    Text("${suggestedMeal.label} may fit", modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.labelMedium)
                }
            }
            if (!expanded) {
                Button(onClick = onReview, modifier = Modifier.fillMaxWidth()) { Text("Review payment") }
                return@Column
            }
            OutlinedTextField(
                value = amount, onValueChange = { amount = it; error = null },
                label = { Text("Amount to record") }, prefix = { Text("₹") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Text(if (item.type == TransactionType.INCOME) "Receiving account" else "Paying account",
                style = MaterialTheme.typography.titleSmall)
            Box {
                OutlinedButton(onClick = { menuExpanded = true }) {
                    Text(state.accounts.firstOrNull { it.id == selectedAccount }?.name ?: "Choose account")
                }
                DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                    state.accounts.forEach { account ->
                        DropdownMenuItem(text = { Text(account.name) }, onClick = {
                            selectedAccount = account.id; menuExpanded = false
                        })
                    }
                }
            }
            Text(if (item.type == TransactionType.INCOME) "Income category" else "What was it for?",
                style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                categories.forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category.id,
                        onClick = {
                            selectedCategory = category.id; selectedMeal = null; error = null
                            if (category.id != "expense_investment") selectedAssetId = null
                            if (category.id != "expense_debt_payment") selectedLiabilityId = null
                        },
                        label = { Text("${category.emoji} ${category.name}") }
                    )
                }
            }
            if (item.purposeHint == "INVESTMENT") {
                Text("Investment debit · link to an asset if you track its value.", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.assets.forEach { asset -> FilterChip(selected = selectedAssetId == asset.id,
                        onClick = { selectedAssetId = if (selectedAssetId == asset.id) null else asset.id },
                        label = { Text(asset.name) }) }
                }
                if (state.assets.isEmpty()) Text("Add an investment asset under Net worth to link future SIPs.",
                    style = MaterialTheme.typography.bodySmall)
            }
            if (item.purposeHint == "DEBT") {
                Text("Debt payment · choose a liability and enter only the principal repaid. Interest stays an expense.",
                    style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    state.liabilities.forEach { liability -> FilterChip(selected = selectedLiabilityId == liability.id,
                        onClick = { selectedLiabilityId = if (selectedLiabilityId == liability.id) null else liability.id },
                        label = { Text(liability.name) }) }
                }
                if (selectedLiabilityId != null) OutlinedTextField(value = principal,
                    onValueChange = { principal = it }, label = { Text("Principal repaid (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), singleLine = true)
                if (state.liabilities.isEmpty()) Text("Add a liability under Net worth to link future payments.",
                    style = MaterialTheme.typography.bodySmall)
            }
            item.bankBalancePaise?.let { bankBalance ->
                Text("Bank alert reports available balance ${MoneyMath.format(bankBalance)}. After confirmation, Accounts will compare it with the ledger; it will not change the ledger balance.",
                    style = MaterialTheme.typography.bodySmall)
            }
            val mealChoice = selectedMeal ?: suggestedMeal?.label
            if (mealChoice != null) {
                FilterChip(selected = selectedMeal == mealChoice && selectedCategory == "expense_food",
                    onClick = {
                        selectedMeal = if (selectedMeal == mealChoice) null else mealChoice
                        if (selectedMeal != null) selectedCategory = "expense_food"
                    }, label = { Text(if (selectedMeal != null) "$mealChoice selected" else "Mark as $mealChoice") })
            }
            OutlinedTextField(
                value = note, onValueChange = { if (it.length <= 300) note = it },
                label = { Text("Note (optional)") },
                modifier = Modifier.fillMaxWidth(), maxLines = 2
            )
            if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error)
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                ProgressButton(text = if (item.type == TransactionType.INCOME) "Confirm income" else "Confirm expense",
                    loading = saving, onClick = { submit(false) },
                    enabled = selectedCategory.isNotBlank() && selectedAccount.isNotBlank())
                TextButton(onClick = {
                    saving = true
                    viewModel.dismissUpi(item.id) { failure ->
                        saving = false; error = failure
                    }
                }, enabled = !saving, modifier = Modifier.fillMaxWidth()) { Text("Ignore suggestion") }
            }
            Text("If this was a transfer to your own account, ignore this suggestion and record a Transfer instead.",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = onCollapse, enabled = !saving, modifier = Modifier.fillMaxWidth()) { Text("Collapse details") }
        }
    }
    duplicate?.let { match ->
        AlertDialog(
            onDismissRequest = { duplicate = null },
            title = { Text("Possible duplicate") },
            text = { Text("Looks like a duplicate from ${match.minutesAgo}m ago. Save anyway?") },
            confirmButton = { Button(onClick = { submit(true) }, enabled = !saving) { Text("Save anyway") } },
            dismissButton = { OutlinedButton(onClick = { duplicate = null }, enabled = !saving) { Text("Cancel") } }
        )
    }
}
