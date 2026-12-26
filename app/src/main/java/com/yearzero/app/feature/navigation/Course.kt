package com.yearzero.app.feature.navigation

import androidx.compose.ui.geometry.Offset
import com.yearzero.app.feature.learning.data.LearningRoadmapEntity
import com.yearzero.app.feature.learning.data.RoadmapStatus
import com.yearzero.app.feature.learning.data.RoadmapTopicEntity
import java.time.LocalDate

/** The islands on the table in the order a course calls at them: from the near shore on the left, round to the right. */
internal enum class Isle(x: Float, z: Float) {
    RUINS(-.38f, .48f), LIGHTHOUSE(-.61f, -.16f), PEAKS(0f, -.66f), SUMMIT(.61f, -.16f), VILLAGE(.38f, .48f);

    val point = Offset(x, z)
    /** Where the ship lies at anchor before it. */
    val harbor = point * .37f
}

/** A few days of a course that belong to one island. */
internal data class Leg(val isle: Isle, val topics: List<RoadmapTopicEntity>) {
    val learned: Int = topics.count { it.completedAtMillis != null }
    val done: Boolean = learned == topics.size
    val days: String = topics.first().dayNumber.let { a -> topics.last().dayNumber.let { b -> if (a == b) "Day $a" else "Days $a–$b" } }
}

/** Shares a course out over the islands, as evenly as it goes; a course of three days calls at three of them. */
internal fun legs(topics: List<RoadmapTopicEntity>): List<Leg> {
    if (topics.isEmpty()) return emptyList()
    val ordered = topics.sortedBy { it.dayNumber }
    val n = minOf(Isle.entries.size, ordered.size)
    return List(n) { i -> Leg(Isle.entries[i], ordered.subList(i * ordered.size / n, (i + 1) * ordered.size / n)) }
}

/** The leg you are on: the first with something left to learn, or the last once all is done. */
internal fun List<Leg>.here(): Int = indexOfFirst { !it.done }.let { if (it < 0) lastIndex else it }

/** Courses that can be shown, the ones under way first. */
internal fun List<LearningRoadmapEntity>.charted(): List<LearningRoadmapEntity> =
    filter { it.status != RoadmapStatus.FAILED }.sortedWith(compareBy({ it.status == RoadmapStatus.COMPLETED }, { it.id }))

internal fun progressLine(topics: List<RoadmapTopicEntity>, today: LocalDate): String {
    val done = topics.count { it.completedAtMillis != null }
    val late = topics.count { it.completedAtMillis == null && it.scheduledDate < today }
    return when {
        done == topics.size -> "Course complete"
        late > 0 -> "$done of ${topics.size} days done · $late behind"
        else -> "$done of ${topics.size} days done · on course"
    }
}
