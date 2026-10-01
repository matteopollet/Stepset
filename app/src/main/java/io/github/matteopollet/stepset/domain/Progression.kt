package io.github.matteopollet.stepset.domain

import kotlin.math.roundToInt

/** One working set of a previous performance of the same exercise. */
data class PastSet(val reps: Int, val loadKg: Double?)

/** The target to aim for next: a rep count and optionally a load, in kg. */
data class Progression(val reps: Int, val loadKg: Double?)

/**
 * Double progression for hypertrophy: climb reps up to the rep ceiling (the exercise's
 * `repCap`, or the top of the plan's rep range); once every working set has reached it,
 * raise the load by the exercise's step and restart at the bottom of the range.
 * `lastSets` holds the previous workout's working sets — warm-ups excluded.
 */
fun suggestNext(
    target: RepTarget?,
    lastSets: List<PastSet>,
    unit: WeightUnit,
    loadStepKg: Double? = null,
    repCap: Int? = null,
): Progression? {
    val first = lastSets.firstOrNull() ?: return null
    if (target == null || target.amrap) return Progression(first.reps + 1, first.loadKg)
    val cap = repCap ?: target.max
    return when {
        lastSets.all { it.reps >= cap } -> when {
            // A step of 0 or a bodyweight set leaves only the rep lever.
            loadStepKg == 0.0 || first.loadKg == null -> Progression(cap + 1, first.loadKg)
            else -> Progression(
                reps = if (target.isRange) target.min else target.max,
                loadKg = bump(first.loadKg, unit, loadStepKg),
            )
        }
        else -> Progression(minOf(first.reps + 1, cap), first.loadKg)
    }
}

/**
 * The exercise's own step, or the smallest increase worth prescribing by default:
 * 2.5 kg, or 5 lb rounded to whole pounds.
 */
private fun bump(loadKg: Double, unit: WeightUnit, stepKg: Double?): Double = when {
    stepKg != null -> loadKg + stepKg
    unit == WeightUnit.Kg -> loadKg + 2.5
    else -> unit.toKg((unit.fromKg(loadKg) + 5).roundToInt().toDouble())
}
