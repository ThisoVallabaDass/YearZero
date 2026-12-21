package com.yearzero.app.ui.vault

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yearzero.app.feature.finance.data.AccountEntity
import com.yearzero.app.feature.finance.data.CategoryEntity
import com.yearzero.app.feature.finance.data.TransactionEntity
import com.yearzero.app.feature.finance.data.TransactionType
import com.yearzero.app.feature.finance.domain.MoneyMath
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun MoneyTransactionRow(
    transaction: TransactionEntity,
    accounts: List<AccountEntity>,
    categories: List<CategoryEntity>
) {
    val category = categories.firstOrNull { it.id == transaction.categoryId }
    val destination = accounts.firstOrNull { it.id == transaction.destinationAccountId }
    val fromAccount = accounts.firstOrNull { it.id == transaction.accountId }
    val title = when (transaction.type) {
        TransactionType.TRANSFER -> "Transfer to ${destination?.name ?: "account"}"
        else -> category?.name ?: "Uncategorized"
    }
    val label = when (transaction.type) {
        TransactionType.INCOME -> "+${MoneyMath.format(transaction.amountPaise)}"
        TransactionType.EXPENSE -> "−${MoneyMath.format(transaction.amountPaise)}"
        TransactionType.TRANSFER -> MoneyMath.format(transaction.amountPaise)
    }
    val date = Instant.ofEpochMilli(transaction.occurredAtEpochMillis)
        .atZone(ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("dd MMM · h:mm a", Locale.ENGLISH))

    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = if (transaction.type == TransactionType.TRANSFER) "🔁" else category?.emoji ?: "💸",
            style = MaterialTheme.typography.headlineSmall
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(
                label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (transaction.type == TransactionType.INCOME) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface
            )
            Text(
                listOfNotNull(fromAccount?.name, date).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (transaction.note.isNotBlank()) {
                Text(transaction.note, style = MaterialTheme.typography.bodySmall, maxLines = 2,
                    overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun StatCard(label: String, amountPaise: Long, modifier: Modifier = Modifier) {
    Card(modifier = modifier) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(MoneyMath.format(amountPaise), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
    }
}
