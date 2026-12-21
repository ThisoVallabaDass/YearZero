package com.yearzero.app.feature.finance.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class AccountType { BANK, CASH, WALLET }
enum class TransactionType { INCOME, EXPENSE, TRANSFER }
enum class CategoryType { INCOME, EXPENSE }
enum class TransactionSource { MANUAL, UPI_NOTIFICATION }
enum class AssetType { CASH, INVESTMENT, PROPERTY, OTHER }
enum class LiabilityType { LOAN, CREDIT_CARD, OTHER }

@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: AccountType,
    val openingBalancePaise: Long = 0L,
    val currencyCode: String = "INR",
    val isArchived: Boolean = false,
    val createdAtEpochMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "categories", indices = [Index(value = ["type", "name"], unique = true)])
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: CategoryType,
    val emoji: String,
    val isSystem: Boolean = true
)

@Entity(
    tableName = "transactions",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"], childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"], childColumns = ["destinationAccountId"],
            onDelete = ForeignKey.RESTRICT
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"], childColumns = ["categoryId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [
        Index("accountId"),
        Index("destinationAccountId"),
        Index("categoryId"),
        Index("occurredAtEpochMillis"),
        Index(value = ["externalReferenceHash"], unique = true)
    ]
)
data class TransactionEntity(
    @PrimaryKey val id: String,
    val type: TransactionType,
    val amountPaise: Long, // positive integer paise, never floating-point money
    val accountId: String,
    val destinationAccountId: String? = null, // non-null only for TRANSFER
    val categoryId: String? = null, // non-null for INCOME/EXPENSE
    val note: String = "",
    val occurredAtEpochMillis: Long = System.currentTimeMillis(),
    val createdAtEpochMillis: Long = System.currentTimeMillis(),
    val source: TransactionSource = TransactionSource.MANUAL,
    val externalReferenceHash: String? = null, // future dedupe; never store a UPI PIN
    val linkedAssetId: String? = null,
    val linkedLiabilityId: String? = null,
    @androidx.room.ColumnInfo(defaultValue = "0") val principalPaise: Long = 0L
)

@Entity(tableName = "budgets", foreignKeys = [ForeignKey(entity = CategoryEntity::class,
    parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("categoryId"), Index(value = ["categoryId", "yearMonth"], unique = true)])
data class BudgetEntity(
    @PrimaryKey val id: String,
    val categoryId: String,
    val limitPaise: Long,
    val yearMonth: String
)

@Entity(tableName = "savings_goals")
data class SavingsGoalEntity(
    @PrimaryKey val id: String,
    val name: String,
    val targetPaise: Long,
    val currentPaise: Long = 0L,
    val targetDateEpochMillis: Long? = null,
    val isArchived: Boolean = false
)

@Entity(tableName = "goal_contributions", foreignKeys = [ForeignKey(entity = SavingsGoalEntity::class,
    parentColumns = ["id"], childColumns = ["goalId"], onDelete = ForeignKey.RESTRICT)],
    indices = [Index("goalId")])
data class GoalContributionEntity(
    @PrimaryKey val id: String,
    val goalId: String,
    val amountPaise: Long,
    val occurredAtEpochMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "recurring_bills", foreignKeys = [
    ForeignKey(entity = AccountEntity::class, parentColumns = ["id"], childColumns = ["accountId"], onDelete = ForeignKey.RESTRICT),
    ForeignKey(entity = CategoryEntity::class, parentColumns = ["id"], childColumns = ["categoryId"], onDelete = ForeignKey.RESTRICT)
], indices = [Index("accountId"), Index("categoryId")])
data class RecurringBillEntity(
    @PrimaryKey val id: String,
    val name: String,
    val amountPaise: Long,
    val accountId: String,
    val categoryId: String,
    val dayOfMonth: Int,
    val nextDueEpochMillis: Long,
    val isActive: Boolean = true
)

@Entity(tableName = "assets")
data class AssetEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: AssetType,
    val valuePaise: Long,
    val updatedAtEpochMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "liabilities")
data class LiabilityEntity(
    @PrimaryKey val id: String,
    val name: String,
    val type: LiabilityType,
    val balancePaise: Long,
    val updatedAtEpochMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "net_worth_snapshots", indices = [Index(value = ["yearMonth"], unique = true)])
data class NetWorthSnapshotEntity(
    @PrimaryKey val id: String,
    val yearMonth: String,
    val netWorthPaise: Long
)

@Entity(tableName = "balance_checkpoints", indices = [Index("accountId"), Index(value = ["sourceHash"], unique = true)])
data class BalanceCheckpointEntity(
    @PrimaryKey val id: String,
    val accountId: String,
    val balancePaise: Long,
    val observedAtEpochMillis: Long,
    val sourceHash: String
)
