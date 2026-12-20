package com.yearzero.app.feature.hydration

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.yearzero.app.R
import com.yearzero.app.appContainer
import com.yearzero.app.core.notifications.Channels
import com.yearzero.app.core.notifications.NotificationIds
import com.yearzero.app.core.notifications.OpenTab
import com.yearzero.app.core.notifications.safeNotify
import com.yearzero.app.core.time.Times
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Self-rescheduling alarm that drives the two-tier reminders (Architecture.md 4.3). */
object HydrationScheduler {
    private const val REQUEST_TICK = 21

    fun scheduleAt(context: Context, atMillis: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val tick = PendingIntent.getBroadcast(
            context, REQUEST_TICK,
            Intent(context, HydrationReceiver::class.java).setAction(HydrationReceiver.ACTION_TICK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val exact = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
        if (exact) {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, tick)
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, tick)
        }
    }

    /** Re-arms the alarm (after boot, update, or if it was missed). Safe to call often. */
    suspend fun ensureScheduled(context: Context) {
        val settings = context.appContainer.hydrationSettings
        val now = System.currentTimeMillis()
        val next = settings.current().nextAlarmAt
        val at = if (next > now) next else now + Times.MINUTE
        settings.setNextAlarmAt(at)
        scheduleAt(context, at)
    }

    suspend fun scheduleNext(context: Context, atMillis: Long) {
        context.appContainer.hydrationSettings.setNextAlarmAt(atMillis)
        scheduleAt(context, atMillis)
    }
}

/** Handles the reminder alarm and the notification buttons. */
class HydrationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_TICK -> HydrationReminder.tick(context)
                    ACTION_ADD -> {
                        val status = context.appContainer.hydration.log(intent.getIntExtra(EXTRA_ML, 250))
                        HydrationNotifier.showLogged(context, status)
                    }
                    ACTION_SNOOZE -> {
                        val until = System.currentTimeMillis() + SNOOZE_MINUTES * Times.MINUTE
                        context.appContainer.hydrationSettings.snooze(until)
                        NotificationManagerCompat.from(context).cancel(NotificationIds.HYDRATION)
                        HydrationScheduler.scheduleNext(context, until)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_TICK = "com.yearzero.app.WATER_TICK"
        const val ACTION_ADD = "com.yearzero.app.WATER_ADD"
        const val ACTION_SNOOZE = "com.yearzero.app.WATER_SNOOZE"
        const val EXTRA_ML = "ml"
        const val SNOOZE_MINUTES = 15

        fun addIntent(context: Context, ml: Int): PendingIntent = PendingIntent.getBroadcast(
            context, 2000 + ml,
            Intent(context, HydrationReceiver::class.java).setAction(ACTION_ADD).putExtra(EXTRA_ML, ml),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        fun snoozeIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
            context, 2999,
            Intent(context, HydrationReceiver::class.java).setAction(ACTION_SNOOZE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}

object HydrationReminder {
    private const val ON_PACE_TOLERANCE_ML = 100

    suspend fun tick(context: Context, now: Long = System.currentTimeMillis()) {
        val container = context.appContainer
        val cfg = container.hydrationSettings.current()
        val routine = container.routine.current()
        val next = now + cfg.intervalMinutes * Times.MINUTE

        // Asleep: stay quiet until the morning.
        if (routine.bedtime.contains(Times.minuteOfDay(now))) {
            NotificationManagerCompat.from(context).cancel(NotificationIds.HYDRATION)
            HydrationScheduler.scheduleNext(context, Times.nextOccurrence(routine.wakeMinute, now) + 30 * Times.MINUTE)
            return
        }
        if (cfg.snoozeUntil > now) {
            HydrationScheduler.scheduleNext(context, cfg.snoozeUntil)
            return
        }

        val status = container.hydration.status(now)
        if (status.goalReached || status.behindMl < ON_PACE_TOLERANCE_ML) {
            NotificationManagerCompat.from(context).cancel(NotificationIds.HYDRATION)
            HydrationScheduler.scheduleNext(context, next)
            return
        }

        val ignoredBefore = cfg.ignoredCount
        container.hydrationSettings.setIgnoredCount(ignoredBefore + 1)
        if (cfg.takeoverEnabled && HydrationPacer.shouldTakeover(status.behindMl, ignoredBefore)) {
            HydrationNotifier.takeover(context, status)
        } else {
            HydrationNotifier.remind(context, status)
        }
        HydrationScheduler.scheduleNext(context, next)
    }
}

object HydrationNotifier {
    fun remind(context: Context, status: HydrationStatus) {
        val notification = base(context, Channels.HYDRATION, status)
            .setContentText("You're ${status.behindMl} ml behind pace. Drink up, captain.")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        NotificationManagerCompat.from(context).safeNotify(NotificationIds.HYDRATION, notification)
    }

    /** Tier 2: take over the screen until water is logged or postponed. */
    fun takeover(context: Context, status: HydrationStatus) {
        val screenOn = context.getSystemService(PowerManager::class.java).isInteractive
        if (screenOn && Settings.canDrawOverlays(context)) {
            // Holding "Display over other apps" lets us open the takeover straight away.
            try {
                context.startActivity(HydrationTakeoverActivity.intent(context))
                return
            } catch (_: RuntimeException) {
                // Fall through to the full-screen notification.
            }
        }
        val fullScreen = PendingIntent.getActivity(
            context, 3001, HydrationTakeoverActivity.intent(context),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = base(context, Channels.TAKEOVER, status)
            .setContentText("${status.behindMl} ml behind. Log water to clear this.")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setFullScreenIntent(fullScreen, true)
            .build()
        NotificationManagerCompat.from(context).safeNotify(NotificationIds.HYDRATION, notification)
    }

    fun showLogged(context: Context, status: HydrationStatus) {
        val text = if (status.goalReached) "2 litres done. Well sailed!" else "${status.remainingMl} ml to go today."
        val notification = NotificationCompat.Builder(context, Channels.HYDRATION)
            .setSmallIcon(R.drawable.ic_stat_yearzero)
            .setContentTitle("Water: ${status.consumedMl} / ${status.goalMl} ml")
            .setContentText(text)
            .setSilent(true)
            .setTimeoutAfter(4_000)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).safeNotify(NotificationIds.HYDRATION, notification)
    }

    private fun base(context: Context, channel: String, status: HydrationStatus) =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_stat_yearzero)
            .setContentTitle("Water: ${status.consumedMl} / ${status.goalMl} ml")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(OpenTab.pending(context, OpenTab.DECK, 3000))
            .addAction(0, "+250 ml", HydrationReceiver.addIntent(context, 250))
            .addAction(0, "+500 ml", HydrationReceiver.addIntent(context, 500))
            .addAction(0, "Snooze 15m", HydrationReceiver.snoozeIntent(context))
            .setAutoCancel(true)
}
