package com.yearzero.app

import android.content.Context
import com.yearzero.app.core.data.SettingsStore
import com.yearzero.app.core.database.YearZeroDatabase
import com.yearzero.app.core.network.AiSettings
import com.yearzero.app.core.network.LlmRouter
import com.yearzero.app.core.security.SecretVault
import com.yearzero.app.core.service.PaymentGuard
import com.yearzero.app.feature.browse.BrowseSettings
import com.yearzero.app.feature.browse.BrowseTriggers
import com.yearzero.app.feature.daycycle.RoutineSettings
import com.yearzero.app.feature.daycycle.SleepTracker
import com.yearzero.app.feature.daycycle.data.DayCycleRepository
import com.yearzero.app.feature.finance.FinancePreferences
import com.yearzero.app.feature.finance.FinanceRepository
import com.yearzero.app.feature.finance.FoodSignal
import com.yearzero.app.feature.finance.backup.BackupRepository
import com.yearzero.app.feature.finance.capture.CaptureProcessor
import com.yearzero.app.feature.finance.capture.CaptureRepository
import com.yearzero.app.feature.finance.lock.VaultLock
import com.yearzero.app.feature.health.HealthRepository
import com.yearzero.app.feature.health.HealthSettings
import com.yearzero.app.feature.health.StepTracker
import com.yearzero.app.feature.hydration.HydrationRepository
import com.yearzero.app.feature.hydration.HydrationSettings
import com.yearzero.app.feature.impulse.ImpulseRepository
import com.yearzero.app.feature.impulse.ImpulseSettings
import com.yearzero.app.feature.learning.LearningRepository
import com.yearzero.app.feature.learning.StudySettings
import com.yearzero.app.feature.learning.WikipediaResearch
import com.yearzero.app.feature.learning.WorkManagerLearningJobs
import com.yearzero.app.feature.nila.CaptainsLog
import com.yearzero.app.feature.nila.LifeAnalyzer
import com.yearzero.app.feature.nila.NilaActions
import com.yearzero.app.feature.nila.NilaChat
import com.yearzero.app.feature.screenguard.ScreenGuardRepository
import com.yearzero.app.feature.screenguard.ScreenUsageReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Manual dependency injection (Architecture.md principle 1). One instance lives in
 * [YearZeroApplication]; everything is created lazily on first use.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    /** For work that must finish even if the screen that started it is closed. */
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database: YearZeroDatabase by lazy { YearZeroDatabase.build(appContext) }
    val settings: SettingsStore by lazy { SettingsStore(appContext) }
    val secretVault: SecretVault by lazy { SecretVault(appContext) }

    // Day cycle & sleep
    val routine: RoutineSettings by lazy { RoutineSettings(appContext) }
    val dayCycleRepository: DayCycleRepository by lazy { DayCycleRepository(database.dayCycleDao()) }
    val sleepTracker: SleepTracker by lazy { SleepTracker(appContext, dayCycleRepository, routine, screenUsage) }

    // Screen guard
    val screenUsage: ScreenUsageReader by lazy { ScreenUsageReader(appContext) }
    val paymentGuard: PaymentGuard by lazy { PaymentGuard(appContext, screenUsage) }
    val screenGuard: ScreenGuardRepository by lazy {
        ScreenGuardRepository(appContext, database.screenGuardDao(), dayCycleRepository, paymentGuard)
    }

    // Hydration
    val hydrationSettings: HydrationSettings by lazy { HydrationSettings(appContext) }
    val hydration: HydrationRepository by lazy {
        HydrationRepository(database.waterDao(), dayCycleRepository, hydrationSettings, routine)
    }

    // Urge reset
    val impulseSettings: ImpulseSettings by lazy { ImpulseSettings(appContext) }
    val impulse: ImpulseRepository by lazy {
        val installedAt = appContext.packageManager.getPackageInfo(appContext.packageName, 0).firstInstallTime
        ImpulseRepository(database.impulseDao(), dayCycleRepository, installedAt)
    }

    // Browsing shield and check-ins
    val browseSettings: BrowseSettings by lazy { BrowseSettings(appContext) }
    val browseTriggers: BrowseTriggers by lazy { BrowseTriggers(appContext, this) }

    // AI
    val aiSettings: AiSettings by lazy { AiSettings(appContext, secretVault) }
    val llm: LlmRouter by lazy { LlmRouter(aiSettings) }

    // Learning
    val studySettings: StudySettings by lazy { StudySettings(appContext) }
    val learning: LearningRepository by lazy {
        LearningRepository(
            database.learningDao(), database.nilaDao(), dayCycleRepository, llm, WikipediaResearch(), WorkManagerLearningJobs(appContext)
        )
    }

    // Health
    val healthSettings: HealthSettings by lazy { HealthSettings(appContext) }
    val health: HealthRepository by lazy {
        HealthRepository(database.healthDao(), database.nilaDao(), dayCycleRepository, healthSettings, llm)
    }
    val stepTracker: StepTracker by lazy { StepTracker(appContext, health, appScope) }

    // Vault. Money data stays on this phone: feature/finance may not use the network (enforced by a test).
    val financePreferences: FinancePreferences by lazy { FinancePreferences(appContext) }
    val finance: FinanceRepository by lazy { FinanceRepository(database) }
    val capture: CaptureRepository by lazy { CaptureRepository(database, finance) }
    val captureProcessor: CaptureProcessor by lazy { CaptureProcessor(appContext, finance, capture, financePreferences) }
    val financeBackup: BackupRepository by lazy { BackupRepository(database, financePreferences) }
    val vaultLock: VaultLock by lazy { VaultLock(secretVault) }
    /** The only window Health and Nila have into the Vault: meal times, no amounts. */
    val foodSignal: FoodSignal by lazy { FoodSignal(database.transactions()) }

    // Nila
    val lifeAnalyzer: LifeAnalyzer by lazy {
        LifeAnalyzer(
            database.nilaDao(), dayCycleRepository, routine, screenUsage, screenGuard, database.screenGuardDao(),
            database.waterDao(), hydration, hydrationSettings, database.impulseDao(), learning, database.healthDao(), foodSignal
        )
    }
    val captainsLog: CaptainsLog by lazy { CaptainsLog(database.nilaDao(), learning) }
    val nilaChat: NilaChat by lazy {
        NilaChat(
            database.nilaDao(), lifeAnalyzer, learning, llm, aiSettings,
            NilaActions(hydration, health, dayCycleRepository, captainsLog), captainsLog
        )
    }
}
