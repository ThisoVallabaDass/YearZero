package com.yearzero.app.feature.health

import android.Manifest
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.yearzero.app.R
import com.yearzero.app.appContainer
import com.yearzero.app.core.notifications.Channels
import com.yearzero.app.core.notifications.NotificationIds
import com.yearzero.app.core.notifications.OpenTab
import com.yearzero.app.core.notifications.safeNotify
import com.yearzero.app.core.time.Alarms
import com.yearzero.app.core.time.Times
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Reads the phone's own step sensor while the keep-alive service runs. Nothing leaves the phone. */
class StepTracker(private val context: Context, private val health: HealthRepository, private val scope: CoroutineScope) : SensorEventListener {
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val counter: Sensor? = sensors.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
    private var listening = false

    val available: Boolean get() = counter != null

    fun permitted(): Boolean = Build.VERSION.SDK_INT < 29 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED

    /** Safe to call often; does nothing without the sensor or its permission. */
    @Synchronized
    fun start() {
        val sensor = counter ?: return
        if (listening || !permitted()) return
        // Batched for five minutes at a time, so the processor can stay asleep.
        listening = sensors.registerListener(this, sensor, SensorManager.SENSOR_DELAY_NORMAL, 5 * 60 * 1_000_000)
    }

    @Synchronized
    fun stop() {
        if (listening) sensors.unregisterListener(this)
        listening = false
    }

    /** Delivers batched steps now, for an up-to-date screen. */
    fun flush() {
        if (listening) sensors.flush(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val reading = event.values.firstOrNull()?.toLong() ?: return
        scope.launch(Dispatchers.IO) { health.onStepReading(reading) }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}

/** One gym nudge a day, and only while this week's target is still open. */
object GymNudge {
    private const val REQUEST = 61

    private fun intent(context: Context, action: String, request: Int): PendingIntent = PendingIntent.getBroadcast(
        context, request, Intent(context, HealthReceiver::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    private suspend fun scheduleAt(context: Context, atMillis: Long) {
        context.appContainer.healthSettings.setNextNudgeAt(atMillis)
        Alarms.set(context, atMillis, intent(context, HealthReceiver.ACTION_NUDGE, REQUEST))
    }

    /** Re-arms the alarm after boot, an update or a missed run. Safe to call often. */
    suspend fun ensureScheduled(context: Context) {
        val config = context.appContainer.healthSettings.current()
        val now = System.currentTimeMillis()
        scheduleAt(context, config.nextNudgeAt.takeIf { it > now } ?: Times.nextOccurrence(config.nudgeMinute, now))
    }

    suspend fun setMinute(context: Context, minute: Int) {
        context.appContainer.healthSettings.setNudgeMinute(minute)
        scheduleAt(context, Times.nextOccurrence(minute, System.currentTimeMillis()))
    }

    suspend fun tick(context: Context, now: Long = System.currentTimeMillis()) {
        val container = context.appContainer
        val config = container.healthSettings.current()
        scheduleAt(context, Times.nextOccurrence(config.nudgeMinute, now))

        val today = container.dayCycleRepository.today(now)
        val dao = container.health.dao
        val logged = dao.running() != null || dao.finishedOn(today).isNotEmpty()
        val days = dao.workoutDaysSince(HealthRules.weekStart(today))
        if (!HealthRules.shouldNudge(days, logged, config.workoutsPerWeek, today)) return

        val done = HealthRules.workoutsThisWeek(days, today)
        NotificationManagerCompat.from(context).safeNotify(
            NotificationIds.GYM,
            NotificationCompat.Builder(context, Channels.GYM)
                .setSmallIcon(R.drawable.ic_stat_yearzero)
                .setContentTitle("Training today, captain?")
                .setContentText("$done of ${config.workoutsPerWeek} workouts this week.")
                .setContentIntent(OpenTab.pending(context, OpenTab.HEALTH, 6000))
                .addAction(0, "Rest day", intent(context, HealthReceiver.ACTION_REST, REQUEST + 1))
                .setAutoCancel(true)
                .build()
        )
    }
}

class HealthReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_NUDGE -> GymNudge.tick(context)
                    ACTION_REST -> {
                        context.appContainer.health.logRestDay()
                        NotificationManagerCompat.from(context).cancel(NotificationIds.GYM)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_NUDGE = "com.yearzero.app.GYM_NUDGE"
        const val ACTION_REST = "com.yearzero.app.GYM_REST"
    }
}
