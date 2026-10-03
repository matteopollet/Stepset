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
}
