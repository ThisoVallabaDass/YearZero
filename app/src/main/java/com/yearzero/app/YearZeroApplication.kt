package com.yearzero.app

import android.app.Application
import android.content.Context
import com.yearzero.app.core.notifications.Channels

class YearZeroApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Channels.createAll(this)
    }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as YearZeroApplication).container
