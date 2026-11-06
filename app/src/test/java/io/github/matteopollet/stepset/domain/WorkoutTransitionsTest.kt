package io.github.matteopollet.stepset.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutTransitionsTest {

    private val push = SessionPlan(
        name = "Push",
        exercises = listOf(
            ExercisePlan(
                "Bench press",
                List(4) { SetPlan(RepTarget(12), loadKg = 80.0) },
                restSeconds = 120,
                instructions = "Tuck your shoulder blades",
            ),
            ExercisePlan("Incline press", List(3) { SetPlan(RepTarget(8, 10), loadKg = 30.0) }),
            ExercisePlan("Dips", List(3) { SetPlan(RepTarget.amrap()) }),
        ),
    )

    private fun start() = startWorkout("PPL", push, defaultRestSeconds = 90, nowMs = 0)

    private val bench = 1L
    private val incline = 2L
    private val dips = 3L

    @Test
    fun `a set logs the planned values and starts the rest`() {
        val state = start().completeSet(nowMs = 1_000)
        val set = state.exercise(bench)!!.logged.single()
        assertEquals(12, set.reps)
        assertEquals(80.0, set.loadKg!!, 0.0)
        assertEquals(Rest(bench, set.id, 1_000, 120), state.rest)
        assertEquals(bench, state.currentId)
        assertEquals("Tuck your shoulder blades", state.exercise(bench)!!.instructions)
    }

    @Test
    fun `fewer reps on the third set is corrected during the rest`() {
        var state = start().completeSet(1).completeSet(2).completeSet(3)
        val third = state.exercise(bench)!!.logged[2]
        state = state.editSet(bench, third.id, reps = 10)
        assertEquals(listOf(12, 12, 10), state.exercise(bench)!!.logged.map { it.reps })
    }

    @Test
    fun `a forgotten set is added after the last one with its time`() {
        val logged = start().completeSet(1_000).completeSet(2_000)
        val state = logged.addLoggedSet(bench, reps = 9, loadKg = 75.0)
        val sets = state.exercise(bench)!!.logged
        assertEquals(listOf(12, 12, 9), sets.map { it.reps })
        assertEquals(75.0, sets.last().loadKg!!, 0.0)
        assertEquals(2_000, sets.last().completedAtMs)
        assertEquals(sets.last().id, state.lastId)
        assertTrue(sets.last().id > logged.lastId)
    }

    @Test
    fun `a corrected set can drop to bodyweight`() {
        var state = start().completeSet(1)
        val set = state.exercise(bench)!!.logged.single()
        state = state.editSet(bench, set.id, reps = 15, clearLoad = true)
        val edited = state.exercise(bench)!!.logged.single()
        assertEquals(15, edited.reps)
        assertNull(edited.loadKg)
    }

    @Test
    fun `stopping after three sets moves on to the next exercise`() {
        val state = start().completeSet(1).completeSet(2).completeSet(3).finishExercise(bench)
        assertEquals(ExerciseStatus.Done, state.exercise(bench)!!.status)
        assertEquals(3, state.exercise(bench)!!.targetSets)
        assertEquals(incline, state.currentId)
    }

    @Test
    fun `logging the last planned set moves on automatically`() {
        var state = start()
        repeat(4) { state = state.completeSet(it.toLong()) }
        assertEquals(ExerciseStatus.Done, state.exercise(bench)!!.status)
        assertEquals(incline, state.currentId)
        assertEquals(bench, state.rest!!.exerciseId)
    }

    @Test
    fun `an extra set can be added after the plan is done`() {
        var state = start()
        repeat(4) { state = state.completeSet(it.toLong()) }
        state = state.addSet(bench).selectExercise(bench).completeSet(10)
        assertEquals(5, state.exercise(bench)!!.logged.size)
        assertEquals(ExerciseStatus.Done, state.exercise(bench)!!.status)
    }

    @Test
    fun `a superset alternates set by set, then the partner finishes alone`() {
        var state = start().pairExercises(bench, incline)
        val order = List(7) { state.currentId.also { _ -> state = state.completeSet(it.toLong()) } }
        assertEquals(listOf(bench, incline, bench, incline, bench, incline, bench), order)
        assertEquals(dips, state.currentId)
    }

    @Test
    fun `a session plan can start with two exercises alternating`() {
        val plan = push.copy(exercises = push.exercises.mapIndexed { i, e -> e.copy(alternateWithNext = i == 1) })
        val state = startWorkout("PPL", plan, defaultRestSeconds = 90, nowMs = 0)
        assertEquals(dips, state.exercise(incline)!!.pairedWith)
        assertEquals(incline, state.exercise(dips)!!.pairedWith)
        assertNull(state.exercise(bench)!!.pairedWith)
    }

    @Test
    fun `pairing again ends the previous superset`() {
        val state = start().pairExercises(bench, incline).pairExercises(incline, dips)
        assertNull(state.exercise(bench)!!.pairedWith)
        assertEquals(dips, state.exercise(incline)!!.pairedWith)
        assertNull(state.unpairExercise(dips).exercise(incline)!!.pairedWith)
    }

    @Test
    fun `exercises can be done in any order`() {
        var state = start().selectExercise(dips)
        assertEquals(dips, state.currentId)
        repeat(3) { state = state.completeSet(it.toLong()) }
        assertEquals(bench, state.currentId)
    }

    @Test
    fun `a lowered load carries over to the following sets`() {
        val state = start().updateDraft(loadKg = 75.0).completeSet(1)
        assertEquals(75.0, state.exercise(bench)!!.nextDraft.loadKg!!, 0.0)
    }

    @Test
    fun `a load can be applied to all remaining sets`() {
        val state = start().updateDraft(loadKg = 70.0, applyLoadToRemaining = true)
        val planned = state.exercise(bench)!!.planned
        assertTrue(planned.all { it.loadKg == 70.0 })
    }

    @Test
    fun `rep ranges propose the top of the range on the first set, then repeat what was logged`() {
        var state = start().selectExercise(incline)
        assertEquals(10, state.current!!.nextDraft.reps)
        state = state.updateDraft(reps = 10).completeSet(1)
        assertEquals(10, state.exercise(incline)!!.nextDraft.reps)
        state = state.updateDraft(reps = 9).completeSet(2)
        assertEquals(9, state.exercise(incline)!!.nextDraft.reps)
    }

    @Test
    fun `AMRAP proposes the previous count`() {
        var state = start().selectExercise(dips)
        assertTrue(state.current!!.needsReps)
        state = state.updateDraft(reps = 15).completeSet(1)
        assertEquals(15, state.exercise(dips)!!.nextDraft.reps)
        assertFalse(state.exercise(dips)!!.needsReps)
    }

    @Test
    fun `swapping an exercise keeps its structure but drops planned loads`() {
        val state = start().swapExercise(bench, "Machine chest press")
        val run = state.exercise(bench)!!
        assertEquals("Machine chest press", run.name)
        assertEquals("Bench press", run.replacedName)
        assertEquals(4, run.targetSets)
        assertNull(run.nextDraft.loadKg)
        assertNull(run.instructions)
        assertTrue(run.needsLoad)
        assertFalse(state.updateDraft(loadKg = 50.0).exercise(bench)!!.needsLoad)
    }

    @Test
    fun `an unplanned exercise is inserted right after the current one`() {
        val state = start().addExercise("Cable fly", sets = 3, reps = RepTarget(15), restSeconds = 60)
        assertEquals(listOf("Bench press", "Cable fly", "Incline press", "Dips"), state.exercises.map { it.name })
        assertEquals("Cable fly", state.upNext!!.name)
    }

    @Test
    fun `undoing a set reopens the exercise and cancels its rest`() {
        var state = start()
        repeat(4) { state = state.completeSet(it.toLong()) }
        val last = state.exercise(bench)!!.logged.last()
        state = state.deleteSet(bench, last.id)
        assertEquals(ExerciseStatus.Pending, state.exercise(bench)!!.status)
        assertNull(state.rest)
    }

    @Test
    fun `skipping untouched exercises completes the workout`() {
        var state = start()
        repeat(4) { state = state.completeSet(it.toLong()) }
        state = state.finishExercise(incline).finishExercise(dips)
        assertEquals(ExerciseStatus.Skipped, state.exercise(dips)!!.status)
        assertTrue(state.isComplete)
    }

    @Test
    fun `the final set does not start a rest`() {
        var state = start().finishExercise(incline).finishExercise(dips)
        repeat(4) { state = state.completeSet(it.toLong()) }
        assertNull(state.rest)
        assertTrue(state.isComplete)
    }

    @Test
    fun `rest phases follow the clock and can be adjusted`() {
        val rest = start().completeSet(0).adjustRest(30).rest!!
        assertEquals(150, rest.durationSeconds)
        assertEquals(RestPhase.Resting, rest.phase(100_000))
        assertEquals(RestPhase.AlmostDone, rest.phase(145_000))
        assertEquals(RestPhase.Overtime, rest.phase(151_000))
    }

    @Test
    fun `volume ignores warm-up sets`() {
        val session = SessionPlan(
            "Legs",
            listOf(ExercisePlan("Squat", listOf(SetPlan(RepTarget(5), 60.0, type = SetType.Warmup), SetPlan(RepTarget(5), 100.0)))),
        )
        val state = startWorkout(null, session, 90, 0).completeSet(1).completeSet(2)
        assertEquals(500.0, state.volumeKg, 0.0)
        assertFalse(state.loggedSets.isEmpty())
    }

    @Test
    fun `a forgotten session ends shortly after its last set`() {
        val logged = start().completeSet(nowMs = 60_000)
        assertEquals(120_000L, logged.finish(nowMs = 120_000).finishedAtMs)
        assertEquals(60_000 + FORGOTTEN_AFTER_MS, logged.finish(nowMs = 9 * 3_600_000L).finishedAtMs)
    }

    @Test
    fun `spare time goes to the exercises with the fewest sets, up to four`() {
        val state = start().extendSession(extraSeconds = 600)
        assertEquals(listOf(4, 4, 4), state.exercises.map { it.targetSets })
    }

    @Test
    fun `extra sets stop when the time left fits no more and skip finished exercises`() {
        assertEquals(listOf(4, 4, 3), start().extendSession(extraSeconds = 200).exercises.map { it.targetSets })
        val state = start().finishExercise(incline).extendSession(extraSeconds = 600)
        assertEquals(listOf(4, 0, 4), state.exercises.map { it.targetSets })
    }

    @Test
    fun `another machine files the exercise apart and the same gym's machines follow`() {
        val logged = start().completeSet(1_000)
        val known = listOf("Incline press · Gerland", "Bench press · Part-Dieu")
        val state = logged.setMachine(bench, " Gerland ", known)
        assertEquals("Bench press · Gerland", state.exercise(bench)!!.historyName)
        assertEquals(1, state.exercise(bench)!!.logged.size)
        assertEquals("Incline press · Gerland", state.exercise(incline)!!.historyName)
        assertEquals("Dips", state.exercise(dips)!!.historyName)
        assertNull(state.setMachine(bench, null).exercise(bench)!!.machine)
        assertNull(state.swapExercise(bench, "Dumbbell press").exercise(bench)!!.machine)
    }

    @Test
    fun `known machines are read back from history names`() {
        val names = listOf("Chest fly · Gerland", "chest fly · Part-Dieu", "Chest fly", "Chest fly machine · Gerland")
        assertEquals(listOf("Gerland", "Part-Dieu"), machinesOf("Chest fly", names))
    }
}
