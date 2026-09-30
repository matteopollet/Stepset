package io.github.matteopollet.stepset.domain

import kotlin.math.roundToInt

/** One working set of a previous performance of the same exercise. */
data class PastSet(val reps: Int, val loadKg: Double?)

/** The target to aim for next: a rep count and optionally a load, in kg. */
data class Progression(val reps: Int, val loadKg: Double?)

/**
 * Double progression for hypertrophy: climb reps inside the plan's rep range; once every
 * working set has reached the top, raise the load by the smallest plate step and restart
 * at the bottom. `lastSets` holds the previous workout's working sets — warm-ups excluded.
 */
fun suggestNext(target: RepTarget?, lastSets: List<PastSet>, unit: WeightUnit): Progression? {
    val first = lastSets.firstOrNull() ?: return null
    return when {
        target == null || target.amrap -> Progression(first.reps + 1, first.loadKg)
        lastSets.all { it.reps >= target.max } -> when {
            first.loadKg != null -> Progression(
                reps = if (target.isRange) target.min else target.max,
                loadKg = bump(first.loadKg, unit),
            )
            // Bodyweight: the only lever left is one more rep.
            else -> Progression(target.max + 1, null)
        }
        else -> Progression(minOf(first.reps + 1, target.max), first.loadKg)
    }
}

/** The smallest load increase worth prescribing: 2.5 kg, or 5 lb rounded to whole pounds. */
private fun bump(loadKg: Double, unit: WeightUnit): Double = when (unit) {
    WeightUnit.Kg -> loadKg + 2.5
    WeightUnit.Lb -> unit.toKg((unit.fromKg(loadKg) + 5).roundToInt().toDouble())
}
