package com.yearzero.app.feature.screenguard

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.yearzero.app.core.service.PaymentGuard
import com.yearzero.app.feature.daycycle.data.DayCycleRepository
import com.yearzero.app.feature.screenguard.data.AppRestrictionRuleEntity
import com.yearzero.app.feature.screenguard.data.ScreenGuardDao
import com.yearzero.app.feature.screenguard.data.ShieldEventEntity
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

data class InstalledApp(val packageName: String, val label: String)

class ScreenGuardRepository(
    private val context: Context,
    private val dao: ScreenGuardDao,
    private val dayCycles: DayCycleRepository,
    private val paymentGuard: PaymentGuard
) {
    fun observeRules(): Flow<List<AppRestrictionRuleEntity>> = dao.observeRules()

    suspend fun saveRule(rule: AppRestrictionRuleEntity) = dao.upsertRule(rule)

    suspend fun deleteRule(packageName: String) = dao.deleteRule(packageName)

    suspend fun logShield(event: ShieldEventEntity) = dao.insertShieldEvent(event)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeShieldHitsToday(): Flow<Int> = dayCycles.observeActive().flatMapLatest { cycle ->
        if (cycle == null) flowOf(0) else dao.observeShieldCountSince(cycle.wakeAtMillis)
    }

    /** Launchable apps a limit can be set on, sorted by name. Payment apps are never covered, so they are left out. */
    fun installedApps(): List<InstalledApp> {
        val pm = context.packageManager
        val upiApps = paymentGuard.upiApps()
        return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_ALL)
            .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
            .filter { it.first != context.packageName && !PaymentGuard.isPaymentApp(it.first, upiApps) }
            .distinctBy { it.first }
            .map { InstalledApp(it.first, it.second) }
            .sortedBy { it.label.lowercase() }
    }

    fun labelOf(packageName: String): String = try {
        val pm = context.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
    } catch (_: PackageManager.NameNotFoundException) {
        packageName
    }
}
