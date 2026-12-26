package com.yearzero.app.feature.nila

import com.yearzero.app.core.time.Times
import com.yearzero.app.feature.daycycle.RoutineSettings
import com.yearzero.app.feature.daycycle.data.DayCycleEntity
import com.yearzero.app.feature.daycycle.data.DayCycleRepository
import com.yearzero.app.feature.daycycle.data.sleptMillis
import com.yearzero.app.feature.finance.FoodSignal
import com.yearzero.app.feature.hydration.HydrationPacer
import com.yearzero.app.feature.hydration.HydrationRepository
import com.yearzero.app.feature.hydration.HydrationSettings
import com.yearzero.app.feature.hydration.data.WaterDao
import com.yearzero.app.feature.impulse.data.ImpulseDao
import com.yearzero.app.feature.learning.LearningRepository
import com.yearzero.app.feature.health.data.HealthDao
import com.yearzero.app.feature.health.data.MealQuality
import com.yearzero.app.feature.health.data.WorkoutSplit
import com.yearzero.app.feature.learning.TextChunker
import com.yearzero.app.feature.learning.data.KnowledgeChunkEntity
import com.yearzero.app.feature.nila.data.BountyEventEntity
import com.yearzero.app.feature.nila.data.BountySource
import com.yearzero.app.feature.nila.data.CaptainNoteEntity
import com.yearzero.app.feature.nila.data.DailyLifeSummaryEntity
import com.yearzero.app.feature.nila.data.NilaDao
import com.yearzero.app.feature.screenguard.ScreenGuardRepository
import com.yearzero.app.feature.screenguard.ScreenUsageReader
import com.yearzero.app.feature.screenguard.data.ScreenGuardDao
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Turns raw logs from every module into one summary per logical day. */
class LifeAnalyzer(
    private val nilaDao: NilaDao,
    private val dayCycles: DayCycleRepository,
    private val routine: RoutineSettings,
    private val usage: ScreenUsageReader,
    private val screenGuard: ScreenGuardRepository,
    private val screenGuardDao: ScreenGuardDao,
    private val waterDao: WaterDao,
    private val hydration: HydrationRepository,
    private val hydrationSettings: HydrationSettings,
    private val impulseDao: ImpulseDao,
    private val learning: LearningRepository,
    private val healthDao: HealthDao,
    private val food: FoodSignal
) {
    private val lock = Mutex()

    private suspend fun summarize(cycle: DayCycleEntity, end: Long): DailyLifeSummaryEntity {
        val from = cycle.wakeAtMillis
        val screen = if (usage.hasAccess()) usage.summary(from, end).takeIf { it.screenOnMillis > 0 } else null
        val bedtimeAt = HydrationPacer.bedtimeAfter(from, routine.current().bedtimeMinute, Times.zone())
        val limited = screenGuardDao.rules().map { it.packageName }.toSet()
        val top = screen?.appMillis?.firstOrNull()
        val training = healthDao.finishedOn(cycle.logicalDate).filter { it.split != WorkoutSplit.REST }
        val meals = healthDao.meals(cycle.logicalDate)
        return DailyLifeSummaryEntity(
            logicalDate = cycle.logicalDate,
            sleptMinutes = cycle.sleptMillis()?.toMinutes(),
            unlocks = screen?.unlocks,
            screenMinutes = screen?.screenOnMillis?.toMinutes(),
            lateMinutes = screen?.let { if (bedtimeAt < end) usage.summary(bedtimeAt, end).screenOnMillis.toMinutes() else 0 },
            limitedAppMinutes = screen?.appMillis?.filter { it.first in limited }?.sumOf { it.second }?.toMinutes(),
            topApp = top?.let { screenGuard.labelOf(it.first) },
            topAppMinutes = top?.second?.toMinutes(),
            shieldHits = screenGuardDao.shieldCount(from, end),
            impulseEvents = impulseDao.count(from, end),
            impulseLapses = impulseDao.lapses(from, end),
            waterMl = waterDao.total(cycle.id),
            waterGoalMl = hydrationSettings.current().goalMl,
            topicsDone = learning.dao.completedBetween(from, end),
            topicsOverdue = learning.dao.due(cycle.logicalDate).size,
            berries = nilaDao.berriesOn(cycle.logicalDate),
            workoutMinutes = training.takeIf { it.isNotEmpty() }?.sumOf { it.durationMinutes ?: 0 },
            cleanMeals = meals.takeIf { it.isNotEmpty() }?.count { it.quality == MealQuality.CLEAN },
            junkMeals = meals.takeIf { it.isNotEmpty() }?.count { it.quality == MealQuality.JUNK },
            steps = healthDao.metric(cycle.logicalDate)?.steps,
            mealsBought = food.mealsBought(from, end),
            calories = meals.mapNotNull { it.calories }.takeIf { it.isNotEmpty() }?.sum()
        )
    }

    /**
     * Stores a summary for every finished day that has none yet, and pays out its daily berries.
     * Android only keeps detailed usage for a few days, so this runs on unlock, not just on open.
     */
    suspend fun rollUp() = lock.withLock {
        for (cycle in dayCycles.observeRecent(RECENT_DAYS).first().sortedBy { it.wakeAtMillis }) {
            val end = cycle.nextWakeAtMillis ?: continue
            if (nilaDao.summary(cycle.logicalDate) != null) continue
            val day = summarize(cycle, end)
            if (day.waterMl >= day.waterGoalMl) award(BountySource.WATER, NilaRules.BERRIES_WATER, cycle, end)
            if ((day.sleptMinutes ?: 0) >= 7 * 60) award(BountySource.SLEEP, NilaRules.BERRIES_SLEEP, cycle, end)
            if (day.impulseEvents > 0 && day.impulseLapses == 0) award(BountySource.CLEAN_DAY, NilaRules.BERRIES_CLEAN_DAY, cycle, end)
            nilaDao.upsertSummary(day.copy(berries = nilaDao.berriesOn(cycle.logicalDate)))
        }
    }

    private suspend fun award(source: BountySource, berries: Int, cycle: DayCycleEntity, at: Long) {
        nilaDao.award(
            BountyEventEntity(
                source = source, berries = berries, logicalDate = cycle.logicalDate, occurredAtMillis = at,
                dedupeKey = "${source.name.lowercase()}-${cycle.logicalDate}"
            )
        )
    }

    /** Today so far, or null before the first wake-up is recorded. */
    suspend fun today(now: Long = System.currentTimeMillis()): Pair<DailyLifeSummaryEntity, Verdict>? {
        val cycle = dayCycles.active() ?: return null
        val day = summarize(cycle, now)
        val history = nilaDao.recentSummaries(HISTORY_DAYS).filter { it.logicalDate < cycle.logicalDate }
        return day to NilaRules.judge(day, history, live = true, waterBehindMl = hydration.status(now).behindMl)
    }

    /** Everything Offline Nila answers from; no passage, the chat adds that. */
    suspend fun offlineFacts(now: Long = System.currentTimeMillis()): OfflineFacts {
        val bedtime = routine.current().bedtimeMinute
        val total = nilaDao.observeBounty().first()
        val cycle = dayCycles.active() ?: return OfflineFacts(null, null, bedtimeMinute = bedtime, totalBerries = total)
        val day = summarize(cycle, now)
        val behind = hydration.status(now).behindMl
        val history = nilaDao.recentSummaries(HISTORY_DAYS).filter { it.logicalDate < cycle.logicalDate }
        return OfflineFacts(day, NilaRules.judge(day, history, live = true, waterBehindMl = behind), behind, bedtime, total)
    }

    suspend fun verdictFor(day: DailyLifeSummaryEntity): Verdict = NilaRules.judge(
        day, nilaDao.recentSummaries(HISTORY_DAYS).filter { it.logicalDate < day.logicalDate }, live = false
    )

    private fun Long.toMinutes(): Int = (this / Times.MINUTE).toInt()

    private companion object {
        const val RECENT_DAYS = 7
        const val HISTORY_DAYS = 14
    }
}

/** Captain's Log. Every note is also indexed, so lessons and Nila can find it. */
class CaptainsLog(private val dao: NilaDao, private val learning: LearningRepository) {
    fun observe() = dao.observeNotes()

    suspend fun note(id: Long) = dao.note(id)

    /** Saves and returns the note's id; an entirely blank note is not kept. */
    suspend fun save(id: Long?, title: String, body: String): Long? {
        if (title.isBlank() && body.isBlank()) return id
        val now = System.currentTimeMillis()
        val heading = title.trim().ifEmpty { body.trim().lineSequence().first().take(60) }
        val existing = id?.let { dao.note(it) }
        val noteId = if (existing != null) {
            dao.updateNote(existing.copy(title = heading, body = body, updatedAtMillis = now))
            existing.id
        } else {
            dao.insertNote(CaptainNoteEntity(title = heading, body = body, createdAtMillis = now, updatedAtMillis = now))
        }
        learning.dao.deleteChunksOfNote(noteId)
        learning.dao.insertChunks(TextChunker.chunk("$heading\n\n$body").map { KnowledgeChunkEntity(noteId = noteId, sourceTitle = "Captain's Log: $heading", content = it) })
        return noteId
    }

    suspend fun delete(id: Long) {
        learning.dao.deleteChunksOfNote(id)
        dao.deleteNote(id)
    }
}
