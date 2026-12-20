package com.yearzero.app

import android.app.Application
import android.content.Context

class YearZeroApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        // Notification channels and WorkManager schedules are registered here as each module lands.
    }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as YearZeroApplication).container
