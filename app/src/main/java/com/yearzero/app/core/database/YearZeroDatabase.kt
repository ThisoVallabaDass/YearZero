package com.yearzero.app.core.database

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.yearzero.app.feature.daycycle.data.DayCycleDao
import com.yearzero.app.feature.daycycle.data.DayCycleEntity
import com.yearzero.app.feature.hydration.data.WaterDao
import com.yearzero.app.feature.hydration.data.WaterIntakeEntity
import com.yearzero.app.feature.impulse.data.ImpulseDao
import com.yearzero.app.feature.impulse.data.ImpulseEventEntity
import com.yearzero.app.feature.impulse.data.TriggerKeywordEntity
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
        TriggerKeywordEntity::class
    ],
    version = 2,
    exportSchema = true,
    autoMigrations = [AutoMigration(from = 1, to = 2)]
)
@TypeConverters(Converters::class)
abstract class YearZeroDatabase : RoomDatabase() {
    abstract fun dayCycleDao(): DayCycleDao
    abstract fun waterDao(): WaterDao
    abstract fun screenGuardDao(): ScreenGuardDao
    abstract fun impulseDao(): ImpulseDao

    companion object {
        const val NAME = "yearzero.db"

        fun build(context: Context): YearZeroDatabase =
            Room.databaseBuilder(context.applicationContext, YearZeroDatabase::class.java, NAME)
                .build()
    }
}
