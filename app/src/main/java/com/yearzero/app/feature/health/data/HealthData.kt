package com.yearzero.app.feature.health.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

enum class WorkoutSplit(val label: String) {
    PUSH("Push"), PULL("Pull"), LEGS("Legs"), CARDIO("Cardio"), CUSTOM("Custom"),
    /** A planned rest day: keeps the nudge quiet but is not a workout. */
    REST("Rest day")
}

/** A session is saved the moment it starts, so nothing is lost if the app is closed mid-workout. */
@Entity(tableName = "workout_sessions", indices = [Index("logical_date")])
data class WorkoutSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "logical_date") val logicalDate: LocalDate,
    @ColumnInfo(name = "split") val split: WorkoutSplit,
    @ColumnInfo(name = "started_at_millis") val startedAtMillis: Long,
    /** Null while the workout is still running. */
    @ColumnInfo(name = "duration_minutes") val durationMinutes: Int? = null,
    @ColumnInfo(name = "notes") val notes: String = ""
)

@Entity(
    tableName = "workout_sets",
    foreignKeys = [ForeignKey(WorkoutSessionEntity::class, ["id"], ["session_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("session_id"), Index("exercise")]
)
data class WorkoutSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "session_id") val sessionId: Long,
    @ColumnInfo(name = "exercise") val exercise: String,
    @ColumnInfo(name = "reps") val reps: Int,
    /** 0 = bodyweight. */
    @ColumnInfo(name = "weight_kg") val weightKg: Double
)

enum class MealSlot(val label: String) {
    BREAKFAST("Breakfast"), LUNCH("Lunch"), DINNER("Dinner"), POST_WORKOUT("Post-workout"), SNACK("Snack")
}

enum class MealQuality(val label: String) { CLEAN("Clean"), BALANCED("Balanced"), JUNK("Junk") }

@Entity(tableName = "meal_logs", indices = [Index("logical_date")])
data class MealLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "logical_date") val logicalDate: LocalDate,
    @ColumnInfo(name = "eaten_at_millis") val eatenAtMillis: Long,
    @ColumnInfo(name = "slot") val slot: MealSlot,
    @ColumnInfo(name = "quality") val quality: MealQuality,
    @ColumnInfo(name = "description") val description: String = "",
    @ColumnInfo(name = "protein_g") val proteinG: Int? = null,
    @ColumnInfo(name = "calories") val calories: Int? = null
)

@Entity(tableName = "body_metrics")
data class BodyMetricEntity(
    @PrimaryKey @ColumnInfo(name = "logical_date") val logicalDate: LocalDate,
    @ColumnInfo(name = "weight_kg") val weightKg: Double? = null,
    @ColumnInfo(name = "steps") val steps: Int? = null
)

@Dao
interface HealthDao {
    // Workouts
    @Query("SELECT * FROM workout_sessions WHERE duration_minutes IS NULL ORDER BY id DESC LIMIT 1")
    fun observeRunning(): Flow<WorkoutSessionEntity?>

    @Query("SELECT * FROM workout_sessions WHERE duration_minutes IS NULL ORDER BY id DESC LIMIT 1")
    suspend fun running(): WorkoutSessionEntity?

    @Query("SELECT * FROM workout_sessions WHERE duration_minutes IS NOT NULL ORDER BY started_at_millis DESC LIMIT :limit")
    fun observeFinished(limit: Int): Flow<List<WorkoutSessionEntity>>

    @Query("SELECT * FROM workout_sessions WHERE logical_date = :date AND duration_minutes IS NOT NULL")
    suspend fun finishedOn(date: LocalDate): List<WorkoutSessionEntity>

    @Query("SELECT DISTINCT logical_date FROM workout_sessions WHERE duration_minutes IS NOT NULL AND split != 'REST' ORDER BY logical_date DESC LIMIT 400")
    fun observeWorkoutDays(): Flow<List<LocalDate>>

    @Query("SELECT DISTINCT logical_date FROM workout_sessions WHERE duration_minutes IS NOT NULL AND split != 'REST' AND logical_date >= :from")
    suspend fun workoutDaysSince(from: LocalDate): List<LocalDate>

    @Query("SELECT * FROM workout_sessions WHERE id = :id")
    suspend fun session(id: Long): WorkoutSessionEntity?

    @Insert
    suspend fun insertSession(session: WorkoutSessionEntity): Long

    @Update
    suspend fun updateSession(session: WorkoutSessionEntity)

    @Query("DELETE FROM workout_sessions WHERE id = :id")
    suspend fun deleteSession(id: Long)

    @Query("SELECT * FROM workout_sets WHERE session_id = :sessionId ORDER BY id")
    fun observeSets(sessionId: Long): Flow<List<WorkoutSetEntity>>

    @Query("SELECT * FROM workout_sets WHERE session_id = :sessionId ORDER BY id")
    suspend fun sets(sessionId: Long): List<WorkoutSetEntity>

    @Insert
    suspend fun insertSet(set: WorkoutSetEntity): Long

    @Query("DELETE FROM workout_sets WHERE id = :id")
    suspend fun deleteSet(id: Long)

    /** Every earlier set of an exercise, for "last time" and personal records. */
    @Query("SELECT * FROM workout_sets WHERE exercise = :exercise COLLATE NOCASE AND session_id < :beforeSession ORDER BY id DESC")
    suspend fun earlierSets(exercise: String, beforeSession: Long): List<WorkoutSetEntity>

    @Query(
        "SELECT exercise FROM workout_sets s JOIN workout_sessions w ON w.id = s.session_id WHERE w.split = :split " +
            "GROUP BY exercise COLLATE NOCASE ORDER BY MAX(s.id) DESC LIMIT 12"
    )
    fun observeRecentExercises(split: WorkoutSplit): Flow<List<String>>

    // Meals
    @Query("SELECT * FROM meal_logs WHERE logical_date = :date ORDER BY eaten_at_millis")
    fun observeMeals(date: LocalDate): Flow<List<MealLogEntity>>

    @Query("SELECT * FROM meal_logs WHERE logical_date = :date ORDER BY eaten_at_millis")
    suspend fun meals(date: LocalDate): List<MealLogEntity>

    @Insert
    suspend fun insertMeal(meal: MealLogEntity): Long

    @Query("DELETE FROM meal_logs WHERE id = :id")
    suspend fun deleteMeal(id: Long)

    // Body
    @Query("SELECT * FROM body_metrics WHERE logical_date = :date")
    fun observeMetric(date: LocalDate): Flow<BodyMetricEntity?>

    @Query("SELECT * FROM body_metrics WHERE logical_date = :date")
    suspend fun metric(date: LocalDate): BodyMetricEntity?

    @Query("SELECT * FROM body_metrics WHERE weight_kg IS NOT NULL ORDER BY logical_date DESC LIMIT :limit")
    fun observeWeights(limit: Int): Flow<List<BodyMetricEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMetric(metric: BodyMetricEntity)

    @Transaction
    suspend fun setWeight(date: LocalDate, weightKg: Double?) {
        upsertMetric((metric(date) ?: BodyMetricEntity(date)).copy(weightKg = weightKg))
    }

    @Transaction
    suspend fun addSteps(date: LocalDate, steps: Int) {
        val current = metric(date) ?: BodyMetricEntity(date)
        upsertMetric(current.copy(steps = (current.steps ?: 0) + steps))
    }
}
