package com.yearzero.app.feature.learning

import com.yearzero.app.core.network.LlmException
import com.yearzero.app.core.network.LlmMessage
import com.yearzero.app.core.network.LlmRouter
import com.yearzero.app.feature.daycycle.data.DayCycleRepository
import com.yearzero.app.feature.learning.data.FlashcardEntity
import com.yearzero.app.feature.learning.data.KnowledgeChunkEntity
import com.yearzero.app.feature.learning.data.LearningDao
import com.yearzero.app.feature.learning.data.LearningRoadmapEntity
import com.yearzero.app.feature.learning.data.LessonState
import com.yearzero.app.feature.learning.data.QuizQuestionEntity
import com.yearzero.app.feature.learning.data.RoadmapStatus
import com.yearzero.app.feature.learning.data.RoadmapTopicEntity
import com.yearzero.app.feature.learning.data.WeakConceptEntity
import com.yearzero.app.feature.nila.data.BountyEventEntity
import com.yearzero.app.feature.nila.data.BountySource
import com.yearzero.app.feature.nila.data.NilaDao
import java.io.IOException
import java.time.LocalDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/** Study material made on the spot for a chat; nothing is stored. */
data class ChatPractice(val cards: List<DraftCard>, val questions: List<DraftQuestion>, val madeBy: String)

data class QuizResult(val correct: Int, val total: Int, val passed: Boolean, val firstCompletion: Boolean)

/** Asks for background work; implemented with WorkManager, faked in tests. */
interface LearningJobs {
    fun buildRoadmap(roadmapId: Long)
    fun prepareLesson(topicId: Long, force: Boolean = false)
}

/** Dated roadmaps, lessons, checks and spaced review (Architecture.md 4.5, phase 1). */
class LearningRepository(
    val dao: LearningDao,
    private val nilaDao: NilaDao,
    private val dayCycles: DayCycleRepository,
    private val llm: LlmRouter,
    private val wikipedia: WikipediaResearch,
    private val jobs: LearningJobs
) {
    suspend fun today(now: Long = System.currentTimeMillis()): LocalDate = dayCycles.today(now)

    private fun observeToday(): Flow<LocalDate> = dayCycles.observeToday()

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDueTopics(): Flow<List<RoadmapTopicEntity>> = observeToday().flatMapLatest { dao.observeDue(it) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeDueCards(): Flow<List<FlashcardEntity>> = observeToday().flatMapLatest { dao.observeDueCards(it) }

    fun observeStreak(): Flow<Int> = nilaDao.observeStudyDays().map { ProgressRules.streak(it.toSet(), today()) }

    // --- Building ---

    suspend fun createRoadmap(subject: String, level: String, start: LocalDate, days: Int): Long {
        val clean = subject.trim()
        require(clean.isNotEmpty()) { "Subject is empty" }
        val id = dao.insertRoadmap(
            LearningRoadmapEntity(
                subject = clean, level = level, startDate = start, days = days.coerceIn(1, RoadmapPlanner.MAX_DAYS),
                title = clean, note = "Waiting to start", createdAtMillis = System.currentTimeMillis()
            )
        )
        jobs.buildRoadmap(id)
        return id
    }

    suspend fun retryBuild(roadmapId: Long) {
        dao.setRoadmapStatus(roadmapId, RoadmapStatus.BUILDING, "Waiting to start")
        jobs.buildRoadmap(roadmapId)
    }

    /** Researches and plans a roadmap. Safe to repeat if the process is killed half-way. */
    suspend fun build(roadmapId: Long) {
        val roadmap = dao.roadmap(roadmapId) ?: return
        if (roadmap.status != RoadmapStatus.BUILDING) return

        dao.setRoadmapStatus(roadmapId, RoadmapStatus.BUILDING, "Researching ${roadmap.subject} on Wikipedia")
        val pages = try {
            wikipedia.find(roadmap.subject)
        } catch (_: IOException) {
            emptyList()
        } catch (_: IllegalArgumentException) {
            emptyList()
        }
        dao.deleteChunksOfRoadmap(roadmapId)
        dao.insertChunks(pages.flatMap { page ->
            TextChunker.chunk(page.body).map { KnowledgeChunkEntity(roadmapId = roadmapId, sourceTitle = page.title, sourceUrl = page.url, content = it) }
        })

        var aiProblem = ""
        val aiPlan = if (llm.isConfigured()) {
            dao.setRoadmapStatus(roadmapId, RoadmapStatus.BUILDING, "Charting ${roadmap.days} days")
            try {
                llm.generateObject(
                    system = RoadmapPlanner.PLAN_SYSTEM,
                    prompt = "Subject: ${roadmap.subject}\nLearner level: ${roadmap.level}\nNumber of days: exactly ${roadmap.days}\n" +
                        "Background article sections (optional guidance): " +
                        pages.joinToString("; ") { p -> p.title + ": " + p.sections.take(15).joinToString(", ") }.take(3_000),
                    shape = RoadmapPlanner.PLAN_SHAPE,
                    maxTokens = 1_000 + roadmap.days * 90
                ) { RoadmapPlanner.parsePlan(it, roadmap.days) }
            } catch (e: LlmException) {
                aiProblem = "AI was unavailable (${e.message}), so this plan follows the research pages."
                null
            }
        } else null

        val plan = aiPlan ?: RoadmapPlanner.offlinePlan(roadmap.subject, roadmap.days, pages)
        dao.publishPlan(
            roadmap.copy(
                title = plan.title, description = plan.description, status = RoadmapStatus.ACTIVE,
                aiBuilt = aiPlan != null, note = aiProblem
            ),
            plan.days.mapIndexed { i, day ->
                RoadmapTopicEntity(
                    roadmapId = roadmapId, dayNumber = i + 1, scheduledDate = roadmap.startDate.plusDays(i.toLong()),
                    title = day.title, objective = day.objective
                )
            }
        )
        prepareNextLesson()
    }

    /** Has the next due (or tomorrow's) lesson written before you need it. */
    suspend fun prepareNextLesson() {
        dao.due(today().plusDays(1)).groupBy { it.roadmapId }.values
            .mapNotNull { topics -> topics.firstOrNull() }
            .filter { it.lessonState == LessonState.PLANNED }
            .forEach { jobs.prepareLesson(it.id) }
    }

    fun requestLesson(topicId: Long, force: Boolean = false) = jobs.prepareLesson(topicId, force)

    /** Writes a topic's lesson, cards and check. Falls back to the research text when AI can't. */
    suspend fun writeLesson(topicId: Long, force: Boolean = false) {
        val topic = dao.topic(topicId) ?: return
        if (topic.completedAtMillis != null || (topic.lessonState == LessonState.READY && !force)) return
        val roadmap = dao.roadmap(topic.roadmapId) ?: return
        val passages = LexicalSearch.rank("${topic.title} ${topic.objective}", dao.chunksOfRoadmap(roadmap.id), 4) { it.sourceTitle + " " + it.content }
            .sortedBy { it.id } // Back to reading order.

        val aiLesson = if (llm.isConfigured()) {
            try {
                llm.chat(
                    RoadmapPlanner.LESSON_SYSTEM,
                    listOf(
                        LlmMessage(
                            true,
                            "Course: ${roadmap.title}\nLevel: ${roadmap.level}\nDay ${topic.dayNumber} of ${roadmap.days}: ${topic.title}\n" +
                                "Objective: ${topic.objective}\n\nSources:\n${numbered(passages)}\n\nWrite the lesson now."
                        )
                    ),
                    maxTokens = 3_500
                ).text
            } catch (_: LlmException) {
                null
            }
        } else null

        val lesson = aiLesson ?: offlineLesson(topic, passages)
        val practice = aiLesson?.let { text ->
            try {
                llm.generateObject(RoadmapPlanner.PRACTICE_SYSTEM, "Lesson: ${topic.title}\n\n$text", RoadmapPlanner.PRACTICE_SHAPE, 3_000, 2, RoadmapPlanner::parsePractice)
            } catch (_: LlmException) {
                null
            }
        } ?: offlinePractice(aiLesson ?: passages.joinToString("\n\n") { it.content })

        // One line per article, keeping every number the lesson may cite: "[1][3] Title – url".
        val sources = passages.withIndex().groupBy({ "${it.value.sourceTitle} – ${it.value.sourceUrl}" }, { "[${it.index + 1}]" })
        dao.publishLesson(
            topic.copy(
                lessonState = LessonState.READY, lessonByAi = aiLesson != null,
                lesson = lesson + if (sources.isEmpty()) "" else
                    "\n\n## Sources\n\n" + sources.map { (article, numbers) -> numbers.joinToString("") + " " + article }.joinToString("\n")
            ),
            practice.first.map { FlashcardEntity(topicId = topicId, question = it.question, answer = it.answer) },
            practice.second.map { QuizQuestionEntity(topicId = topicId, question = it.question, options = it.options, correctIndex = it.correctIndex, explanation = it.explanation, concept = it.concept) }
        )
    }

    private fun offlineLesson(topic: RoadmapTopicEntity, passages: List<KnowledgeChunkEntity>): String =
        if (passages.isEmpty()) {
            "Study this topic from any source you trust, then write what you remember below.\n\nObjective: ${topic.objective}"
        } else {
            "Objective: ${topic.objective}\n\n" + passages.take(3).mapIndexed { i, p -> "${SourceText.readable(p.content)} [${i + 1}]" }.joinToString("\n\n")
        }

    private fun offlinePractice(text: String, about: String = ""): Pair<List<DraftCard>, List<DraftQuestion>> {
        val questions = ClozeQuiz.build(text, about = about)
        return questions.map { DraftCard(it.question, it.options[it.correctIndex]) } to questions
    }

    // --- Completing ---

    /** [answers] holds the picked option per question, in question order. */
    suspend fun submitQuiz(topicId: Long, answers: List<Int>): QuizResult {
        val topic = dao.topic(topicId) ?: return QuizResult(0, 0, passed = false, firstCompletion = false)
        val questions = dao.questions(topicId)
        var correct = 0
        questions.forEachIndexed { i, q ->
            val existing = dao.weak(topic.roadmapId, q.concept)
            if (answers.getOrNull(i) == q.correctIndex) {
                correct++
                if (existing != null) dao.deleteWeak(topic.roadmapId, q.concept)
            } else {
                dao.upsertWeak(WeakConceptEntity(topic.roadmapId, q.concept, (existing?.misses ?: 0) + 1))
            }
        }
        val percent = ProgressRules.scorePercent(correct, questions.size)
        val passed = questions.isNotEmpty() && percent >= ProgressRules.PASS_PERCENT
        val scored = topic.copy(bestScorePercent = maxOf(percent, topic.bestScorePercent ?: 0))
        val first = passed && topic.completedAtMillis == null
        if (first) complete(scored, correct * ProgressRules.BERRIES_PER_CORRECT) else dao.updateTopic(scored)
        return QuizResult(correct, questions.size, passed, first)
    }

    /** For topics with no questions (no AI, no research text): a written recall counts instead. */
    suspend fun submitRecall(topicId: Long, recall: String): Boolean {
        val topic = dao.topic(topicId) ?: return false
        if (topic.completedAtMillis != null || dao.questions(topicId).isNotEmpty() || !isRealRecall(recall)) return false
        complete(topic, 0)
        return true
    }

    private suspend fun complete(topic: RoadmapTopicEntity, bonus: Int) {
        val now = System.currentTimeMillis()
        val today = today(now)
        dao.updateTopic(topic.copy(completedAtMillis = now))
        dao.scheduleCards(topic.id, today.plusDays(1))
        nilaDao.award(
            BountyEventEntity(
                source = BountySource.TOPIC, berries = ProgressRules.BERRIES_TOPIC + bonus,
                logicalDate = today, occurredAtMillis = now, dedupeKey = "topic-${topic.id}"
            )
        )
        if (dao.remainingTopics(topic.roadmapId) == 0) {
            dao.setRoadmapStatus(topic.roadmapId, RoadmapStatus.COMPLETED, "Voyage complete")
        }
        prepareNextLesson()
    }

    suspend fun reviewCard(card: FlashcardEntity, remembered: Boolean) {
        val now = System.currentTimeMillis()
        val today = today(now)
        val (streak, next) = ProgressRules.review(card.reviewStreak, remembered, today)
        dao.updateCard(card.copy(reviewStreak = streak, nextReview = next))
        nilaDao.award(
            BountyEventEntity(
                source = BountySource.REVIEW, berries = ProgressRules.BERRIES_REVIEW, logicalDate = today,
                occurredAtMillis = now, dedupeKey = "review-${card.id}-$today"
            )
        )
    }

    // --- Knowledge ---

    suspend fun search(query: String, limit: Int = 5): List<KnowledgeChunkEntity> {
        val match = LexicalSearch.matchExpression(query) ?: return emptyList()
        return LexicalSearch.rank(query, dao.matchChunks(match, 80), limit) { it.sourceTitle + " " + it.content }
    }

    /** Fresh Wikipedia passages on [subject], the introduction first. Falls back to what is already saved. */
    suspend fun research(subject: String, limit: Int = 4): List<KnowledgeChunkEntity> {
        val pages = try {
            wikipedia.find(subject, 2)
        } catch (_: IOException) {
            emptyList()
        } catch (_: IllegalArgumentException) {
            emptyList()
        }
        val chunks = pages.flatMap { page -> TextChunker.chunk(page.body).map { KnowledgeChunkEntity(sourceTitle = page.title, sourceUrl = page.url, content = it) } }
        // Notes are private and may be sent on to an AI, so only research pages are used here.
        if (chunks.isEmpty()) return search(subject, 12).filter { it.noteId == null }.take(limit)
        return (listOf(chunks.first()) + LexicalSearch.rank(subject, chunks, limit) { it.sourceTitle + " " + it.content }).distinct().take(limit)
    }

    /** Flashcards and questions on any subject. Null when there is no AI and nothing to build from. */
    suspend fun practice(subject: String): ChatPractice? {
        val passages = research(subject, 6)
        if (llm.isConfigured()) {
            try {
                val (cards, questions) = llm.generateObject(
                    RoadmapPlanner.PRACTICE_SYSTEM + " When the sources are off-topic or missing, use well-established facts.",
                    "Lesson: $subject\n\nSources:\n${numbered(passages.take(4))}", RoadmapPlanner.PRACTICE_SHAPE, 3_000, 2, RoadmapPlanner::parsePractice
                )
                return ChatPractice(cards, questions, "Made by AI" + (passages.firstOrNull()?.let { " with Wikipedia: ${it.sourceTitle}" } ?: ""))
            } catch (_: LlmException) {
                // Build it from the text below instead.
            }
        }
        val (cards, questions) = offlinePractice(passages.joinToString("\n\n") { it.content }, about = subject)
        return if (questions.isEmpty()) null else ChatPractice(cards, questions, "From Wikipedia: ${passages.first().sourceTitle}")
    }

    companion object {
        const val RECALL_WORDS = 30

        fun isRealRecall(text: String): Boolean = LexicalSearch.terms(text).distinct().size >= RECALL_WORDS / 2 &&
            text.trim().split(Regex("""\s+""")).size >= RECALL_WORDS

        fun numbered(passages: List<KnowledgeChunkEntity>): String =
            if (passages.isEmpty()) "none" else passages.mapIndexed { i, p -> "[${i + 1}] ${p.sourceTitle}: ${p.content}" }.joinToString("\n\n")
    }
}
