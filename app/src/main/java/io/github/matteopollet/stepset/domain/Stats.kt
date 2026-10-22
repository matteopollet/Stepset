package io.github.matteopollet.stepset.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The best working set of one exercise in one finished workout. */
data class ExercisePoint(val finishedAtMs: Long, val loadKg: Double?, val reps: Int) {
    /**
     * Ranking: load first, then reps. A heavier top set always outranks, so the
     * rep-reset of a double-progression load bump (80×12 → 82.5×8) still reads as
     * progress; at equal load, more reps wins. Bodyweight sets rank on reps alone.
     */
    val rank: Rank get() = Rank(loadKg ?: 0.0, reps)

    /**
     * Chart value preserving the rank order (load dominates, reps add fine detail), so a
     * sparkline dips exactly when the trend verdict does — never on a load-bump rep reset.
     */
    val chartScore: Double get() = (loadKg ?: 0.0) * 10_000 + reps

    data class Rank(val loadKg: Double, val reps: Int) : Comparable<Rank> {
        override fun compareTo(other: Rank) = compareValuesBy(this, other, { it.loadKg }, { it.reps })
    }
}

enum class Trend { Rising, Stalled, Slipping, New }

/** How one exercise went in a workout, against every earlier workout of it. */
sealed interface Outcome {
    /** An all-time best set. */
    data object Record : Outcome

    /** Better than last time without beating the all-time best. */
    data class Better(val loadDeltaKg: Double, val repsDelta: Int) : Outcome
}

/** Null when there is nothing earlier to compare with, or the session did not beat the last one. */
fun outcomeOf(current: ExercisePoint, earlier: List<ExercisePoint>): Outcome? {
    val last = earlier.lastOrNull() ?: return null
    return when {
        current.rank > earlier.maxOf { it.rank } -> Outcome.Record
        current.rank > last.rank -> Outcome.Better((current.loadKg ?: 0.0) - (last.loadKg ?: 0.0), current.reps - last.reps)
        else -> null
    }
}

/** One exercise's progression, oldest points first. */
data class ExerciseTrend(
    val key: String,
    val name: String,
    val trend: Trend,
    val points: List<ExercisePoint>,
) {
    private val halves get() = split(points)
    private val olderBest get() = halves.first.maxByOrNull { it.rank }
    private val recentBest get() = halves.second.maxByOrNull { it.rank }

    /** Workouts since the exercise last set an all-time best; 0 when the last session was a record. */
    val sessionsSinceBest: Int
        get() {
            var best = ExercisePoint.Rank(0.0, 0)
            var lastRecord = -1
            points.forEachIndexed { index, point ->
                if (point.rank > best) {
                    best = point.rank
                    lastRecord = index
                }
            }
            return points.size - 1 - lastRecord
        }

    /** The most recent best set, for display. */
    val lastBest: ExercisePoint? get() = points.lastOrNull()

    /** All-time best set, for slipping rows. */
    val allTimeBest: ExercisePoint? get() = points.maxByOrNull { it.rank }

    /** Recent-window best minus older-window best; positive load means heavier top set. */
    val deltaLoadKg: Double get() = (recentBest?.loadKg ?: 0.0) - (olderBest?.loadKg ?: 0.0)

    /** Rep change of the recent-window best vs. the older window's — the signal at equal load. */
    val deltaReps: Int get() = (recentBest?.reps ?: 0) - (olderBest?.reps ?: 0)

    /** Gap between the latest session and the all-time best; negative when behind. */
    val behindLoadKg: Double get() = (lastBest?.loadKg ?: 0.0) - (allTimeBest?.loadKg ?: 0.0)
    val behindReps: Int get() = (lastBest?.reps ?: 0) - (allTimeBest?.reps ?: 0)

    companion object {
        /** Splits chronologically: the second half is the recent window. */
        fun split(points: List<ExercisePoint>): Pair<List<ExercisePoint>, List<ExercisePoint>> =
            points.take(points.size / 2) to points.drop(points.size / 2)
    }
}

/**
 * Classifies an exercise's best-set history. Three workouts are needed before calling a
 * plateau: the recent half's top set is compared with the older half's, load first then
 * reps — equal means the exercise has gone flat.
 */
fun classifyTrend(name: String, key: String, points: List<ExercisePoint>): ExerciseTrend {
    val trend = when {
        points.size < 3 -> Trend.New
        else -> {
            val (older, recent) = ExerciseTrend.split(points)
            val before = older.maxOf { it.rank }
            val now = recent.maxOf { it.rank }
            when {
                now > before -> Trend.Rising
                now < before -> Trend.Slipping
                else -> Trend.Stalled
            }
        }
    }
    return ExerciseTrend(key, name, trend, points)
}

const val RHYTHM_WEEKS = 12

/** How often the user trains, derived only from when workouts finished. */
data class Rhythm(
    /** Session counts per week, oldest first; the last entry is the current week. */
    val weeks: List<Int>,
    /** Days since the last finished workout; -1 when there is none yet. */
    val daysSinceLast: Long,
    /** Average sessions per week over the shown window. */
    val sessionsPerWeek: Double,
    /** Typical gap between sessions, in days; 0 when too few sessions to tell. */
    val typicalGapDays: Double,
    /** True when the current gap clearly exceeds the user's own cadence. */
    val offCadence: Boolean,
    /** False while there are too few sessions to know the user's cadence at all. */
    val cadenceKnown: Boolean,
)

/**
 * Buckets finished workout dates into the last [RHYTHM_WEEKS] calendar weeks
 * (Monday-start) and judges the current gap against the user's median inter-session
 * gap — "missed" is measured against their own cadence, not a fixed schedule.
 */
fun rhythm(finishedDates: List<LocalDate>, today: LocalDate): Rhythm {
    val startOfThisWeek = today.with(DayOfWeek.MONDAY)
    val firstWeekStart = startOfThisWeek.minusWeeks((RHYTHM_WEEKS - 1).toLong())
    val counts = IntArray(RHYTHM_WEEKS)
    finishedDates.forEach { date ->
        val index = (ChronoUnit.DAYS.between(firstWeekStart, date) / 7).toInt()
        if (index in counts.indices) counts[index]++
    }

    val distinctDays = finishedDates.distinct().sorted()
    // Average only over the weeks since training began: a 2-week-old history isn't diluted by 12.
    val firstIndex = distinctDays.firstOrNull()?.let { (ChronoUnit.DAYS.between(firstWeekStart, it) / 7).toInt() } ?: 0
    val activeWeeks = RHYTHM_WEEKS - firstIndex.coerceIn(0, RHYTHM_WEEKS - 1)
    val gaps = distinctDays.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b) }
    val typical = if (gaps.isEmpty()) 0.0 else median(gaps.map { it.toDouble() })
    // A workout dated after today (clock change, import) counts as today, never as "-1 day".
    val daysSince = distinctDays.lastOrNull()?.let { ChronoUnit.DAYS.between(it, today).coerceAtLeast(0) } ?: -1
    // At least three gaps before calling a drift, and the gap must clearly beat the
    // usual interval (double it, or at least two days past it).
    val known = gaps.size >= 3
    val off = known && daysSince > 0 &&
        daysSince.toDouble() > (typical * 2).coerceAtLeast(typical + 2)

    return Rhythm(
        weeks = counts.toList(),
        daysSinceLast = daysSince,
        sessionsPerWeek = counts.sum().toDouble() / activeWeeks,
        typicalGapDays = typical,
        offCadence = off,
        cadenceKnown = known,
    )
}

private fun median(values: List<Double>): Double {
    val sorted = values.sorted()
    val mid = sorted.size / 2
    return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2
}
