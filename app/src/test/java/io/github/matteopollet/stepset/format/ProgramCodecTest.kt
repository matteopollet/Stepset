package io.github.matteopollet.stepset.format

import io.github.matteopollet.stepset.domain.RepTarget
import io.github.matteopollet.stepset.domain.SetType
import io.github.matteopollet.stepset.domain.WeightUnit
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProgramCodecTest {

    private fun decodeOk(text: String) =
        (ProgramCodec.decode(text) as? DecodeResult.Success)?.program
            ?: error("Expected success, got ${ProgramCodec.decode(text)}")

    @Test
    fun `decodes count form with shared parameters`() {
        val program = decodeOk(
            """
            {"name": "PPL", "sessions": [{"name": "Push", "exercises": [
              {"name": "Bench press", "sets": 4, "reps": 12, "load": 80, "rir": 2, "rest": 120}
            ]}]}
            """,
        )
        val bench = program.sessions.single().exercises.single()
        assertEquals(4, bench.sets.size)
        assertEquals(RepTarget(12), bench.sets[2].reps)
        assertEquals(80.0, bench.sets[0].loadKg!!, 0.0)
        assertEquals(2, bench.sets[3].rir)
        assertEquals(120, bench.restSeconds)
    }

    @Test
    fun `decodes explicit set list and inherits exercise defaults`() {
        val program = decodeOk(
            """
            {"name": "P", "sessions": [{"name": "Legs", "exercises": [
              {"name": "Squat", "reps": "5", "load": 100, "sets": [
                {"type": "warmup", "load": 60},
                {},
                {"reps": "AMRAP"}
              ]}
            ]}]}
            """,
        )
        val sets = program.sessions.single().exercises.single().sets
        assertEquals(SetType.Warmup, sets[0].type)
        assertEquals(60.0, sets[0].loadKg!!, 0.0)
        assertEquals(RepTarget(5), sets[1].reps)
        assertEquals(100.0, sets[1].loadKg!!, 0.0)
        assertTrue(sets[2].reps!!.amrap)
    }

    @Test
    fun `tolerates markdown fences, prose, comments and trailing commas`() {
        val program = decodeOk(
            """
            Here is your program:
            ```json
            {
              // generated
              "name": "Upper",
              "sessions": [{"name": "A", "exercises": [{"name": "Row", "sets": "3", "reps": "8-10",},],},],
            }
            ```
            Good luck!
            """,
        )
        assertEquals(RepTarget(8, 10), program.sessions[0].exercises[0].sets[0].reps)
        assertEquals(3, program.sessions[0].exercises[0].sets.size)
    }

    @Test
    fun `converts pounds to kilograms`() {
        val program = decodeOk(
            """{"name": "P", "unit": "lbs", "sessions": [{"name": "A", "exercises": [{"name": "Curl", "sets": 1, "load": 100}]}]}""",
        )
        assertEquals(45.359237, program.sessions[0].exercises[0].sets[0].loadKg!!, 1e-9)
    }

    @Test
    fun `parses rep notations`() {
        assertEquals(RepTarget(10), ProgramCodec.parseReps(JsonPrimitive(10)))
        assertEquals(RepTarget(8, 12), ProgramCodec.parseReps(JsonPrimitive("8–12")))
        assertEquals(RepTarget(6, 8), ProgramCodec.parseReps(JsonPrimitive("6 à 8")))
        assertEquals(RepTarget.amrap(), ProgramCodec.parseReps(JsonPrimitive("max")))
        assertEquals(RepTarget.amrap(15), ProgramCodec.parseReps(JsonPrimitive("15+")))
        assertNull(ProgramCodec.parseReps(null))
    }

    @Test
    fun `parses rest notations`() {
        assertEquals(90, ProgramCodec.parseRest(JsonPrimitive(90)))
        assertEquals(90, ProgramCodec.parseRest(JsonPrimitive("90s")))
        assertEquals(120, ProgramCodec.parseRest(JsonPrimitive("2 min")))
        assertEquals(90, ProgramCodec.parseRest(JsonPrimitive("1:30")))
        assertEquals(150, ProgramCodec.parseRest(JsonPrimitive("2min30")))
        assertNull(ProgramCodec.parseRest(JsonPrimitive("soon")))
    }

    @Test
    fun `decodes instructions as string or list`() {
        val program = decodeOk(
            """
            {"name": "P", "sessions": [{"name": "A", "exercises": [
              {"name": "Squat", "sets": 1, "instructions": "Brace\nHips back"},
              {"name": "Row", "sets": 1, "instructions": ["Flat back", "Pull to ribs"]},
              {"name": "Curl", "sets": 1, "instructions": "  "},
              {"name": "Dip", "sets": 1}
            ]}]}
            """,
        )
        val exercises = program.sessions.single().exercises
        assertEquals("Brace\nHips back", exercises[0].instructions)
        assertEquals("Flat back\nPull to ribs", exercises[1].instructions)
        assertNull(exercises[2].instructions)
        assertNull(exercises[3].instructions)
    }

    @Test
    fun `decodes loadStep in the document unit`() {
        val program = decodeOk(
            """
            {"name": "P", "sessions": [{"name": "A", "exercises": [
              {"name": "Raise", "sets": 1, "loadStep": 1.25},
              {"name": "Squat", "sets": 1},
              {"name": "Pull-up", "sets": 1, "loadStep": 0}
            ]}]}
            """,
        )
        val exercises = program.sessions.single().exercises
        assertEquals(1.25, exercises[0].loadStepKg!!, 0.0)
        assertNull(exercises[1].loadStepKg)
        assertEquals(0.0, exercises[2].loadStepKg!!, 0.0)
    }

    @Test
    fun `converts loadStep from pounds`() {
        val program = decodeOk(
            """{"name": "P", "unit": "lb", "sessions": [{"name": "A", "exercises": [{"name": "Raise", "sets": 1, "loadStep": 2}]}]}""",
        )
        assertEquals(WeightUnit.Lb.toKg(2.0), program.sessions[0].exercises[0].loadStepKg!!, 1e-9)
    }

    @Test
    fun `decodes repCap as number or string`() {
        val program = decodeOk(
            """
            {"name": "P", "sessions": [{"name": "A", "exercises": [
              {"name": "Raise", "sets": 1, "repCap": 18},
              {"name": "Curl", "sets": 1, "repCap": "15"},
              {"name": "Squat", "sets": 1}
            ]}]}
            """,
        )
        val exercises = program.sessions.single().exercises
        assertEquals(18, exercises[0].repCap)
        assertEquals(15, exercises[1].repCap)
        assertNull(exercises[2].repCap)
    }

    @Test
    fun `reports errors`() {
        assertEquals(DecodeResult.Failure(DecodeError.NotJson), ProgramCodec.decode("4x12 bench press"))
        assertEquals(
            DecodeResult.Failure(DecodeError.UnsupportedVersion(2)),
            ProgramCodec.decode("""{"version": 2, "name": "P", "sessions": []}"""),
        )
        assertEquals(
            DecodeResult.Failure(DecodeError.Empty),
            ProgramCodec.decode("""{"name": "P", "sessions": [{"name": "A", "exercises": []}]}"""),
        )
        assertTrue(ProgramCodec.decode("""{"sessions": []}""") is DecodeResult.Failure)
    }

    @Test
    fun `round-trips through the canonical form`() {
        val original = decodeOk(
            """
            {"name": "PPL", "sessions": [
              {"name": "Push", "exercises": [
                {"name": "Bench", "sets": 4, "reps": "8-10", "load": 80, "rir": 2, "rest": "2min", "notes": "Pause", "instructions": ["Tuck blades", "Bar to chest"], "loadStep": 1.25, "repCap": 12, "alternateWithNext": true},
                {"name": "Dips", "sets": [{"reps": 12}, {"reps": "10+", "type": "drop"}]}
              ]},
              {"name": "Pull", "exercises": [{"name": "Row", "sets": 3, "reps": 10, "load": 60}]}
            ]}
            """,
        )
        for (unit in WeightUnit.entries) {
            val reencoded = decodeOk(ProgramCodec.encode(original, unit))
            assertEquals(original.sessions.map { it.name }, reencoded.sessions.map { it.name })
            original.sessions.flatMap { it.exercises }.zip(reencoded.sessions.flatMap { it.exercises })
                .forEach { (a, b) ->
                    assertEquals(
                        a.copy(sets = emptyList(), loadStepKg = null),
                        b.copy(sets = emptyList(), loadStepKg = null),
                    )
                    assertEquals(a.loadStepKg ?: 0.0, b.loadStepKg ?: 0.0, 0.01)
                    assertEquals(a.sets.map { it.copy(loadKg = null) }, b.sets.map { it.copy(loadKg = null) })
                    a.sets.zip(b.sets).forEach { (x, y) ->
                        assertEquals(x.loadKg ?: 0.0, y.loadKg ?: 0.0, 0.01)
                    }
                }
        }
    }
}
