package com.yearzero.app.feature.learning

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.yearzero.app.R
import com.yearzero.app.appContainer
import com.yearzero.app.core.notifications.Channels
import com.yearzero.app.core.notifications.NotificationIds
import com.yearzero.app.core.notifications.OpenTab
import com.yearzero.app.core.notifications.safeNotify
import com.yearzero.app.core.time.Alarms
import com.yearzero.app.core.time.Times
import com.yearzero.app.feature.learning.data.RoadmapStatus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class WorkManagerLearningJobs(private val context: Context) : LearningJobs {
    override fun buildRoadmap(roadmapId: Long) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "roadmap-$roadmapId", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<RoadmapWorker>().setInputData(workDataOf(KEY_ID to roadmapId)).build()
        )
    }

    override fun prepareLesson(topicId: Long, force: Boolean) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "lesson-$topicId", ExistingWorkPolicy.KEEP,
            OneTimeWorkRequestBuilder<LessonWorker>().setInputData(workDataOf(KEY_ID to topicId, KEY_FORCE to force)).build()
        )
    }

    companion object {
        const val KEY_ID = "id"
        const val KEY_FORCE = "force"
    }
}

class RoadmapWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val id = inputData.getLong(WorkManagerLearningJobs.KEY_ID, -1)
        val learning = applicationContext.appContainer.learning
        return try {
            learning.build(id)
            StudyReminder.ensureScheduled(applicationContext)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            learning.dao.setRoadmapStatus(id, RoadmapStatus.FAILED, e.message ?: "Something went wrong while building.")
            Result.failure()
        }
    }
}

class LessonWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        applicationContext.appContainer.learning.writeLesson(
            inputData.getLong(WorkManagerLearningJobs.KEY_ID, -1), inputData.getBoolean(WorkManagerLearningJobs.KEY_FORCE, false)
        )
        return Result.success()
    }
}

private val Context.studyDataStore: DataStore<Preferences> by preferencesDataStore(name = "study")

data class StudyConfig(val pingMinute: Int = 19 * 60, val nextAlarmAt: Long = 0)

class StudySettings(context: Context) {
    private val store = context.applicationContext.studyDataStore

    val config: Flow<StudyConfig> = store.data.map { StudyConfig(it[PING] ?: (19 * 60), it[NEXT] ?: 0L) }

    suspend fun current(): StudyConfig = config.first()

    suspend fun setPingMinute(minute: Int) {
        store.edit { it[PING] = minute }
    }

    suspend fun setNextAlarmAt(millis: Long) {
        store.edit { it[NEXT] = millis }
    }

    private companion object {
        val PING = intPreferencesKey("ping_minute")
        val NEXT = longPreferencesKey("next_alarm_at")
    }
}

/** The daily topic ping. It repeats every two hours until the topic is done or it is bedtime. */
object StudyReminder {
    private const val REQUEST = 51
    private const val REPEAT_MILLIS = 2 * Times.HOUR

    private suspend fun scheduleAt(context: Context, atMillis: Long) {
        context.appContainer.studySettings.setNextAlarmAt(atMillis)
        val intent = Intent(context, StudyReceiver::class.java)
        Alarms.set(
            context, atMillis,
            PendingIntent.getBroadcast(context, REQUEST, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        )
    }

    /** Re-arms the alarm after boot, an update or a missed run. Safe to call often. */
    suspend fun ensureScheduled(context: Context) {
        val config = context.appContainer.studySettings.current()
        val now = System.currentTimeMillis()
        val at = when {
            config.nextAlarmAt > now -> config.nextAlarmAt
            config.nextAlarmAt == 0L -> Times.nextOccurrence(config.pingMinute, now)
            else -> now + Times.MINUTE
        }
        scheduleAt(context, at)
    }

    suspend fun setPingMinute(context: Context, minute: Int) {
        context.appContainer.studySettings.setPingMinute(minute)
        scheduleAt(context, Times.nextOccurrence(minute, System.currentTimeMillis()))
    }

    suspend fun tick(context: Context, now: Long = System.currentTimeMillis()) {
        val container = context.appContainer
        val tomorrow = Times.nextOccurrence(container.studySettings.current().pingMinute, now)
        val bedtime = container.routine.current().bedtime
        val today = container.learning.today(now)
        val due = container.learning.dao.due(today)
        val cards = container.learning.dao.dueCardCount(today)

        if ((due.isEmpty() && cards == 0) || bedtime.contains(Times.minuteOfDay(now))) {
            NotificationManagerCompat.from(context).cancel(NotificationIds.STUDY)
            scheduleAt(context, tomorrow)
            return
        }
        container.learning.prepareNextLesson()

        val title = due.firstOrNull()?.let { "Day ${it.dayNumber}: ${it.title}" } ?: "Vivre Cards are due"
        val text = listOfNotNull(
            due.firstOrNull()?.objective,
            (due.size - 1).takeIf { it > 0 }?.let { "$it more waiting." },
            cards.takeIf { it > 0 }?.let { "$it card${if (it == 1) "" else "s"} to review." }
        ).joinToString(" ")
        NotificationManagerCompat.from(context).safeNotify(
            NotificationIds.STUDY,
            NotificationCompat.Builder(context, Channels.STUDY)
                .setSmallIcon(R.drawable.ic_stat_yearzero)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(OpenTab.pending(context, OpenTab.VOYAGE, 5000))
                .setAutoCancel(true)
                .build()
        )
        val again = now + REPEAT_MILLIS
        scheduleAt(context, if (bedtime.contains(Times.minuteOfDay(again))) tomorrow else minOf(again, tomorrow))
    }
}

class StudyReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                StudyReminder.tick(context)
            } finally {
                pending.finish()
            }
        }
    }
}
