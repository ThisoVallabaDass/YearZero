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

/** Observe at lock/unlock boundaries, then check the thresholds without keeping the CPU awake. */
class SleepTracker(
    private val context: Context,
    private val dayCycles: DayCycleRepository,
    private val routine: RoutineSettings,
    private val usage: ScreenUsageReader
) {
    private val lock = Mutex()

    private val live = kotlinx.coroutines.flow.MutableStateFlow<NightReport?>(null)
    val night: kotlinx.coroutines.flow.StateFlow<NightReport?> = live

    suspend fun refresh(now: Long = System.currentTimeMillis()): Boolean = lock.withLock {
        val here = Times.at(now)
        val date = here.toLocalDate()
        val today = if (here.hour >= 22) date.plusDays(1) else date
        if (here.hour in 15..21 || !usage.hasAccess() || android.os.Build.VERSION.SDK_INT < 28) {
            live.value = null
            return@withLock false
        }
        val settings = routine.current()
        if (settings.lastSleepCheckDate == today.toString() ||
            dayCycles.byLogicalDate(today)?.sleepSource?.let { it != SleepSource.AUTO } == true) {
            live.value = null
            return@withLock false
        }
        val zone = Times.zone()
        val start = today.minusDays(1).atTime(22, 0).atZone(zone).toInstant().toEpochMilli()
        val morning = today.atTime(4, 0).atZone(zone).toInstant().toEpochMilli()
        val events = try {
            usage.events(start - 3 * 3_600_000L, now + 1)
        } catch (_: SecurityException) {
            live.value = null
            return@withLock false
        }
        val report = NightWatch.evaluate(events, start, morning, now)
        live.value = report
        val wake = report?.wake ?: return@withLock false
        val bedtime = settings.pendingSleepStart?.takeIf { it in (start - 2 * 3_600_000L) until wake }
            ?: report.bedtime ?: return@withLock false
        val cycle = dayCycles.recordNight(wake, bedtime, report) ?: return@withLock false
        routine.setPendingSleepStart(null)
        routine.setLastSleepCheckDate(today.toString())
        live.value = null
        SleepNotifier.showMorningPrompt(context, cycle)
        true
    }
}

object SleepNotifier {
    fun showMorningPrompt(context: Context, cycle: DayCycleEntity) {
        val slept = cycle.sleptMillis()
        val title = if (slept != null) "Estimated sleep · ${Times.formatDuration(slept)}" else "Good morning, captain"
        val text = if (slept != null && cycle.sleepStartMillis != null) {
            "${Times.formatTime(cycle.sleepStartMillis)} – ${Times.formatTime(cycle.wakeAtMillis)} · ${cycle.nightChecks} checks · ${cycle.nightResets} resets"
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
