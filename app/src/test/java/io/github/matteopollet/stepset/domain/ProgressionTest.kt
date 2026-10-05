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
    fun `the first set topping the range bumps even when later sets dropped inside it`() {
        val s = suggestNext(range, last(12, 11, 10), WeightUnit.Kg)!!
        assertEquals(10, s.reps)
        assertEquals(82.5, s.loadKg!!, 0.001)
    }

    @Test
    fun `a first set past the cap bumps without a perfect session`() {
        val s = suggestNext(range, last(13, 10, 10), WeightUnit.Kg)!!
        assertEquals(10, s.reps)
        assertEquals(82.5, s.loadKg!!, 0.001)
    }

    @Test
    fun `a set under the range floor blocks the bump`() {
        val s = suggestNext(range, last(12, 8), WeightUnit.Kg)!!
        assertEquals(12, s.reps)
        assertEquals(80.0, s.loadKg!!, 0.0)
    }

    @Test
    fun `below the range floor the load steps down and restarts at the bottom`() {
        val s = suggestNext(range, last(8, 8, 8), WeightUnit.Kg)!!
        assertEquals(10, s.reps)
        assertEquals(77.5, s.loadKg!!, 0.001)
    }

    @Test
    fun `the step-down uses the exercise's own step`() {
        val s = suggestNext(range, last(8, 8), WeightUnit.Kg, loadStepKg = 5.0)!!
        assertEquals(10, s.reps)
        assertEquals(75.0, s.loadKg!!, 0.001)
    }

    @Test
    fun `under a fixed target the load steps down too`() {
        val s = suggestNext(RepTarget(10), last(8, 8), WeightUnit.Kg)!!
        assertEquals(10, s.reps)
        assertEquals(77.5, s.loadKg!!, 0.001)
    }

    @Test
    fun `bodyweight under the floor keeps pushing reps instead`() {
        val s = suggestNext(range, last(8, 8, kg = null), WeightUnit.Kg)!!
        assertEquals(9, s.reps)
        assertNull(s.loadKg)
    }

    @Test
    fun `a zero step cannot step down`() {
        val s = suggestNext(range, last(8, 8), WeightUnit.Kg, loadStepKg = 0.0)!!
        assertEquals(9, s.reps)
        assertEquals(80.0, s.loadKg!!, 0.0)
    }

    @Test
    fun `the step-down never goes below zero`() {
        val s = suggestNext(range, last(8, 8, kg = 2.0), WeightUnit.Kg)!!
        assertEquals(10, s.reps)
        assertEquals(0.0, s.loadKg!!, 0.0)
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
    fun `a custom step raises the load by exactly that much`() {
        val s = suggestNext(range, last(12, 12, 12), WeightUnit.Kg, loadStepKg = 1.25)!!
        assertEquals(10, s.reps)
        assertEquals(81.25, s.loadKg!!, 0.001)
    }

    @Test
    fun `a custom step is applied in pounds too`() {
        // A 2 lb step: 176.4 lb -> 178.4 lb, stored in kg.
        val s = suggestNext(range, last(12, 12), WeightUnit.Lb, loadStepKg = WeightUnit.Lb.toKg(2.0))!!
        assertEquals(178.4, WeightUnit.Lb.fromKg(s.loadKg!!), 0.1)
    }

    @Test
    fun `a zero step keeps progressing through reps`() {
        val s = suggestNext(range, last(12, 12, 12), WeightUnit.Kg, loadStepKg = 0.0)!!
        assertEquals(13, s.reps)
        assertEquals(80.0, s.loadKg!!, 0.0)
    }

    @Test
    fun `a rep cap higher than the range keeps pushing reps`() {
        val s = suggestNext(range, last(12, 12), WeightUnit.Kg, repCap = 15)!!
        assertEquals(13, s.reps)
        assertEquals(80.0, s.loadKg!!, 0.0)
    }

    @Test
    fun `reaching the rep cap bumps the load and restarts at the bottom`() {
        val s = suggestNext(range, last(15, 15), WeightUnit.Kg, repCap = 15)!!
        assertEquals(10, s.reps)
        assertEquals(82.5, s.loadKg!!, 0.001)
    }

    @Test
    fun `a rep cap turns a fixed target into a climb`() {
        val s = suggestNext(RepTarget(10), last(10, 10), WeightUnit.Kg, repCap = 12)!!
        assertEquals(11, s.reps)
        assertEquals(80.0, s.loadKg!!, 0.0)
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
