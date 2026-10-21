package io.github.matteopollet.stepset.data

import io.github.matteopollet.stepset.data.db.DatedSet
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionBestsTest {

    private fun set(at: Long, load: Double?, reps: Int) = DatedSet("bench", "Bench", reps, load, at)

    @Test
    fun `the best of a session is one real set, heaviest first`() {
        val bests = sessionBests(listOf(set(1, 80.0, 10), set(1, 75.0, 12), set(2, 80.0, 11)))
        assertEquals(listOf(80.0 to 10, 80.0 to 11), bests.map { it.loadKg to it.reps })
    }
}
