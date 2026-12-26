package com.yearzero.app.core.service

import android.app.Notification
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.yearzero.app.R
import com.yearzero.app.appContainer
import com.yearzero.app.core.notifications.Channels
import com.yearzero.app.core.notifications.NotificationIds
import com.yearzero.app.core.notifications.OpenTab
import com.yearzero.app.feature.browse.BrowseShieldService
import com.yearzero.app.feature.browse.BrowseWatch
import com.yearzero.app.feature.finance.capture.BillReminder
import com.yearzero.app.feature.health.GymNudge
import com.yearzero.app.feature.hydration.HydrationReceiver
import com.yearzero.app.feature.hydration.HydrationScheduler
import com.yearzero.app.feature.hydration.HydrationStatus
import com.yearzero.app.feature.learning.StudyReminder
import com.yearzero.app.feature.screenguard.AppBlockerEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import com.yearzero.app.feature.daycycle.NightWatch
import kotlinx.coroutines.withContext

/**
 * Lightweight always-on monitor (Architecture.md 7): enforces app limits, keeps the unlock receiver
 * and water alarms alive on ColorOS, reviews night activity, and shows a
 * silent status card.
 */
class GuardianKeepAliveService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var water: HydrationStatus? = null
    private var unlocks: Int? = null
    private val sleepSignal = MutableStateFlow(0L)
    private val screenOn = MutableStateFlow(false)

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> onUnlock()
                Intent.ACTION_SCREEN_ON -> {
                    screenOn.value = true
                    refreshScreen()
                }
                Intent.ACTION_SCREEN_OFF -> {
                    screenOn.value = false
                    sleepSignal.value++
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        Channels.createAll(this)
        ServiceCompat.startForeground(
            this, NotificationIds.GUARDIAN, buildNotification(),
            if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE else 0
        )
        ContextCompat.registerReceiver(
            this, screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
            },
            // Exported, because the unlock broadcast comes from System UI, which a non-exported receiver
            // never hears. Other apps can't fake these three: Android protects them.
            ContextCompat.RECEIVER_EXPORTED
        )
        val container = appContainer
        screenOn.value = getSystemService(PowerManager::class.java).isInteractive
        scope.launch(Dispatchers.IO) { AppBlockerEngine(this@GuardianKeepAliveService, container).run(screenOn) }
        scope.launch(Dispatchers.IO) { BrowseWatch(this@GuardianKeepAliveService, container).run(screenOn) }
        // Starts the shield after a reboot, and restarts it when its settings change.
        scope.launch(Dispatchers.IO) {
            container.browseSettings.config.map { it.copy(checkInMinutes = 0) }.distinctUntilChanged().collect {
                if (it.shieldOn) BrowseShieldService.refresh(this@GuardianKeepAliveService)
                else if (BrowseShieldService.running.value) BrowseShieldService.stop(this@GuardianKeepAliveService)
            }
        }
        scope.launch {
            container.hydration.observeStatus().collect {
                water = it
                post()
            }
        }
        scope.launch(Dispatchers.IO) {
            HydrationScheduler.ensureScheduled(this@GuardianKeepAliveService)
            StudyReminder.ensureScheduled(this@GuardianKeepAliveService)
            GymNudge.ensureScheduled(this@GuardianKeepAliveService)
            checkBills()
        }
        scope.launch(Dispatchers.IO) {
            sleepSignal.collectLatest {
                // Let UsageStats flush the event. A newer lock/unlock cancels the pending checks.
                delay(1500)
                if (container.sleepTracker.refresh()) container.lifeAnalyzer.rollUp()
                delay(if (screenOn.value) NightWatch.CHECK else NightWatch.SETTLE)
                if (container.sleepTracker.refresh()) container.lifeAnalyzer.rollUp()
                while (true) {
                    delay(NightWatch.SETTLE)
                    if (container.sleepTracker.refresh()) container.lifeAnalyzer.rollUp()
                }
            }
        }
        container.stepTracker.start()
        refreshScreen()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        unregisterReceiver(screenReceiver)
        appContainer.stepTracker.stop()
        scope.cancel()
        super.onDestroy()
    }

    private fun onUnlock() {
        val container = appContainer
        sleepSignal.value++
        scope.launch(Dispatchers.IO) {
            HydrationScheduler.ensureScheduled(this@GuardianKeepAliveService)
            StudyReminder.ensureScheduled(this@GuardianKeepAliveService)
            GymNudge.ensureScheduled(this@GuardianKeepAliveService)
            container.lifeAnalyzer.rollUp()
            checkBills()
        }
        container.stepTracker.start()
        refreshScreen()
    }

    /** A problem in the Vault must never take this service down with it. */
    private suspend fun checkBills() {
        val container = appContainer
        try {
            BillReminder.daily(this, container.finance, container.capture, container.financePreferences)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("YearZero", "Bill check failed: ${e.javaClass.simpleName}")
        }
    }

    private fun refreshScreen() {
        val container = appContainer
        scope.launch {
            val count = withContext(Dispatchers.IO) {
                val usage = container.screenUsage
                if (!usage.hasAccess()) return@withContext null
                val now = System.currentTimeMillis()
                val from = container.dayCycleRepository.active()?.wakeAtMillis ?: (now - 12 * 60 * 60 * 1000L)
                usage.summary(from, now).unlocks
            }
            unlocks = count
            post()
        }
    }

    private fun post() {
        NotificationManagerCompat.from(this).let { manager ->
            if (manager.areNotificationsEnabled()) {
                try {
                    manager.notify(NotificationIds.GUARDIAN, buildNotification())
                } catch (_: SecurityException) {
                }
            }
        }
    }

    private fun buildNotification(): Notification {
        val w = water
        val waterText = if (w != null) "Water ${w.consumedMl}/${w.goalMl} ml" else "Water —"
        val unlockText = unlocks?.let { " · $it unlocks" } ?: ""
        return NotificationCompat.Builder(this, Channels.GUARDIAN)
            .setSmallIcon(R.drawable.ic_stat_yearzero)
            .setContentTitle(waterText + unlockText)
            .setContentText("YearZero is keeping watch")
            .setOngoing(true)
            .setSilent(true)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(OpenTab.pending(this, OpenTab.DECK, 1))
            .addAction(0, "+250 ml", HydrationReceiver.addIntent(this, 250))
            .build()
    }

    companion object {
        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, GuardianKeepAliveService::class.java))
            } catch (_: RuntimeException) {
                // Android refused a background start; the next app open or unlock will retry.
            }
        }
    }
}

/** Restores the service above, and with it the water alarms, after a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        GuardianKeepAliveService.start(context)
    }
}
