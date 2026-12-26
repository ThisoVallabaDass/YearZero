package com.yearzero.app.ui.discipline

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
import com.yearzero.app.feature.browse.BrowseApps
import com.yearzero.app.feature.browse.BrowseConfig
import com.yearzero.app.feature.browse.BrowseShieldService
import com.yearzero.app.feature.daycycle.Routine
import com.yearzero.app.feature.daycycle.data.DayCycleEntity
import com.yearzero.app.feature.hydration.HydrationConfig
import com.yearzero.app.feature.hydration.HydrationStatus
import com.yearzero.app.feature.hydration.data.WaterIntakeEntity
import com.yearzero.app.feature.impulse.ImpulseSettings
import com.yearzero.app.feature.screenguard.InstalledApp
import com.yearzero.app.feature.screenguard.ScreenSummary
import com.yearzero.app.feature.screenguard.data.AppRestrictionRuleEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ScreenSnapshot(
    val hasAccess: Boolean = false,
    val summary: ScreenSummary = ScreenSummary(),
    /** Package → app name for the packages in [summary]. */
    val labels: Map<String, String> = emptyMap()
)

/** Shared by Discipline, App limits and Ship Readiness. */
class DisciplineViewModel(private val app: Application, private val c: AppContainer) : ViewModel() {

    private fun <T> Flow<T>.state(initial: T): StateFlow<T> =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

    val night = c.sleepTracker.night
    val recentCycles = c.dayCycleRepository.observeRecent(7).state(emptyList<DayCycleEntity>())
    val routine = c.routine.routine.state(Routine())
    val water = c.hydration.observeStatus().state(HydrationStatus(null, 0, 2000, 0))
    val waterEntries = c.hydration.observeEntries().state(emptyList<WaterIntakeEntity>())
    val waterConfig = c.hydrationSettings.config.state(HydrationConfig())
    val rules = c.screenGuard.observeRules().state(emptyList<AppRestrictionRuleEntity>())
    val shieldHitsToday = c.screenGuard.observeShieldHitsToday().state(0)
    val youtubeTarget = c.impulseSettings.youtubeTarget.state(ImpulseSettings.DEFAULT_TARGET)
    val cleanStreak = c.impulse.observeCleanStreakDays().state(0)
    val impulseToday = c.impulse.observeTodayCount().state(0)

    val browse = c.browseSettings.config.state(BrowseConfig())
    val shieldRunning = BrowseShieldService.running
    val blockedThisWeek = c.impulse.observeBlockedThisWeek().state(0)

    /** The fixed Private DNS that would bypass the shield, or null. */
    private val _privateDns = MutableStateFlow<String?>(null)
    val privateDns: StateFlow<String?> = _privateDns.asStateFlow()

    private val _screen = MutableStateFlow(ScreenSnapshot())
    val screen: StateFlow<ScreenSnapshot> = _screen.asStateFlow()

    private val _readiness = MutableStateFlow<Map<ShipPermission, Boolean>>(emptyMap())
    val readiness: StateFlow<Map<ShipPermission, Boolean>> = _readiness.asStateFlow()

    private val _apps = MutableStateFlow<List<InstalledApp>>(emptyList())
    val apps: StateFlow<List<InstalledApp>> = _apps.asStateFlow()

    /** Called on every resume: permissions and usage can change while we're away in Settings. */
    fun refresh() {
        viewModelScope.launch(Dispatchers.IO) {
            _readiness.value = ShipPermission.entries.associateWith { ShipPermissions.isGranted(app, it) }
            val dns = BrowseApps.fixedPrivateDns(app)
            _privateDns.value = dns
            // Remembered so the shield can keep using it (an ad blocker, say) once it is switched off.
            if (dns != null && c.browseSettings.current().upstreamHost != dns) c.browseSettings.setUpstream(dns)
            val usage = c.screenUsage
            if (!usage.hasAccess()) {
                _screen.value = ScreenSnapshot(hasAccess = false)
                return@launch
            }
            val now = System.currentTimeMillis()
            val from = c.dayCycleRepository.active()?.wakeAtMillis?.takeIf { now - it < 30 * Times.HOUR }
                ?: Times.startOfDay(now)
            val summary = usage.summary(from, now)
            val labels = summary.appMillis.take(40).associate { (pkg, _) -> pkg to c.screenGuard.labelOf(pkg) }
            _screen.value = ScreenSnapshot(true, summary, labels)
        }
    }

    fun loadApps() {
        if (_apps.value.isNotEmpty()) return
        viewModelScope.launch(Dispatchers.IO) { _apps.value = c.screenGuard.installedApps() }
    }

    // Sleep
    fun goingToSleep() = launch { c.routine.setPendingSleepStart(System.currentTimeMillis()) }
    fun adjustSleep(cycleId: Long, sleepStart: Long?, wakeAt: Long) = launch { c.dayCycleRepository.adjustSleep(cycleId, sleepStart, wakeAt) }
    fun setBedtime(minute: Int) = launch { c.routine.setBedtime(minute) }
    fun setWake(minute: Int) = launch { c.routine.setWake(minute) }

    // Water
    fun logWater(ml: Int) = launch { c.hydration.log(ml) }
    fun deleteWater(id: Long) = launch { c.hydration.delete(id) }
    fun setWaterGoal(ml: Int) = launch { c.hydrationSettings.setGoal(ml) }
    fun setWaterInterval(minutes: Int) = launch { c.hydrationSettings.setInterval(minutes) }
    fun setTakeover(enabled: Boolean) = launch { c.hydrationSettings.setTakeoverEnabled(enabled) }

    // App limits
    fun saveRule(rule: AppRestrictionRuleEntity) = launch { c.screenGuard.saveRule(rule) }
    fun deleteRule(pkg: String) = launch { c.screenGuard.deleteRule(pkg) }

    // Urge reset
    fun setYoutubeTarget(target: String) = launch { c.impulseSettings.setYoutubeTarget(target) }

    // Browsing shield
    fun setShield(on: Boolean) = launch { c.browseSettings.setShield(on) }
    fun setCheckIn(minutes: Int) = launch { c.browseSettings.setCheckIn(minutes) }
    fun addSite(site: String) = launch { c.browseSettings.addSite(site) }
    fun removeSite(site: String) = launch { c.browseSettings.removeSite(site) }

    private fun launch(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { block() }
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY]!!
                DisciplineViewModel(app, app.appContainer)
            }
        }
    }
}
