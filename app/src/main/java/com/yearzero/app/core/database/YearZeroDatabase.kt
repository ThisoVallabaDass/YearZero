package com.yearzero.app.core.database

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.DeleteTable
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.AutoMigrationSpec
import com.yearzero.app.feature.daycycle.data.DayCycleDao
import com.yearzero.app.feature.daycycle.data.DayCycleEntity
import com.yearzero.app.feature.finance.data.AccountDao
import com.yearzero.app.feature.finance.data.AccountEntity
import com.yearzero.app.feature.finance.data.AssetEntity
import com.yearzero.app.feature.finance.data.BalanceCheckpointDao
import com.yearzero.app.feature.finance.data.BalanceCheckpointEntity
import com.yearzero.app.feature.finance.data.BudgetDao
import com.yearzero.app.feature.finance.data.BudgetEntity
import com.yearzero.app.feature.finance.data.CategoryDao
import com.yearzero.app.feature.finance.data.CategoryEntity
import com.yearzero.app.feature.finance.data.GoalContributionEntity
import com.yearzero.app.feature.finance.data.LiabilityEntity
import com.yearzero.app.feature.finance.data.NetWorthDao
import com.yearzero.app.feature.finance.data.NetWorthSnapshotEntity
import com.yearzero.app.feature.finance.data.PendingUpiDao
import com.yearzero.app.feature.finance.data.PendingUpiEntity
import com.yearzero.app.feature.finance.data.RecurringBillDao
import com.yearzero.app.feature.finance.data.RecurringBillEntity
import com.yearzero.app.feature.finance.data.SavingsGoalDao
import com.yearzero.app.feature.finance.data.SavingsGoalEntity
import com.yearzero.app.feature.finance.data.TransactionDao
import com.yearzero.app.feature.finance.data.TransactionEntity
import com.yearzero.app.feature.health.data.BodyMetricEntity
import com.yearzero.app.feature.health.data.HealthDao
import com.yearzero.app.feature.health.data.MealLogEntity
import com.yearzero.app.feature.health.data.WorkoutSessionEntity
import com.yearzero.app.feature.health.data.WorkoutSetEntity
import com.yearzero.app.feature.hydration.data.WaterDao
import com.yearzero.app.feature.hydration.data.WaterIntakeEntity
import com.yearzero.app.feature.impulse.data.ImpulseDao
import com.yearzero.app.feature.impulse.data.ImpulseEventEntity
import com.yearzero.app.feature.learning.data.FlashcardEntity
import com.yearzero.app.feature.learning.data.KnowledgeChunkEntity
import com.yearzero.app.feature.learning.data.KnowledgeChunkFts
import com.yearzero.app.feature.learning.data.LearningDao
import com.yearzero.app.feature.learning.data.LearningRoadmapEntity
import com.yearzero.app.feature.learning.data.QuizQuestionEntity
import com.yearzero.app.feature.learning.data.RoadmapTopicEntity
import com.yearzero.app.feature.learning.data.WeakConceptEntity
import com.yearzero.app.feature.nila.data.BountyEventEntity
import com.yearzero.app.feature.nila.data.CaptainNoteEntity
import com.yearzero.app.feature.nila.data.DailyLifeSummaryEntity
import com.yearzero.app.feature.nila.data.NilaDao
import com.yearzero.app.feature.nila.data.NilaMessageEntity
import com.yearzero.app.feature.nila.data.NilaThreadEntity
import com.yearzero.app.feature.nila.data.TreatEntity
import com.yearzero.app.feature.nila.data.TreatTakenEntity
import com.yearzero.app.feature.screenguard.data.AppRestrictionRuleEntity
import com.yearzero.app.feature.screenguard.data.ScreenGuardDao
import com.yearzero.app.feature.screenguard.data.ShieldEventEntity

/**
 * The single Room database for every feature. Each feature owns its entities and DAO;
 * new tables are added with a migration (never destructive: this holds personal history).
 */
@Database(
    entities = [
        DayCycleEntity::class,
        WaterIntakeEntity::class,
        AppRestrictionRuleEntity::class,
        ShieldEventEntity::class,
        ImpulseEventEntity::class,
        LearningRoadmapEntity::class,
        RoadmapTopicEntity::class,
        FlashcardEntity::class,
        QuizQuestionEntity::class,
        WeakConceptEntity::class,
        KnowledgeChunkEntity::class,
        KnowledgeChunkFts::class,
        DailyLifeSummaryEntity::class,
        BountyEventEntity::class,
        TreatEntity::class,
        TreatTakenEntity::class,
        CaptainNoteEntity::class,
        NilaThreadEntity::class,
        NilaMessageEntity::class,
        WorkoutSessionEntity::class,
        WorkoutSetEntity::class,
        MealLogEntity::class,
        BodyMetricEntity::class,
        // The Vault. Table and column names match Money OS, so its backups restore directly.
        AccountEntity::class,
        CategoryEntity::class,
        TransactionEntity::class,
        PendingUpiEntity::class,
        BudgetEntity::class,
        SavingsGoalEntity::class,
        GoalContributionEntity::class,
        RecurringBillEntity::class,
        AssetEntity::class,
        LiabilityEntity::class,
        NetWorthSnapshotEntity::class,
        BalanceCheckpointEntity::class
    ],
    version = 10,
    exportSchema = true,
    autoMigrations = [
        AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4),
        AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6),
        AutoMigration(from = 6, to = 7, spec = YearZeroDatabase.DropTriggerWords::class),
        AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9),
        AutoMigration(from = 9, to = 10)
    ]
)
@TypeConverters(Converters::class)
abstract class YearZeroDatabase : RoomDatabase() {
    abstract fun dayCycleDao(): DayCycleDao
    abstract fun waterDao(): WaterDao
    abstract fun screenGuardDao(): ScreenGuardDao
    abstract fun impulseDao(): ImpulseDao
    abstract fun learningDao(): LearningDao
    abstract fun nilaDao(): NilaDao
    abstract fun healthDao(): HealthDao

    // The Vault
    abstract fun accounts(): AccountDao
    abstract fun categories(): CategoryDao
    abstract fun transactions(): TransactionDao
    abstract fun pendingUpi(): PendingUpiDao
    abstract fun budgets(): BudgetDao
    abstract fun goals(): SavingsGoalDao
    abstract fun bills(): RecurringBillDao
    abstract fun netWorth(): NetWorthDao
    abstract fun balanceCheckpoints(): BalanceCheckpointDao

    /** Trigger words went away with the accessibility service that matched them. */
    @DeleteTable(tableName = "trigger_keywords")
    class DropTriggerWords : AutoMigrationSpec

    companion object {
        const val NAME = "yearzero.db"

        fun build(context: Context): YearZeroDatabase =
            Room.databaseBuilder(context.applicationContext, YearZeroDatabase::class.java, NAME)
                .build()
    }
}
