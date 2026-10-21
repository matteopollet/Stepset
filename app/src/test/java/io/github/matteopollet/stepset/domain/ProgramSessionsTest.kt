package io.github.matteopollet.stepset.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ProgramSessionsTest {

    private val sessions = listOf(
        SessionPlan("Push", listOf(ExercisePlan("Bench press", List(4) { SetPlan(RepTarget(12)) }))),
        SessionPlan("Pull", listOf(ExercisePlan("Row", List(3) { SetPlan(RepTarget(10)) }))),
    )

    @Test
    fun `a new session gets a free name and no exercises`() {
        val added = sessions.withAddedSession(" Legs ")
        assertEquals("Legs", added.last().name)
        assertEquals(3, added.size)
    }

    @Test
    fun `a name already taken gets a suffix`() {
        assertEquals("Push (2)", sessions.withAddedSession("Push").last().name)
        assertEquals("Push (2)", sessions.withCopiedSession(0)[1].name)
        assertEquals("Push (3)", sessions.withAddedSession("Push (2)").withCopiedSession(0)[1].name)
    }

    @Test
    fun `renaming keeps every other session untouched`() {
        val renamed = sessions.withRenamedSession(1, "Upper")
        assertEquals(listOf("Push", "Upper"), renamed.map { it.name })
        assertEquals(listOf("Push", "Push (2)"), sessions.withRenamedSession(1, "Push").map { it.name })
    }

    @Test
    fun `duplicating inserts the copy right after the source`() {
        val copied = sessions.withCopiedSession(0)
        assertEquals(listOf("Push", "Push (2)", "Pull"), copied.map { it.name })
        assertEquals(sessions[0].exercises, copied[1].exercises)
    }

    @Test
    fun `deleting removes exactly one session`() {
        assertEquals(listOf("Pull"), sessions.withoutSession(0).map { it.name })
        assertEquals(sessions, sessions.withoutSession(5))
    }

    private val ppl = listOf(
        SessionPlan("Push", listOf(ExercisePlan("Bench", List(1) { SetPlan() }))),
        SessionPlan("Pull", listOf(ExercisePlan("Row", List(1) { SetPlan() }))),
        SessionPlan("Legs", listOf(ExercisePlan("Squat", List(1) { SetPlan() }))),
    )

    @Test
    fun `the session after the last one done is suggested`() {
        assertEquals(0, nextSessionIndex(ppl, listOf("Legs", "Pull")))
        assertEquals(2, nextSessionIndex(ppl, listOf("Pull", "Push")))
        assertEquals(0, nextSessionIndex(ppl, listOf("Legs", "Pull", "Legs")))
    }

    @Test
    fun `with no match the first session is suggested`() {
        assertEquals(0, nextSessionIndex(ppl, emptyList()))
        assertEquals(0, nextSessionIndex(ppl, listOf("Cardio")))
    }

    @Test
    fun `empty sessions are skipped in the rotation`() {
        val withEmpty = ppl.toMutableList().apply { add(1, SessionPlan("Optional", emptyList())) }
        assertEquals(2, nextSessionIndex(withEmpty, listOf("Push")))
        assertEquals(0, nextSessionIndex(withEmpty, listOf("Legs")))
        assertEquals(null, nextSessionIndex(listOf(SessionPlan("Empty", emptyList())), emptyList()))
    }

    @Test
    fun `the routine is the pinned program, else the last trained, else the only one`() {
        val programs = mapOf(1L to "PPL", 2L to "Full body")
        fun r(id: Long?, name: String? = null) = RecentProgram(id, name)
        assertEquals(2L, pickRoutine(pinned = 2, programs = programs, recent = listOf(r(1))))
        assertEquals(1L, pickRoutine(pinned = null, programs = programs, recent = listOf(r(null), r(1), r(2))))
        assertEquals(1L, pickRoutine(pinned = 9, programs = programs, recent = listOf(r(1))))
        assertEquals(3L, pickRoutine(pinned = null, programs = mapOf(3L to "Solo"), recent = emptyList()))
        assertEquals(null, pickRoutine(pinned = null, programs = programs, recent = listOf(r(7))))
        // A restored workout knows only the program's name.
        assertEquals(2L, pickRoutine(pinned = null, programs = programs, recent = listOf(r(null, "full body "))))
    }
}
