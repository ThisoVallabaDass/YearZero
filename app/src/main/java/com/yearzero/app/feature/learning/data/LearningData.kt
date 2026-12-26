package com.yearzero.app.feature.learning.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Fts4
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import java.time.LocalDate
import kotlinx.coroutines.flow.Flow

enum class RoadmapStatus { BUILDING, ACTIVE, COMPLETED, FAILED }

/** PLANNED = only a title and objective; READY = lesson, cards and questions exist. */
enum class LessonState { PLANNED, READY }

/** A dated learning goal (Architecture.md 4.5). */
@Entity(tableName = "learning_roadmaps")
data class LearningRoadmapEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "subject") val subject: String,
    @ColumnInfo(name = "level") val level: String,
    @ColumnInfo(name = "start_date") val startDate: LocalDate,
    @ColumnInfo(name = "days") val days: Int,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "description") val description: String = "",
    @ColumnInfo(name = "status") val status: RoadmapStatus = RoadmapStatus.BUILDING,
    /** False when the plan came from the offline scaffold. */
    @ColumnInfo(name = "ai_built") val aiBuilt: Boolean = false,
    /** What the builder is doing, or why it failed. */
    @ColumnInfo(name = "note") val note: String = "",
    @ColumnInfo(name = "created_at_millis") val createdAtMillis: Long
)

@Entity(
    tableName = "roadmap_topics",
    foreignKeys = [ForeignKey(LearningRoadmapEntity::class, ["id"], ["roadmap_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["roadmap_id", "day_number"], unique = true), Index("scheduled_date")]
)
data class RoadmapTopicEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "roadmap_id") val roadmapId: Long,
    @ColumnInfo(name = "day_number") val dayNumber: Int,
    @ColumnInfo(name = "scheduled_date") val scheduledDate: LocalDate,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "objective") val objective: String,
    @ColumnInfo(name = "lesson_state") val lessonState: LessonState = LessonState.PLANNED,
    @ColumnInfo(name = "lesson") val lesson: String = "",
    @ColumnInfo(name = "lesson_by_ai") val lessonByAi: Boolean = false,
    @ColumnInfo(name = "best_score_percent") val bestScorePercent: Int? = null,
    @ColumnInfo(name = "completed_at_millis") val completedAtMillis: Long? = null
)

@Entity(
    tableName = "flashcards",
    foreignKeys = [ForeignKey(RoadmapTopicEntity::class, ["id"], ["topic_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("topic_id"), Index("next_review")]
)
data class FlashcardEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "topic_id") val topicId: Long,
    @ColumnInfo(name = "question") val question: String,
    @ColumnInfo(name = "answer") val answer: String,
    @ColumnInfo(name = "review_streak") val reviewStreak: Int = 0,
    /** Null until its topic is completed; then the spaced-review date. */
    @ColumnInfo(name = "next_review") val nextReview: LocalDate? = null
)

@Entity(
    tableName = "quiz_questions",
    foreignKeys = [ForeignKey(RoadmapTopicEntity::class, ["id"], ["topic_id"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("topic_id")]
)
data class QuizQuestionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "topic_id") val topicId: Long,
    @ColumnInfo(name = "question") val question: String,
    @ColumnInfo(name = "options") val options: List<String>,
    @ColumnInfo(name = "correct_index") val correctIndex: Int,
    @ColumnInfo(name = "explanation") val explanation: String,
    @ColumnInfo(name = "concept") val concept: String
)

/** A concept answered wrongly; removed once it is answered correctly. */
@Entity(
    tableName = "weak_concepts",
    primaryKeys = ["roadmap_id", "concept"],
    foreignKeys = [ForeignKey(LearningRoadmapEntity::class, ["id"], ["roadmap_id"], onDelete = ForeignKey.CASCADE)]
)
data class WeakConceptEntity(
    @ColumnInfo(name = "roadmap_id") val roadmapId: Long,
    @ColumnInfo(name = "concept") val concept: String,
    @ColumnInfo(name = "misses") val misses: Int = 1
)

/** A searchable passage from a research page (roadmapId set) or a Captain's Log note (noteId set). */
@Entity(tableName = "knowledge_chunks", indices = [Index("roadmap_id"), Index("note_id")])
data class KnowledgeChunkEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "roadmap_id") val roadmapId: Long? = null,
    @ColumnInfo(name = "note_id") val noteId: Long? = null,
    @ColumnInfo(name = "source_title") val sourceTitle: String,
    @ColumnInfo(name = "source_url") val sourceUrl: String = "",
    @ColumnInfo(name = "content") val content: String
)

@Fts4(contentEntity = KnowledgeChunkEntity::class)
@Entity(tableName = "knowledge_chunks_fts")
data class KnowledgeChunkFts(
    @ColumnInfo(name = "source_title") val sourceTitle: String,
    @ColumnInfo(name = "content") val content: String
)

@Dao
interface LearningDao {
    // Roadmaps
    @Query("SELECT * FROM learning_roadmaps ORDER BY created_at_millis DESC")
    fun observeRoadmaps(): Flow<List<LearningRoadmapEntity>>

    @Query("SELECT * FROM learning_roadmaps WHERE id = :id")
    fun observeRoadmap(id: Long): Flow<LearningRoadmapEntity?>

    @Query("SELECT * FROM learning_roadmaps WHERE id = :id")
    suspend fun roadmap(id: Long): LearningRoadmapEntity?

    @Query("SELECT * FROM learning_roadmaps WHERE status = 'ACTIVE'")
    suspend fun activeRoadmaps(): List<LearningRoadmapEntity>

    @Insert
    suspend fun insertRoadmap(roadmap: LearningRoadmapEntity): Long

    @Update
    suspend fun updateRoadmap(roadmap: LearningRoadmapEntity)

    @Query("UPDATE learning_roadmaps SET status = :status, note = :note WHERE id = :id")
    suspend fun setRoadmapStatus(id: Long, status: RoadmapStatus, note: String)

    @Query("DELETE FROM learning_roadmaps WHERE id = :id")
    suspend fun deleteRoadmapRow(id: Long)

    @Transaction
    suspend fun deleteRoadmap(id: Long) {
        deleteChunksOfRoadmap(id)
        deleteRoadmapRow(id)
    }

    // Search planned topics as well as downloaded lessons. Treat punctuation literally.
    @Query("SELECT * FROM roadmap_topics WHERE :q = '' OR instr(lower(title), lower(:q)) > 0 OR instr(lower(objective), lower(:q)) > 0 OR instr(lower(lesson), lower(:q)) > 0 ORDER BY completed_at_millis DESC, roadmap_id DESC, day_number")
    fun libraryTopics(q: String): Flow<List<RoadmapTopicEntity>>

    @Query("SELECT * FROM knowledge_chunks WHERE note_id IS NULL AND source_url LIKE 'https://%' AND (:q = '' OR instr(lower(source_title), lower(:q)) > 0 OR instr(lower(content), lower(:q)) > 0) GROUP BY source_url ORDER BY id DESC")
    fun librarySources(q: String): Flow<List<KnowledgeChunkEntity>>

    // Topics
    @Query("SELECT * FROM roadmap_topics WHERE roadmap_id = :roadmapId ORDER BY day_number")
    fun observeTopics(roadmapId: Long): Flow<List<RoadmapTopicEntity>>

    @Query("SELECT * FROM roadmap_topics WHERE id = :id")
    fun observeTopic(id: Long): Flow<RoadmapTopicEntity?>

    @Query("SELECT * FROM roadmap_topics WHERE id = :id")
    suspend fun topic(id: Long): RoadmapTopicEntity?

    /** Unfinished topics of active roadmaps scheduled up to [today], oldest first. */
    @Query(
        "SELECT t.* FROM roadmap_topics t JOIN learning_roadmaps r ON r.id = t.roadmap_id " +
            "WHERE r.status = 'ACTIVE' AND t.completed_at_millis IS NULL AND t.scheduled_date <= :today " +
            "ORDER BY t.scheduled_date, t.day_number"
    )
    fun observeDue(today: LocalDate): Flow<List<RoadmapTopicEntity>>

    @Query(
        "SELECT t.* FROM roadmap_topics t JOIN learning_roadmaps r ON r.id = t.roadmap_id " +
            "WHERE r.status = 'ACTIVE' AND t.completed_at_millis IS NULL AND t.scheduled_date <= :today " +
            "ORDER BY t.scheduled_date, t.day_number"
    )
    suspend fun due(today: LocalDate): List<RoadmapTopicEntity>

    @Query("SELECT COUNT(*) FROM roadmap_topics WHERE completed_at_millis >= :from AND completed_at_millis < :to")
    suspend fun completedBetween(from: Long, to: Long): Int

    @Query("SELECT COUNT(*) FROM roadmap_topics WHERE roadmap_id = :roadmapId AND completed_at_millis IS NULL")
    suspend fun remainingTopics(roadmapId: Long): Int

    @Insert
    suspend fun insertTopics(topics: List<RoadmapTopicEntity>)

    @Update
    suspend fun updateTopic(topic: RoadmapTopicEntity)

    @Query("DELETE FROM roadmap_topics WHERE roadmap_id = :roadmapId")
    suspend fun deleteTopics(roadmapId: Long)

    @Transaction
    suspend fun publishPlan(roadmap: LearningRoadmapEntity, topics: List<RoadmapTopicEntity>) {
        deleteTopics(roadmap.id)
        insertTopics(topics)
        updateRoadmap(roadmap)
    }

    /** Replaces a topic's lesson pack in one go, so a half-written one is never visible. */
    @Transaction
    suspend fun publishLesson(topic: RoadmapTopicEntity, cards: List<FlashcardEntity>, questions: List<QuizQuestionEntity>) {
        deleteCards(topic.id)
        deleteQuestions(topic.id)
        insertCards(cards)
        insertQuestions(questions)
        updateTopic(topic)
    }

    // Cards and questions
    @Insert
    suspend fun insertCards(cards: List<FlashcardEntity>)

    @Query("DELETE FROM flashcards WHERE topic_id = :topicId")
    suspend fun deleteCards(topicId: Long)

    @Query("SELECT * FROM flashcards WHERE topic_id = :topicId ORDER BY id")
    fun observeCards(topicId: Long): Flow<List<FlashcardEntity>>

    @Query("SELECT * FROM flashcards WHERE next_review IS NOT NULL AND next_review <= :today ORDER BY next_review, id")
    fun observeDueCards(today: LocalDate): Flow<List<FlashcardEntity>>

    @Query("SELECT COUNT(*) FROM flashcards WHERE next_review IS NOT NULL AND next_review <= :today")
    suspend fun dueCardCount(today: LocalDate): Int

    @Query("UPDATE flashcards SET next_review = :date WHERE topic_id = :topicId AND next_review IS NULL")
    suspend fun scheduleCards(topicId: Long, date: LocalDate)

    @Update
    suspend fun updateCard(card: FlashcardEntity)

    @Insert
    suspend fun insertQuestions(questions: List<QuizQuestionEntity>)

    @Query("DELETE FROM quiz_questions WHERE topic_id = :topicId")
    suspend fun deleteQuestions(topicId: Long)

    @Query("SELECT * FROM quiz_questions WHERE topic_id = :topicId ORDER BY id")
    fun observeQuestions(topicId: Long): Flow<List<QuizQuestionEntity>>

    @Query("SELECT * FROM quiz_questions WHERE topic_id = :topicId ORDER BY id")
    suspend fun questions(topicId: Long): List<QuizQuestionEntity>

    // Weak concepts
    @Query("SELECT * FROM weak_concepts WHERE roadmap_id = :roadmapId ORDER BY misses DESC, concept")
    fun observeWeak(roadmapId: Long): Flow<List<WeakConceptEntity>>

    @Query("SELECT * FROM weak_concepts ORDER BY misses DESC, concept LIMIT :limit")
    suspend fun weakest(limit: Int): List<WeakConceptEntity>

    @Query("SELECT * FROM weak_concepts WHERE roadmap_id = :roadmapId AND concept = :concept")
    suspend fun weak(roadmapId: Long, concept: String): WeakConceptEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWeak(weak: WeakConceptEntity)

    @Query("DELETE FROM weak_concepts WHERE roadmap_id = :roadmapId AND concept = :concept")
    suspend fun deleteWeak(roadmapId: Long, concept: String)

    // Knowledge
    @Insert
    suspend fun insertChunks(chunks: List<KnowledgeChunkEntity>)

    @Query("DELETE FROM knowledge_chunks WHERE roadmap_id = :roadmapId")
    suspend fun deleteChunksOfRoadmap(roadmapId: Long)

    @Query("DELETE FROM knowledge_chunks WHERE note_id = :noteId")
    suspend fun deleteChunksOfNote(noteId: Long)

    @Query("SELECT * FROM knowledge_chunks WHERE roadmap_id = :roadmapId ORDER BY id")
    suspend fun chunksOfRoadmap(roadmapId: Long): List<KnowledgeChunkEntity>

    @Query(
        "SELECT c.* FROM knowledge_chunks c JOIN knowledge_chunks_fts f ON c.id = f.rowid " +
            "WHERE knowledge_chunks_fts MATCH :match LIMIT :limit"
    )
    suspend fun matchChunks(match: String, limit: Int): List<KnowledgeChunkEntity>
}
