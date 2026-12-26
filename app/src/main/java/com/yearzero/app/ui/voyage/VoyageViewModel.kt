package com.yearzero.app.ui.voyage

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yearzero.app.AppContainer
import com.yearzero.app.appContainer
import com.yearzero.app.feature.learning.QuizResult
import com.yearzero.app.feature.learning.StudyConfig
import com.yearzero.app.feature.learning.StudyReminder
import com.yearzero.app.feature.learning.data.FlashcardEntity
import com.yearzero.app.feature.learning.data.KnowledgeChunkEntity
import com.yearzero.app.feature.learning.data.LearningRoadmapEntity
import com.yearzero.app.feature.learning.data.RoadmapTopicEntity
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Shared by the Voyage tab and its sub-screens. */
class VoyageViewModel(private val app: Application, private val c: AppContainer) : ViewModel() {
    private val learning = c.learning

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    val roadmaps = learning.dao.observeRoadmaps().state(emptyList<LearningRoadmapEntity>())
    val dueTopics = learning.observeDueTopics().state(emptyList<RoadmapTopicEntity>())
    val dueCards = learning.observeDueCards().state(emptyList<FlashcardEntity>())
    val streak = learning.observeStreak().state(0)
    val bounty = c.database.nilaDao().observeBounty().state(0)
    val study = c.studySettings.config.state(StudyConfig())

    fun roadmap(id: Long) = learning.dao.observeRoadmap(id)
    fun libraryTopics(q: String) = learning.dao.libraryTopics(q)
    fun librarySources(q: String) = learning.dao.librarySources(q)
    fun topics(roadmapId: Long) = learning.dao.observeTopics(roadmapId)
    fun weak(roadmapId: Long) = learning.dao.observeWeak(roadmapId)
    fun topic(id: Long) = learning.dao.observeTopic(id)
    fun questions(topicId: Long) = learning.dao.observeQuestions(topicId)

    fun create(subject: String, level: String, start: LocalDate, days: Int) = io { learning.createRoadmap(subject, level, start, days) }
    fun retry(roadmapId: Long) = io { learning.retryBuild(roadmapId) }
    fun delete(roadmapId: Long) = io { learning.dao.deleteRoadmap(roadmapId) }
    fun requestLesson(topicId: Long, force: Boolean = false) = learning.requestLesson(topicId, force)
    fun review(card: FlashcardEntity, remembered: Boolean) = io { learning.reviewCard(card, remembered) }
    fun setPingMinute(minute: Int) = io { StudyReminder.setPingMinute(app, minute) }

    /** Your notes and saved research pages, best match first. */
    suspend fun search(query: String): List<KnowledgeChunkEntity> = withContext(Dispatchers.IO) { learning.search(query, 20) }

    suspend fun submitQuiz(topicId: Long, answers: List<Int>): QuizResult = withContext(Dispatchers.IO) { learning.submitQuiz(topicId, answers) }

    /** The written recall is also kept in the Captain's Log. */
    suspend fun submitRecall(topic: RoadmapTopicEntity, text: String): Boolean = withContext(Dispatchers.IO) {
        learning.submitRecall(topic.id, text).also { if (it) c.captainsLog.save(null, "Recall: ${topic.title}", text) }
    }

    private fun io(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { block() }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]!!
                VoyageViewModel(app, app.appContainer)
            }
        }
    }
}
