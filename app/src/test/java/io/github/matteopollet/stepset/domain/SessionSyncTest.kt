package io.github.matteopollet.stepset.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionSyncTest {

    private val push = SessionPlan(
        name = "Push",
        exercises = listOf(
            ExercisePlan("Bench press", List(4) { SetPlan(RepTarget(12), loadKg = 80.0) }, restSeconds = 120, loadStepKg = 2.5),
            ExercisePlan("Incline press", List(3) { SetPlan(RepTarget(8, 10), loadKg = 30.0) }),
            ExercisePlan("Dips", List(3) { SetPlan(RepTarget.amrap()) }),
        ),
    )

    private var now = 0L
    private fun start() = startWorkout("PPL", push, defaultRestSeconds = 90, nowMs = 0)
    private fun WorkoutState.logSet(exerciseId: Long) = selectExercise(exerciseId).completeSet(++now)
    private fun ranAsPlanned() = start().logSet(1).logSet(2).logSet(3)

    @Test
    fun `a session ran as planned has nothing to sync`() {
        assertNull(ranAsPlanned().deviationFrom(push))
    }

    @Test
    fun `an exercise added mid-session shows as added`() {
        val state = start()
            .addExercise("Face pull", sets = 3, reps = RepTarget(15), restSeconds = 90)
            .logSet(1).logSet(2).logSet(3).logSet(4)
        val diff = state.deviationFrom(push)!!
        assertEquals(listOf("Face pull"), diff.added)
        assertTrue(diff.removed.isEmpty())
    }

    @Test
    fun `a superset stays one when the plan is updated`() {
        val performed = start().pairExercises(1, 2).logSet(1).logSet(2).logSet(3).performedSession(push)
        assertEquals(listOf(true, false, false), performed.exercises.map { it.alternateWithNext })
    }

    @Test
    fun `leaving before the last exercises is not a change of plan`() {
        assertNull(start().logSet(1).deviationFrom(push))
        assertEquals(push.exercises.map { it.name }, start().logSet(1).performedSession(push).exercises.map { it.name })
    }

    @Test
    fun `an explicitly skipped exercise shows as removed`() {
        val diff = start().logSet(1).logSet(2).finishExercise(3).deviationFrom(push)!!
        assertEquals(listOf("Dips"), diff.removed)
        assertTrue(diff.added.isEmpty())
    }

    @Test
    fun `a swapped exercise reads as a rename`() {
        val state = start().swapExercise(1, "Machine press").logSet(1).logSet(2).logSet(3)
        val diff = state.deviationFrom(push)!!
        assertEquals(listOf("Machine press"), diff.added)
        assertEquals(listOf("Bench press"), diff.removed)
    }

    @Test
    fun `same exercises in another order reads as reordered`() {
        val diff = start().logSet(2).logSet(1).logSet(3).deviationFrom(push)!!
        assertTrue(diff.reordered)
        assertTrue(diff.added.isEmpty() && diff.removed.isEmpty())
    }

    @Test
    fun `the performed session keeps the lifted exercises in order`() {
        val performed = start().logSet(2).logSet(1).performedSession(push)
        assertEquals("Push", performed.name)
        // Lifted ones in the order they were done; the untouched one keeps its place after them.
        assertEquals(listOf("Incline press", "Bench press", "Dips"), performed.exercises.map { it.name })
    }

    @Test
    fun `the performed session writes as many sets as the run targeted`() {
        val performed = start().addSet(1).logSet(1).performedSession(push)
        assertEquals(5, performed.exercises.first().sets.size)
        assertEquals(RepTarget(12), performed.exercises.first().sets.last().reps)
    }

    @Test
    fun `a kept exercise inherits the plan rest while a swapped one keeps its own`() {
        val performed = start().swapExercise(1, "Machine press").logSet(1).logSet(2).performedSession(push)
        assertNull(performed.exercises[1].restSeconds) // Incline press keeps inheriting the default
        assertEquals(120, performed.exercises[0].restSeconds)
        assertEquals("Machine press", performed.exercises[0].name)
        assertNull(performed.exercises[0].loadStepKg)
    }

    @Test
    fun `a free session becomes the plan of what was added`() {
        val free = startWorkout(null, SessionPlan("Free", emptyList()), defaultRestSeconds = 90, nowMs = 0)
        assertNull(free.currentId)
        val state = free.addExercise("Squat", sets = 3, reps = RepTarget(8), restSeconds = 120).let { it.completeSet(1) }
        val plan = state.performedSession(SessionPlan("Leg day", emptyList()))
        assertEquals(listOf("Squat"), plan.exercises.map { it.name })
        assertEquals(3, plan.exercises.single().sets.size)
        assertEquals(120, plan.exercises.single().restSeconds)
    }
}
