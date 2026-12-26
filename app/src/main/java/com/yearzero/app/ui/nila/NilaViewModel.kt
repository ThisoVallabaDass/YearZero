package com.yearzero.app.ui.nila

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yearzero.app.AppContainer
import com.yearzero.app.appContainer
import com.yearzero.app.core.network.AiConfig
import com.yearzero.app.core.network.AiMode
import com.yearzero.app.core.network.AiProvider
import com.yearzero.app.core.network.LlmException
import com.yearzero.app.core.network.LlmMessage
import com.yearzero.app.feature.nila.NilaRules
import com.yearzero.app.feature.nila.Verdict
import com.yearzero.app.feature.nila.data.BountySource
import com.yearzero.app.feature.nila.data.CaptainNoteEntity
import com.yearzero.app.feature.nila.data.DailyLifeSummaryEntity
import com.yearzero.app.feature.nila.data.DayBerries
import com.yearzero.app.feature.nila.data.ThreadPreview
import com.yearzero.app.feature.nila.data.TreatEntity
import com.yearzero.app.feature.nila.data.TreatTakenEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class JudgedDay(val day: DailyLifeSummaryEntity, val verdict: Verdict)

/** Shared by the Nila tab, chat, Captain's Log and AI settings. */
class NilaViewModel(private val c: AppContainer) : ViewModel() {
    private fun <T> Flow<T>.state(initial: T): StateFlow<T> = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    val ai = c.aiSettings.config.state(AiConfig())
    val chats = c.nilaChat.observeThreadPreviews().state(emptyList<ThreadPreview>())
    val notes = c.captainsLog.observe().state(emptyList<CaptainNoteEntity>())
    val bounty = c.database.nilaDao().observeBounty().state(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val berryWeek = c.dayCycleRepository.observeToday().flatMapLatest { today ->
        c.database.nilaDao().observeBerriesSince(today.minusDays(6)).map { NilaRules.berryWeek(today, it) }
    }.state(emptyList<DayBerries>())

    /** All berries ever earned; [bounty] is what is left of them to spend. */
    val earned = c.database.nilaDao().observeEarned().state(0)

    @OptIn(ExperimentalCoroutinesApi::class)
    val paidToday = c.dayCycleRepository.observeToday().flatMapLatest { c.database.nilaDao().observeSources(it) }
        .map { rows -> rows.associate { it.source to it.berries } }.state(emptyMap<BountySource, Int>())
    val treats = c.database.nilaDao().observeTreats().state(emptyList<TreatEntity>())
    val taken = c.database.nilaDao().observeTaken(5).state(emptyList<TreatTakenEntity>())

    fun addTreat(name: String, price: Int) = io { c.database.nilaDao().addTreat(TreatEntity(name = name, price = price, createdAtMillis = System.currentTimeMillis())) }
    fun deleteTreat(id: Long) = io { c.database.nilaDao().deleteTreat(id) }
    fun take(treat: TreatEntity) = io { c.database.nilaDao().take(treat, c.dayCycleRepository.observeToday().first(), System.currentTimeMillis()) }
    fun returnTreat(id: Long) = io { c.database.nilaDao().returnTreat(id) }

    private val _today = MutableStateFlow<JudgedDay?>(null)
    val today: StateFlow<JudgedDay?> = _today.asStateFlow()

    /** False until today has been worked out once; until then a null [today] means "not known yet", not "not started". */
    private val _loaded = MutableStateFlow(false)
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    private val _past = MutableStateFlow<List<JudgedDay>>(emptyList())
    val past: StateFlow<List<JudgedDay>> = _past.asStateFlow()

    /** The thread Nila is currently answering in. */
    private val _thinkingIn = c.nilaChat.answering
    val thinkingIn: StateFlow<Long?> = _thinkingIn.asStateFlow()

    private val _testResult = MutableStateFlow<String?>(null)
    val testResult: StateFlow<String?> = _testResult.asStateFlow()

    /** Today first, since that is what the page leads with; then the slower catch-up of finished days, which can change it. */
    fun refresh() = io {
        _today.value = judgeToday()
        _loaded.value = true
        c.lifeAnalyzer.rollUp()
        _today.value = judgeToday()
        _past.value = c.database.nilaDao().recentSummaries(7).map { JudgedDay(it, c.lifeAnalyzer.verdictFor(it)) }
    }

    private suspend fun judgeToday() = c.lifeAnalyzer.today()?.let { (day, verdict) -> JudgedDay(day, verdict) }

    // Chat
    fun messages(threadId: Long) = c.nilaChat.observeMessages(threadId)
    fun deleteThread(id: Long) = io { c.nilaChat.deleteThread(id) }
    fun renameThread(id: Long, title: String) = io { c.nilaChat.renameThread(id, title) }
    suspend fun startThread(text: String): Long = withContext(Dispatchers.IO) { c.nilaChat.startThread(text) }

    fun send(threadId: Long, text: String) {
        if (!_thinkingIn.compareAndSet(null, threadId)) return
        c.appScope.launch {
            try {
                c.nilaChat.send(threadId, text)
            } finally {
                _thinkingIn.value = null
            }
        }
    }

    fun answerQuiz(messageId: Long, question: Int, option: Int) = io { c.nilaChat.answerQuiz(messageId, question, option) }
    fun nextCard(messageId: Long, index: Int, known: Boolean) = io { c.nilaChat.nextCard(messageId, index, known) }
    fun undo(messageId: Long) = io { c.nilaChat.undo(messageId) }

    // Captain's Log
    suspend fun note(id: Long): CaptainNoteEntity? = c.captainsLog.note(id)
    suspend fun saveNote(id: Long?, title: String, body: String): Long? = withContext(Dispatchers.IO) { c.captainsLog.save(id, title, body) }
    fun deleteNote(id: Long) = io { c.captainsLog.delete(id) }

    // AI settings
    fun setMode(mode: AiMode) = io { c.aiSettings.setMode(mode) }
    fun setShareDay(share: Boolean) = io { c.aiSettings.setShareDay(share) }
    fun setProvider(p: AiProvider?) = io { c.aiSettings.setProvider(p) }
    fun setOllamaUrl(url: String) = io { c.aiSettings.setOllamaUrl(url) }
    fun setModel(p: AiProvider, model: String) = io { c.aiSettings.setModel(p, model) }
    fun setKey(p: AiProvider, key: String) = io { c.aiSettings.setKey(p, key) }

    fun testAi() = io {
        _testResult.value = "Calling…"
        _testResult.value = try {
            val reply = c.llm.chat("Reply with one short sentence.", listOf(LlmMessage(true, "Say hello to your captain.")), maxTokens = 100)
            "${reply.provider.label} (${reply.model}): ${reply.text}"
        } catch (e: LlmException) {
            e.message
        }
    }

    private fun io(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { block() }
    }

    companion object {
        val Factory = viewModelFactory { initializer { NilaViewModel(this[APPLICATION_KEY]!!.appContainer) } }
    }
}
