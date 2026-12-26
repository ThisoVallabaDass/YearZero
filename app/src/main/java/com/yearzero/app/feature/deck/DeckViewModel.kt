package com.yearzero.app.feature.deck

import android.app.Application
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.yearzero.app.AppContainer
import com.yearzero.app.appContainer
import com.yearzero.app.core.permissions.ShipPermission
import com.yearzero.app.core.permissions.ShipPermissions
import com.yearzero.app.core.time.Times
import com.yearzero.app.core.ui.scene.SceneSettings
import com.yearzero.app.core.ui.theme.ThemeMode
import com.yearzero.app.feature.daycycle.NightWatch
import com.yearzero.app.feature.daycycle.data.DayCycleEntity
import com.yearzero.app.feature.daycycle.data.WakeResult
import com.yearzero.app.feature.hydration.HydrationStatus
import com.yearzero.app.feature.learning.data.RoadmapTopicEntity
import com.yearzero.app.feature.nila.Verdict
import com.yearzero.app.feature.screenguard.ScreenSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DeckUiState(val loading: Boolean = true, val activeCycle: DayCycleEntity? = null)

class DeckViewModel(private val app: Application, private val c: AppContainer) : ViewModel() {

    val state: StateFlow<DeckUiState> = c.dayCycleRepository.observeActive()
        .map { DeckUiState(loading = false, activeCycle = it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DeckUiState())

    val water: StateFlow<HydrationStatus> = c.hydration.observeStatus()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HydrationStatus(null, 0, 2000, 0))

    val cleanStreak: StateFlow<Int> = c.impulse.observeCleanStreakDays()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val dueTopics: StateFlow<List<RoadmapTopicEntity>> = c.learning.observeDueTopics()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val roadmaps = c.learning.dao.observeRoadmaps()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val cardsDue = c.learning.observeDueCards().map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun setScene(change: (SceneSettings) -> SceneSettings) {
        viewModelScope.launch { c.settings.setScene(change) }
    }

    val bounty: StateFlow<Int> = c.database.nilaDao().observeBounty()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val themeMode: StateFlow<ThemeMode> = c.settings.themeMode
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeMode.SYSTEM)

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { c.settings.setThemeMode(mode) }
    }

    fun setVoyageMotion(enabled: Boolean) {
        viewModelScope.launch { c.settings.setVoyageMotion(enabled) }
    }

    fun setVoyageSound(enabled: Boolean) {
        viewModelScope.launch { c.settings.setVoyageSound(enabled) }
    }

    private val _verdict = MutableStateFlow<Verdict?>(null)
    val verdict: StateFlow<Verdict?> = _verdict.asStateFlow()

    private val _screen = MutableStateFlow<ScreenSummary?>(null)
    val screen: StateFlow<ScreenSummary?> = _screen.asStateFlow()

    private val _missingPermissions = MutableStateFlow(0)
    val missingPermissions: StateFlow<Int> = _missingPermissions.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            _missingPermissions.value = ShipPermission.entries.count { !ShipPermissions.isGranted(app, it) }
            val usage = c.screenUsage
            _screen.value = if (usage.hasAccess()) {
                val now = System.currentTimeMillis()
                val from = c.dayCycleRepository.active()?.wakeAtMillis?.takeIf { now - it < 30 * Times.HOUR }
                    ?: Times.startOfDay(now)
                usage.summary(from, now)
            } else null
            _verdict.value = c.lifeAnalyzer.today()?.second
        }
    }

    fun wakeUpNow() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            // Without "Going to sleep", last night's rest still says when it began.
            val pendingSleep = c.routine.current().pendingSleepStart?.takeIf { now - it in 0..(16 * Times.HOUR) }
                ?: c.sleepTracker.night.value?.bedtime?.takeIf { now - it in NightWatch.ENOUGH..(16 * Times.HOUR) }
            _message.value = when (c.dayCycleRepository.manualWake(now, pendingSleep)) {
                is WakeResult.Started -> "New day started. Fair winds, captain."
                is WakeResult.AlreadyAwake -> "Today's day cycle has already started."
            }
            c.routine.setPendingSleepStart(null)
        }
    }

    fun logWater(ml: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val logged = c.hydration.log(ml)
            _message.value = "Added $ml ml · ${logged.consumedMl} / ${logged.goalMl} ml"
        }
    }

    fun messageShown() {
        _message.value = null
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]!!
                DeckViewModel(app, app.appContainer)
            }
        }
    }
}
