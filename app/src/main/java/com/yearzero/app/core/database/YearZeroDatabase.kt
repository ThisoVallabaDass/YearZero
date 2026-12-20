package com.yearzero.app.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.yearzero.app.feature.daycycle.data.DayCycleDao
import com.yearzero.app.feature.daycycle.data.DayCycleEntity

/**
 * The single Room database for every feature. Each feature owns its entities and DAO;
 * new tables are added here with a migration (never destructive: this holds personal history).
 */
@Database(
    entities = [DayCycleEntity::class],
    version = 1,
    exportSchema = true
)
@TypeConverters(Converters::class)
abstract class YearZeroDatabase : RoomDatabase() {
    abstract fun dayCycleDao(): DayCycleDao

    companion object {
        const val NAME = "yearzero.db"

        fun build(context: Context): YearZeroDatabase =
            Room.databaseBuilder(context.applicationContext, YearZeroDatabase::class.java, NAME)
                .build()
    }
}
