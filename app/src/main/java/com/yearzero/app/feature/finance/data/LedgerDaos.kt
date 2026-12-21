package com.yearzero.app.feature.finance.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts WHERE isArchived = 0 ORDER BY type, name")
    fun observeActive(): Flow<List<AccountEntity>>

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int

    @Upsert suspend fun upsert(account: AccountEntity)
}

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY type, name")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT COUNT(*) FROM categories")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(categories: List<CategoryEntity>)
}

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY occurredAtEpochMillis DESC, createdAtEpochMillis DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM transactions WHERE externalReferenceHash = :reference)")
    suspend fun hasExternalReference(reference: String): Boolean

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun get(id: String): TransactionEntity?

    @Update
    suspend fun update(transaction: TransactionEntity): Int

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun delete(id: String): Int

    @Query("SELECT * FROM transactions WHERE type = 'EXPENSE' AND accountId = :accountId AND amountPaise = :amountPaise AND occurredAtEpochMillis BETWEEN :fromMillis AND :toMillis ORDER BY ABS(occurredAtEpochMillis - :atMillis) LIMIT 1")
    suspend fun possibleDuplicate(accountId: String, amountPaise: Long, fromMillis: Long, toMillis: Long, atMillis: Long): TransactionEntity?

    @Insert
    suspend fun insert(transaction: TransactionEntity)
}

@Dao
interface BalanceCheckpointDao {
    @Query("SELECT * FROM balance_checkpoints ORDER BY observedAtEpochMillis DESC")
    fun observeAll(): Flow<List<BalanceCheckpointEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(checkpoint: BalanceCheckpointEntity)
}
