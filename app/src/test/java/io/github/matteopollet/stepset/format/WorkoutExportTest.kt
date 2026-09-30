package io.github.matteopollet.stepset.format

import io.github.matteopollet.stepset.domain.ExercisePlan
import io.github.matteopollet.stepset.domain.RepTarget
import io.github.matteopollet.stepset.domain.SessionPlan
import io.github.matteopollet.stepset.domain.SetPlan
import io.github.matteopollet.stepset.domain.SetType
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.completeSet
import io.github.matteopollet.stepset.domain.editSet
import io.github.matteopollet.stepset.domain.finish
import io.github.matteopollet.stepset.domain.startWorkout
import io.github.matteopollet.stepset.domain.swapExercise
import io.github.matteopollet.stepset.domain.updateDraft
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutExportTest {

    private val push = SessionPlan(
        name = "Push",
        exercises = listOf(
            ExercisePlan(
                "Bench press",
                listOf(SetPlan(RepTarget(10), 40.0, type = SetType.Warmup)) +
                    List(3) { SetPlan(RepTarget(8, 10), 80.0, rir = 2) },
                restSeconds = 150,
                notes = "Feet flat",
            ),
            ExercisePlan("Dips", List(3) { SetPlan(RepTarget.amrap()) }),
        ),
    )

    @Test
    fun `shares the plan against what was done`() {
        var state = startWorkout("PPL", push, defaultRestSeconds = 90, nowMs = 0)
        repeat(4) { state = state.completeSet(1_000L * (it + 1)) }
        val last = state.exercise(1)!!.logged.last()
        state = state.editSet(1, last.id, reps = 9)
        state = state.finish(60L * 60 * 1000)

        val text = WorkoutExport.shareText(state, WeightUnit.Kg)
        val lines = text.lines()

        assertTrue(lines[0].startsWith("Push · PPL"))
        assertTrue(lines[1].contains("1 h 00"))
        assertTrue(lines[1].contains("4 sets"))
        assertTrue(text.contains("Bench press — planned: 3 × 8–10 · 80 kg · RIR 2 (+1 warm-up) — rest: 150 s"))
        assertTrue(text.contains("1. 40 kg × 10 · warm-up"))
        assertTrue(text.contains("4. 80 kg × 9 · RIR 2"))
        assertTrue(text.contains("notes: Feet flat"))
        assertTrue(text.contains("Skipped: Dips"))
    }

    @Test
    fun `marks swapped exercises and bodyweight sets`() {
        var state = startWorkout(null, push, defaultRestSeconds = 90, nowMs = 0)
        repeat(4) { state = state.completeSet(1_000L * (it + 1)) }
        state = state.swapExercise(2, "Triceps pushdown").updateDraft(reps = 10)
        repeat(2) { state = state.completeSet(10_000L * (it + 1)) }
        state = state.finish(20_000)

        val text = WorkoutExport.shareText(state, WeightUnit.Lb)
        assertTrue(text.contains("4. 176.4 lb × 10"))
        assertTrue(text.contains("Triceps pushdown (was: Dips)"))
        assertTrue(text.contains("BW × 10"))
        assertFalse(text.contains("Skipped"))
    }
}
