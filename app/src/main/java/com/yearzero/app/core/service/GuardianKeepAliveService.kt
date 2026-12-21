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
import com.yearzero.app.feature.finance.capture.BillReminder
import com.yearzero.app.feature.health.GymNudge
import com.yearzero.app.feature.hydration.HydrationReceiver
import com.yearzero.app.feature.hydration.HydrationScheduler
import com.yearzero.app.feature.hydration.HydrationStatus
import com.yearzero.app.feature.learning.StudyReminder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Lightweight always-on monitor (Architecture.md 7): keeps the unlock receiver and water alarms
 * alive on ColorOS, runs the morning sleep check on first unlock, and shows a silent status card.
 */
class GuardianKeepAliveService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var water: HydrationStatus? = null
    private var unlocks: Int? = null

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_USER_PRESENT -> onUnlock()
                Intent.ACTION_SCREEN_ON -> refreshScreen()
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
            },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        val container = appContainer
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
        scope.launch(Dispatchers.IO) {
            container.sleepTracker.onUnlock()
            HydrationScheduler.ensureScheduled(this@GuardianKeepAliveService)
            StudyReminder.ensureScheduled(this@GuardianKeepAliveService)
            GymNudge.ensureScheduled(this@GuardianKeepAliveService)
            container.lifeAnalyzer.rollUp()
            checkBills()
        }
        container.stepTracker.start()
        refreshScreen()
    }

    /** A problem in the Vault must never take the Guardian's service down with it. */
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

/** Restores the guardian and water alarms after a reboot or an app update. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        GuardianKeepAliveService.start(context)
    }
}
