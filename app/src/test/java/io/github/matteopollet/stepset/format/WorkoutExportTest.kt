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
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
                instructions = "Brace, touch chest, press",
                loadStepKg = 2.5,
                repCap = 12,
            ),
            ExercisePlan("Dips", List(3) { SetPlan(RepTarget.amrap()) }),
        ),
    )

    private fun export(state: io.github.matteopollet.stepset.domain.WorkoutState, unit: WeightUnit): JsonObject =
        Json.parseToJsonElement(WorkoutExport.exportJson(state, unit)).jsonObject

    @Test
    fun `exports the plan and what was done in the shared format`() {
        var state = startWorkout("PPL", push, defaultRestSeconds = 90, nowMs = 0)
        repeat(4) { state = state.completeSet(1_000L * (it + 1)) }
        val last = state.exercise(1)!!.logged.last()
        state = state.editSet(1, last.id, reps = 9)
        state = state.finish(60L * 60 * 1000)

        val doc = export(state, WeightUnit.Kg)
        assertEquals("stepset.workout", doc["format"]!!.jsonPrimitive.content)
        assertEquals(1, doc["version"]!!.jsonPrimitive.int)
        assertEquals("Push", doc["name"]!!.jsonPrimitive.content)
        assertEquals("PPL", doc["program"]!!.jsonPrimitive.content)
        assertEquals("kg", doc["unit"]!!.jsonPrimitive.content)
        assertEquals(3600, doc["duration"]!!.jsonPrimitive.int)
        assertEquals(2320.0, doc["volume"]!!.jsonPrimitive.content.toDouble(), 0.0)

        val bench = doc["exercises"]!!.jsonArray[0].jsonObject
        assertEquals("Bench press", bench["name"]!!.jsonPrimitive.content)
        assertEquals(150, bench["rest"]!!.jsonPrimitive.int)
        assertEquals("Feet flat", bench["notes"]!!.jsonPrimitive.content)
        assertEquals("Brace, touch chest, press", bench["instructions"]!!.jsonPrimitive.content)
        assertEquals(2.5, bench["loadStep"]!!.jsonPrimitive.content.toDouble(), 0.0)
        assertEquals(12, bench["repCap"]!!.jsonPrimitive.int)
        // Planned sets use the program format's shape.
        val planned = bench["planned"]!!.jsonArray
        assertEquals(4, planned.size)
        assertEquals("warmup", planned[0].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals("8-10", planned[1].jsonObject["reps"]!!.jsonPrimitive.content)
        // Performed sets record the actual reps and the completion time.
        val performed = bench["performed"]!!.jsonArray
        assertEquals(4, performed.size)
        assertEquals(10, performed[0].jsonObject["reps"]!!.jsonPrimitive.int)
        assertEquals(9, performed[3].jsonObject["reps"]!!.jsonPrimitive.int)
        assertEquals("warmup", performed[0].jsonObject["type"]!!.jsonPrimitive.content)
        assertEquals(2, performed[3].jsonObject["rir"]!!.jsonPrimitive.int)
        assertTrue(performed[3].jsonObject["at"]!!.jsonPrimitive.content.contains("T"))

        val dips = doc["exercises"]!!.jsonArray[1].jsonObject
        assertEquals(true, dips["skipped"]!!.jsonPrimitive.boolean)
        assertTrue(dips["performed"]!!.jsonArray.isEmpty())
    }

    @Test
    fun `marks swapped exercises and converts loads to the display unit`() {
        var state = startWorkout(null, push, defaultRestSeconds = 90, nowMs = 0)
        repeat(4) { state = state.completeSet(1_000L * (it + 1)) }
        state = state.swapExercise(2, "Triceps pushdown").updateDraft(reps = 10)
        repeat(2) { state = state.completeSet(10_000L * (it + 1)) }
        state = state.finish(20_000)

        val doc = export(state, WeightUnit.Lb)
        assertEquals("lb", doc["unit"]!!.jsonPrimitive.content)

        val bench = doc["exercises"]!!.jsonArray[0].jsonObject
        assertEquals(176.37, bench["performed"]!!.jsonArray[3].jsonObject["load"]!!.jsonPrimitive.content.toDouble(), 0.01)

        val pushdown = doc["exercises"]!!.jsonArray[1].jsonObject
        assertEquals("Triceps pushdown", pushdown["name"]!!.jsonPrimitive.content)
        assertEquals("Dips", pushdown["replaced"]!!.jsonPrimitive.content)
        // Bodyweight sets omit "load", like the program format.
        assertNull(pushdown["performed"]!!.jsonArray[0].jsonObject["load"])
        assertEquals(2, pushdown["performed"]!!.jsonArray.size)
    }

    @Test
    fun `history wraps full workout documents newest first`() {
        var first = startWorkout("PPL", push, defaultRestSeconds = 90, nowMs = 0)
        first = first.completeSet(1_000)
        first = first.finish(2_000)
        var second = startWorkout("PPL", push, defaultRestSeconds = 90, nowMs = 10_000)
        second = second.completeSet(11_000)
        second = second.finish(12_000)

        val doc = Json.parseToJsonElement(
            WorkoutExport.exportHistoryJson(listOf(second, first), WeightUnit.Kg),
        ).jsonObject
        assertEquals("stepset.history", doc["format"]!!.jsonPrimitive.content)
        assertEquals(1, doc["version"]!!.jsonPrimitive.int)
        assertEquals("kg", doc["unit"]!!.jsonPrimitive.content)

        val workouts = doc["workouts"]!!.jsonArray
        assertEquals(2, workouts.size)
        // Each entry stays a standalone stepset.workout document.
        val latest = workouts[0].jsonObject
        assertEquals("stepset.workout", latest["format"]!!.jsonPrimitive.content)
        assertEquals(1, latest["version"]!!.jsonPrimitive.int)
        assertEquals(2, latest["duration"]!!.jsonPrimitive.int)
        assertEquals(1, latest["exercises"]!!.jsonArray[0].jsonObject["performed"]!!.jsonArray.size)
    }
}
