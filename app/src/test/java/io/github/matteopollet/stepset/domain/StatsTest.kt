package io.github.matteopollet.stepset.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class StatsTest {

    private var at = 0L
    private fun point(reps: Int, kg: Double? = 80.0) = ExercisePoint(++at, kg, reps)
    private fun trend(vararg points: ExercisePoint) = classifyTrend("Bench Press", "bench press", points.toList())

    @Test
    fun `fewer than three workouts is too new to judge`() {
        assertEquals(Trend.New, trend(point(8)).trend)
        assertEquals(Trend.New, trend(point(8), point(10)).trend)
    }

    @Test
    fun `climbing the rep ladder reads as rising`() {
        val t = trend(point(8), point(9), point(9), point(11))
        assertEquals(Trend.Rising, t.trend)
        assertEquals(2, t.deltaReps)
    }

    @Test
    fun `same best set over and over is a plateau`() {
        val t = trend(point(8), point(8), point(8), point(8))
        assertEquals(Trend.Stalled, t.trend)
        assertEquals(3, t.sessionsSinceBest)
    }

    @Test
    fun `a lighter best set reads as slipping`() {
        val t = trend(point(8, 100.0), point(8, 100.0), point(6, 80.0), point(6, 80.0))
        assertEquals(Trend.Slipping, t.trend)
        assertEquals(-20.0, t.behindLoadKg, 0.0)
    }

    @Test
    fun `the rep reset after a load bump still reads as progress`() {
        // Double progression: 80×12 was the record, then the load bumped and reps restarted.
        val t = trend(point(8, 80.0), point(12, 80.0), point(8, 82.5), point(8, 82.5))
        assertEquals(Trend.Rising, t.trend)
        assertEquals(2.5, t.deltaLoadKg, 0.0)
    }

    @Test
    fun `a load bump inside the recent window reads as rising`() {
        val t = trend(point(8, 80.0), point(8, 80.0), point(8, 80.0), point(8, 85.0))
        assertEquals(Trend.Rising, t.trend)
    }

    @Test
    fun `bodyweight work compares reps`() {
        val t = trend(point(10, null), point(10, null), point(12, null), point(12, null))
        assertEquals(Trend.Rising, t.trend)
    }

    @Test
    fun `a record on the last session resets the stall counter`() {
        val t = trend(point(8), point(9), point(8), point(8), point(10))
        assertEquals(0, t.sessionsSinceBest)
    }
}

class RhythmTest {

    // 2026-10-03 is a Saturday; its week starts Monday 2026-09-28.
    private val today = LocalDate.of(2026, 10, 3)
    private fun daysAgo(n: Long) = today.minusDays(n)

    @Test
    fun `sessions land in their calendar weeks`() {
        val r = rhythm(listOf(daysAgo(40), daysAgo(5), daysAgo(3), daysAgo(0)), today)
        assertEquals(12, r.weeks.size)
        assertEquals(3, r.weeks.last())
        assertEquals(1, r.weeks[6])
    }

    @Test
    fun `days since the last workout counts from today`() {
        val r = rhythm(listOf(daysAgo(4), daysAgo(9)), today)
        assertEquals(4, r.daysSinceLast)
    }

    @Test
    fun `no workouts leaves everything at zero`() {
        val r = rhythm(emptyList(), today)
        assertEquals(-1, r.daysSinceLast)
        assertEquals(0.0, r.sessionsPerWeek, 0.0)
        assertFalse(r.offCadence)
    }

    @Test
    fun `a gap far past the usual cadence is flagged`() {
        // Every ~2 days for weeks, then silent for 8 days.
        val dates = listOf(daysAgo(24), daysAgo(22), daysAgo(20), daysAgo(18), daysAgo(16), daysAgo(8))
        val r = rhythm(dates, today)
        assertEquals(2.0, r.typicalGapDays, 0.001)
        assertTrue(r.offCadence)
    }

    @Test
    fun `two sessions are too few to know a cadence`() {
        val r = rhythm(listOf(daysAgo(30), daysAgo(22)), today)
        assertFalse(r.cadenceKnown)
        assertFalse(r.offCadence)
        assertTrue(rhythm(listOf(daysAgo(6), daysAgo(4), daysAgo(2), daysAgo(0)), today).cadenceKnown)
    }

    @Test
    fun `training today can never be off cadence`() {
        val dates = listOf(daysAgo(8), daysAgo(6), daysAgo(4), daysAgo(2), daysAgo(0))
        assertFalse(rhythm(dates, today).offCadence)
    }

    @Test
    fun `too few gaps to know a cadence stays quiet`() {
        val r = rhythm(listOf(daysAgo(20), daysAgo(10)), today)
        assertFalse(r.offCadence)
    }

    @Test
    fun `a session is a record, better than last time, or says nothing`() {
        val earlier = listOf(ExercisePoint(1, 80.0, 10), ExercisePoint(2, 77.5, 12))
        assertEquals(Outcome.Record, outcomeOf(ExercisePoint(3, 80.0, 11), earlier))
        assertEquals(Outcome.Better(2.5, -2), outcomeOf(ExercisePoint(3, 80.0, 10), listOf(ExercisePoint(1, 82.5, 6), ExercisePoint(2, 77.5, 12))))
        assertNull(outcomeOf(ExercisePoint(3, 77.5, 12), earlier))
        assertNull(outcomeOf(ExercisePoint(3, 60.0, 5), emptyList()))
    }

    @Test
    fun `a workout dated after today reads as today`() {
        assertEquals(0, rhythm(listOf(today.plusDays(1)), today).daysSinceLast)
    }

    @Test
    fun `sessions per week averages the shown weeks since training began`() {
        // Old sessions outside the window don't count.
        val longHistory = List(100) { daysAgo(200L + it) } + List(24) { daysAgo(it * 3L) }
        assertEquals(24.0 / RHYTHM_WEEKS, rhythm(longHistory, today).sessionsPerWeek, 1e-9)
        // A history younger than the window isn't diluted by its empty weeks: Sep 19 to Sep 29 spans 3 weeks.
        assertEquals(6.0 / 3, rhythm(List(6) { daysAgo(it * 2L + 4) }, today).sessionsPerWeek, 1e-9)
    }
}
