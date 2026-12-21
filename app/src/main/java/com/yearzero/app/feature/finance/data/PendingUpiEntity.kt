package com.yearzero.app.feature.finance.data

import androidx.room.Entity
import androidx.room.ColumnInfo
import androidx.room.Index
import androidx.room.PrimaryKey

enum class PendingUpiStatus { PENDING, CONFIRMED, DISMISSED }

/** Only extracted fields are kept. The original notification text is never persisted. */
@Entity(tableName = "pending_upi", indices = [Index("createdAtEpochMillis")])
data class PendingUpiEntity(
    @PrimaryKey val id: String, // SHA-256 fingerprint, NOT plaintext notification contents
    val sourcePackage: String,
    val amountPaise: Long?, // null when notification does not disclose an amount
    val payee: String?,
    val occurredAtEpochMillis: Long,
    val createdAtEpochMillis: Long = System.currentTimeMillis(),
    val status: PendingUpiStatus = PendingUpiStatus.PENDING,
    @ColumnInfo(defaultValue = "EXPENSE") val type: TransactionType = TransactionType.EXPENSE,
    val bankBalancePaise: Long? = null,
    val purposeHint: String? = null
)
