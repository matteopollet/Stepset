package io.github.matteopollet.stepset.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ProgressionTest {

    private val range = RepTarget(10, 12)
    private fun last(vararg reps: Int, kg: Double? = 80.0) = reps.map { PastSet(it, kg) }

    @Test
    fun `adds a rep inside the range when the top was not reached`() {
        val s = suggestNext(range, last(10, 11, 11), WeightUnit.Kg)!!
        assertEquals(11, s.reps)
        assertEquals(80.0, s.loadKg!!, 0.0)
    }

    @Test
    fun `raises the load and restarts at the bottom once every set topped the range`() {
        val s = suggestNext(range, last(12, 12, 12), WeightUnit.Kg)!!
        assertEquals(10, s.reps)
        assertEquals(82.5, s.loadKg!!, 0.001)
    }

    @Test
    fun `fixed target raises the load and keeps the rep count`() {
        val s = suggestNext(RepTarget(10), last(10, 10), WeightUnit.Kg)!!
        assertEquals(10, s.reps)
        assertEquals(82.5, s.loadKg!!, 0.001)
    }

    @Test
    fun `pounds bump by five`() {
        val s = suggestNext(range, last(12, 12), WeightUnit.Lb)!!
        // 176.4 lb + 5 lb -> 181 lb, stored back in kg.
        assertEquals(181.0, WeightUnit.Lb.fromKg(s.loadKg!!), 0.5)
    }

    @Test
    fun `amrap and missing targets just ask for one more rep`() {
        assertEquals(13, suggestNext(RepTarget.amrap(), last(12, 11), WeightUnit.Kg)!!.reps)
        assertEquals(13, suggestNext(null, last(12), WeightUnit.Kg)!!.reps)
    }

    @Test
    fun `bodyweight keeps pushing reps past the range`() {
        val s = suggestNext(range, last(12, 12, kg = null), WeightUnit.Kg)!!
        assertEquals(13, s.reps)
        assertNull(s.loadKg)
    }

    @Test
    fun `no history means no suggestion`() {
        assertNull(suggestNext(range, emptyList(), WeightUnit.Kg))
    }
}
