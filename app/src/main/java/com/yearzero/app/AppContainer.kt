package com.yearzero.app

import android.content.Context
import com.yearzero.app.core.data.SettingsStore
import com.yearzero.app.core.database.YearZeroDatabase
import com.yearzero.app.core.security.SecretVault
import com.yearzero.app.feature.daycycle.RoutineSettings
import com.yearzero.app.feature.daycycle.SleepTracker
import com.yearzero.app.feature.daycycle.data.DayCycleRepository
import com.yearzero.app.feature.hydration.HydrationRepository
import com.yearzero.app.feature.hydration.HydrationSettings
import com.yearzero.app.feature.impulse.ImpulseRepository
import com.yearzero.app.feature.impulse.ImpulseSettings
import com.yearzero.app.feature.screenguard.ScreenGuardRepository
import com.yearzero.app.feature.screenguard.ScreenUsageReader

/**
 * Manual dependency injection (Architecture.md principle 1). One instance lives in
 * [YearZeroApplication]; everything is created lazily on first use.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: YearZeroDatabase by lazy { YearZeroDatabase.build(appContext) }
    val settings: SettingsStore by lazy { SettingsStore(appContext) }
    val secretVault: SecretVault by lazy { SecretVault(appContext) }

    // Day cycle & sleep
    val routine: RoutineSettings by lazy { RoutineSettings(appContext) }
    val dayCycleRepository: DayCycleRepository by lazy { DayCycleRepository(database.dayCycleDao()) }
    val sleepTracker: SleepTracker by lazy { SleepTracker(appContext, dayCycleRepository, routine, screenUsage) }

    // Screen guard
    val screenUsage: ScreenUsageReader by lazy { ScreenUsageReader(appContext) }
    val screenGuard: ScreenGuardRepository by lazy {
        ScreenGuardRepository(appContext, database.screenGuardDao(), dayCycleRepository)
    }

    // Hydration
    val hydrationSettings: HydrationSettings by lazy { HydrationSettings(appContext) }
    val hydration: HydrationRepository by lazy {
        HydrationRepository(database.waterDao(), dayCycleRepository, hydrationSettings, routine)
    }

    // Impulse guardian
    val impulseSettings: ImpulseSettings by lazy { ImpulseSettings(appContext) }
    val impulse: ImpulseRepository by lazy {
        val installedAt = appContext.packageManager.getPackageInfo(appContext.packageName, 0).firstInstallTime
        ImpulseRepository(database.impulseDao(), dayCycleRepository, installedAt)
    }
}
