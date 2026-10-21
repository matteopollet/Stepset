package io.github.matteopollet.stepset.format

import io.github.matteopollet.stepset.domain.ExercisePlan
import io.github.matteopollet.stepset.domain.Program
import io.github.matteopollet.stepset.domain.RepTarget
import io.github.matteopollet.stepset.domain.SessionPlan
import io.github.matteopollet.stepset.domain.SetPlan
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.completeSet
import io.github.matteopollet.stepset.domain.finish
import io.github.matteopollet.stepset.domain.startWorkout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupTest {

    private val push = SessionPlan("Push", listOf(ExercisePlan("Bench press", List(3) { SetPlan(RepTarget(8, 10), loadKg = 80.0) })))
    private val program = Program("PPL", listOf(push))

    @Test
    fun `a backup gives back its programs and workouts`() {
        val workout = startWorkout("PPL", push, defaultRestSeconds = 90, nowMs = 1_000).completeSet(2_000).finish(3_000)
        val restored = Backup.decode(Backup.encode(listOf(program), listOf(workout), WeightUnit.Kg))!!
        assertEquals(listOf("PPL"), restored.programs.map { it.name })
        assertEquals(80.0, restored.programs.single().sessions.single().exercises.single().sets.first().loadKg!!, 0.0)
        assertEquals(1, restored.workouts.size)
        assertEquals(1, restored.workouts.single().loggedSets.size)
    }

    @Test
    fun `an empty history still restores the programs`() {
        val restored = Backup.decode(Backup.encode(listOf(program), emptyList(), WeightUnit.Kg))!!
        assertEquals(1, restored.programs.size)
        assertEquals(0, restored.workouts.size)
    }

    @Test
    fun `anything else is not a backup`() {
        assertNull(Backup.decode("not json"))
        assertNull(Backup.decode(ProgramCodec.encode(program)))
    }
}
