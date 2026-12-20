package com.yearzero.app.feature.daycycle

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.yearzero.app.R
import com.yearzero.app.appContainer
import com.yearzero.app.core.notifications.Channels
import com.yearzero.app.core.notifications.NotificationIds
import com.yearzero.app.core.notifications.OpenTab
import com.yearzero.app.core.notifications.safeNotify
import com.yearzero.app.core.time.Times
import com.yearzero.app.feature.daycycle.data.DayCycleEntity
import com.yearzero.app.feature.daycycle.data.DayCycleRepository
import com.yearzero.app.feature.daycycle.data.SleepSource
import com.yearzero.app.feature.daycycle.data.sleptMillis
import com.yearzero.app.feature.screenguard.ScreenUsageReader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Runs once each morning on the first unlock (Architecture.md 4.1): infers last night's sleep
 * from screen-off time, opens today's cycle at the inferred wake-up, and asks for a 1-tap confirm.
 */
class SleepTracker(
    private val context: Context,
    private val dayCycles: DayCycleRepository,
    private val routine: RoutineSettings,
    private val usage: ScreenUsageReader
) {
    private val lock = Mutex()

    suspend fun onUnlock(now: Long = System.currentTimeMillis()) = lock.withLock {
        val here = Times.at(now)
        if (here.hour !in MORNING_START_HOUR until MORNING_END_HOUR) return@withLock
        val today = here.toLocalDate()
        val settings = routine.current()
        if (settings.lastSleepCheckDate == today.toString()) return@withLock

        val existing = dayCycles.byLogicalDate(today)
        if (existing != null && existing.sleepSource != SleepSource.AUTO) {
            routine.setLastSleepCheckDate(today.toString())
            return@withLock
        }

        val windowStart = today.minusDays(1).atTime(NIGHT_START_HOUR, 0).atZone(Times.zone()).toInstant().toEpochMilli()
        val guess = if (usage.hasAccess()) {
            SleepInference.longestSleep(usage.screenStateEvents(windowStart, now), windowStart, now)
        } else null

        val wakeAt = guess?.wakeAtMillis?.takeIf { Times.at(it).toLocalDate() == today } ?: now
        val sleepStart = settings.pendingSleepStart?.takeIf { it in windowStart until wakeAt }
            ?: guess?.sleepStartMillis?.takeIf { it < wakeAt }

        val cycle = dayCycles.recordWake(wakeAt, sleepStart, SleepSource.INFERRED)
        routine.setPendingSleepStart(null)
        routine.setLastSleepCheckDate(today.toString())
        SleepNotifier.showMorningPrompt(context, cycle)
    }

    private companion object {
        const val MORNING_START_HOUR = 4
        const val MORNING_END_HOUR = 14
        const val NIGHT_START_HOUR = 20
    }
}

object SleepNotifier {
    fun showMorningPrompt(context: Context, cycle: DayCycleEntity) {
        val slept = cycle.sleptMillis()
        val title = if (slept != null) "Slept ${Times.formatDuration(slept)}" else "Good morning, captain"
        val text = if (slept != null && cycle.sleepStartMillis != null) {
            "${Times.formatTime(cycle.sleepStartMillis)} – ${Times.formatTime(cycle.wakeAtMillis)}. Confirm or adjust."
        } else {
            "Woke up at ${Times.formatTime(cycle.wakeAtMillis)}? Confirm or adjust."
        }
        val confirm = PendingIntent.getBroadcast(
            context, 41,
            Intent(context, SleepActionReceiver::class.java)
                .setAction(SleepActionReceiver.ACTION_CONFIRM)
                .putExtra(SleepActionReceiver.EXTRA_CYCLE_ID, cycle.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, Channels.SLEEP)
            .setSmallIcon(R.drawable.ic_stat_yearzero)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(OpenTab.pending(context, OpenTab.DISCIPLINE, 40))
            .addAction(0, "Confirm", confirm)
            .addAction(0, "Adjust", OpenTab.pending(context, OpenTab.DISCIPLINE, 42))
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).safeNotify(NotificationIds.SLEEP, notification)
    }
}

class SleepActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_CONFIRM) return
        val id = intent.getLongExtra(EXTRA_CYCLE_ID, -1)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (id > 0) context.appContainer.dayCycleRepository.confirm(id)
                NotificationManagerCompat.from(context).cancel(NotificationIds.SLEEP)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_CONFIRM = "com.yearzero.app.SLEEP_CONFIRM"
        const val EXTRA_CYCLE_ID = "cycle_id"
    }
}
