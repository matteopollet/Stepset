package io.github.matteopollet.stepset.format

import io.github.matteopollet.stepset.domain.ExercisePlan
import io.github.matteopollet.stepset.domain.ExerciseStatus
import io.github.matteopollet.stepset.domain.RepTarget
import io.github.matteopollet.stepset.domain.SessionPlan
import io.github.matteopollet.stepset.domain.SetPlan
import io.github.matteopollet.stepset.domain.SetType
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.completeSet
import io.github.matteopollet.stepset.domain.finish
import io.github.matteopollet.stepset.domain.setMachine
import io.github.matteopollet.stepset.domain.startWorkout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutImportTest {

    private val push = SessionPlan(
        name = "Push",
        exercises = listOf(
            ExercisePlan(
                "Bench press",
                listOf(SetPlan(RepTarget(10), 40.0, type = SetType.Warmup)) +
                    List(3) { SetPlan(RepTarget(8, 10), 80.0, rir = 2) },
                restSeconds = 150,
                loadStepKg = 2.5,
                repCap = 12,
            ),
            ExercisePlan("Dips", List(3) { SetPlan(RepTarget.amrap()) }),
        ),
    )

    @Test
    fun `decodes a standalone workout document`() {
        var state = startWorkout("PPL", push, defaultRestSeconds = 90, nowMs = 1_000_000)
        repeat(4) { state = state.completeSet(1_000_000 + 1_000L * (it + 1)) }
        state = state.finish(1_000_000 + 60_000)
        val json = WorkoutExport.exportJson(state, WeightUnit.Kg)

        val result = WorkoutImport.decode(json)
        assertTrue(result is HistoryResult.Success)
        val workouts = (result as HistoryResult.Success).workouts
        assertEquals(1, workouts.size)

        val decoded = workouts[0]
        assertEquals("Push", decoded.sessionName)
        assertEquals("PPL", decoded.programName)
        assertEquals(1_000_000L, decoded.startedAtMs)
        assertEquals(1_060_000L, decoded.finishedAtMs)

        val bench = decoded.exercises[0]
        assertEquals("Bench press", bench.name)
        assertEquals(4, bench.logged.size)
        assertEquals(SetType.Warmup, bench.logged[0].type)
        assertEquals(80.0, bench.logged[1].loadKg!!, 0.001)
        assertEquals(2, bench.logged[1].rir)
        assertEquals(RepTarget(8, 10), bench.planned[1].reps)
        assertEquals(2.5, bench.loadStepKg!!, 0.001)
        assertEquals(12, bench.repCap)
        assertEquals(ExerciseStatus.Done, bench.status)

        val dips = decoded.exercises[1]
        assertEquals(ExerciseStatus.Skipped, dips.status)
        assertTrue(dips.logged.isEmpty())
    }

    @Test
    fun `decodes a history document with several workouts`() {
        val json = """
            {"format":"stepset.history","version":1,"unit":"kg","workouts":[
              {"format":"stepset.workout","name":"Pull","started":"2026-09-28T21:04:36+02:00",
               "exercises":[{"name":"Lat pulldown","performed":[{"reps":10,"load":55.0},{"reps":9,"load":55.0}]}]},
              {"format":"stepset.workout","name":"Empty","started":"2026-09-27T10:00:00+02:00",
               "exercises":[{"name":"Fly","skipped":true,"performed":[]}]}
            ]}
        """.trimIndent()

        val result = WorkoutImport.decode(json) as HistoryResult.Success
        // Workouts with no performed sets are dropped.
        assertEquals(1, result.workouts.size)
        assertEquals("Pull", result.workouts[0].sessionName)
        assertEquals(2, result.workouts[0].exercises[0].logged.size)
    }

    @Test
    fun `converts loads to kilograms when the document is in pounds`() {
        val json = """
            {"format":"stepset.workout","name":"Push","unit":"lb",
             "started":"2026-09-28T21:04:36+02:00",
             "exercises":[{"name":"Bench press","performed":[{"reps":8,"load":100.0}]}]}
        """.trimIndent()

        val result = WorkoutImport.decode(json) as HistoryResult.Success
        assertEquals(45.3592, result.workouts[0].exercises[0].logged[0].loadKg!!, 0.0001)
    }

    @Test
    fun `falls back to the workout start when a set has no timestamp`() {
        val json = """
            {"format":"stepset.workout","name":"Push","started":"2026-09-28T21:04:36+02:00",
             "exercises":[{"name":"Bench press","performed":[{"reps":8,"load":80.0}]}]}
        """.trimIndent()

        val result = WorkoutImport.decode(json) as HistoryResult.Success
        val state = result.workouts[0]
        assertEquals(state.startedAtMs, state.exercises[0].logged[0].completedAtMs)
    }

    @Test
    fun `rejects input that is not a workout document`() {
        assertTrue(WorkoutImport.decode("not json") is HistoryResult.Failure)
        assertTrue(WorkoutImport.decode("""{"format":"stepset.program","version":1}""") is HistoryResult.Failure)
        assertTrue(
            WorkoutImport.decode(
                """{"format":"stepset.history","version":1,"unit":"kg","workouts":[{"name":"x","exercises":[]}]}""",
            ) is HistoryResult.Failure,
        )
    }

    @Test
    fun `a machine survives the export round trip`() {
        var state = startWorkout("PPL", push, defaultRestSeconds = 90, nowMs = 1_000_000).setMachine(1, "Gerland")
        state = state.completeSet(1_001_000).finish(1_060_000)
        val bench = (WorkoutImport.decode(WorkoutExport.exportJson(state, WeightUnit.Kg)) as HistoryResult.Success).workouts[0].exercises[0]
        assertEquals("Bench press", bench.name)
        assertEquals("Gerland", bench.machine)
    }
}
