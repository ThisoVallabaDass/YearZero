package com.yearzero.app.feature.finance.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao interface BudgetDao {
    @Query("SELECT * FROM budgets ORDER BY yearMonth DESC, categoryId")
    fun observeAll(): Flow<List<BudgetEntity>>
    @Upsert suspend fun upsert(item: BudgetEntity)
}

@Dao interface SavingsGoalDao {
    @Query("SELECT * FROM savings_goals WHERE isArchived = 0 ORDER BY name")
    fun observeActive(): Flow<List<SavingsGoalEntity>>
    @Query("SELECT * FROM goal_contributions ORDER BY occurredAtEpochMillis DESC")
    fun observeContributions(): Flow<List<GoalContributionEntity>>
    @Query("SELECT * FROM savings_goals WHERE id = :id LIMIT 1")
    suspend fun get(id: String): SavingsGoalEntity?
    @Upsert suspend fun upsert(item: SavingsGoalEntity)
    @Insert suspend fun insertContribution(item: GoalContributionEntity)
}

@Dao interface RecurringBillDao {
    @Query("SELECT * FROM recurring_bills ORDER BY nextDueEpochMillis")
    fun observeAll(): Flow<List<RecurringBillEntity>>
    @Query("SELECT * FROM recurring_bills WHERE id = :id LIMIT 1")
    suspend fun get(id: String): RecurringBillEntity?
    @Upsert suspend fun upsert(item: RecurringBillEntity)
}
