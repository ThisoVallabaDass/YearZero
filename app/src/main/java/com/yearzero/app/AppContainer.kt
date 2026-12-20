package com.yearzero.app

import android.content.Context
import com.yearzero.app.core.data.SettingsStore
import com.yearzero.app.core.database.YearZeroDatabase
import com.yearzero.app.core.security.SecretVault
import com.yearzero.app.feature.daycycle.data.DayCycleRepository

/**
 * Manual dependency injection (Architecture.md principle 1). One instance lives in
 * [YearZeroApplication]; everything is created lazily on first use.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: YearZeroDatabase by lazy { YearZeroDatabase.build(appContext) }
    val settings: SettingsStore by lazy { SettingsStore(appContext) }
    val secretVault: SecretVault by lazy { SecretVault(appContext) }

    val dayCycleRepository: DayCycleRepository by lazy { DayCycleRepository(database.dayCycleDao()) }
}
