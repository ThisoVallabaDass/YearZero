package com.yearzero.app.core.database

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.yearzero.app.feature.daycycle.data.DayCycleDao
import com.yearzero.app.feature.daycycle.data.DayCycleEntity
import com.yearzero.app.feature.health.data.BodyMetricEntity
import com.yearzero.app.feature.health.data.HealthDao
import com.yearzero.app.feature.health.data.MealLogEntity
import com.yearzero.app.feature.health.data.WorkoutSessionEntity
import com.yearzero.app.feature.health.data.WorkoutSetEntity
import com.yearzero.app.feature.hydration.data.WaterDao
import com.yearzero.app.feature.hydration.data.WaterIntakeEntity
import com.yearzero.app.feature.impulse.data.ImpulseDao
import com.yearzero.app.feature.impulse.data.ImpulseEventEntity
import com.yearzero.app.feature.impulse.data.TriggerKeywordEntity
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
        TriggerKeywordEntity::class,
        LearningRoadmapEntity::class,
        RoadmapTopicEntity::class,
        FlashcardEntity::class,
        QuizQuestionEntity::class,
        WeakConceptEntity::class,
        KnowledgeChunkEntity::class,
        KnowledgeChunkFts::class,
        DailyLifeSummaryEntity::class,
        BountyEventEntity::class,
        CaptainNoteEntity::class,
        NilaThreadEntity::class,
        NilaMessageEntity::class,
        WorkoutSessionEntity::class,
        WorkoutSetEntity::class,
        MealLogEntity::class,
        BodyMetricEntity::class
    ],
    version = 4,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)]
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

    companion object {
        const val NAME = "yearzero.db"

        fun build(context: Context): YearZeroDatabase =
            Room.databaseBuilder(context.applicationContext, YearZeroDatabase::class.java, NAME)
                .build()
    }
}
