package io.github.matteopollet.stepset.domain

import kotlin.math.roundToInt

/** One working set of a previous performance of the same exercise. */
data class PastSet(val reps: Int, val loadKg: Double?)

/**
 * The target to aim for next: a rep count and optionally a load, in kg. [carriedGain] is the
 * share of strength gained on the usual machine that set this target, 0 when it played no part.
 */
data class Progression(val reps: Int, val loadKg: Double?, val carriedGain: Double = 0.0)

/**
 * Double progression for hypertrophy, driven by `lastSets` — the previous workout's
 * working sets, warm-ups excluded. The first set is the freshest read on strength;
 * later sets only confirm the load was not out of reach:
 * - first set under the range floor: the load is too heavy — step down and rebuild;
 * - first set at the rep ceiling (the exercise's `repCap`, or the range top) with every
 *   set inside the range: raise the load by the exercise's step and restart at the bottom;
 * - otherwise keep the load and ask for one rep more than the first set.
 *
 * On another gym's machine, `lastSets` can be weeks old while the lifter kept progressing on
 * the usual one. [carriedGain] (see [carriedGain]) carries that strength over: the load the
 * same relative effort calls for, in whole load steps and from the bottom of the range like
 * any bump, rounded down. It only applies when it beats the plain double progression.
 */
fun suggestNext(
    target: RepTarget?,
    lastSets: List<PastSet>,
    unit: WeightUnit,
    loadStepKg: Double? = null,
    repCap: Int? = null,
    carriedGain: Double = 0.0,
): Progression? {
    val base = doubleProgression(target, lastSets, unit, loadStepKg, repCap) ?: return null
    val first = lastSets.first()
    val lastLoad = first.loadKg
    if (carriedGain <= 0.0 || target == null || target.amrap || loadStepKg == 0.0 || lastLoad == null) return base
    val reps = if (target.isRange) target.min else target.max
    val goal = e1rm(lastLoad, first.reps) * (1 + carriedGain) / (1 + reps / EPLEY_REPS)
    var load: Double = lastLoad
    while (bump(load, unit, loadStepKg) <= goal + 1e-6) load = bump(load, unit, loadStepKg)
    return if (load > (base.loadKg ?: 0.0) + 1e-6) Progression(reps, load, carriedGain) else base
}

/**
 * Strength gained on the usual machine between [before] (its first working set from the last
 * session before the visit to the other machine) and [latest] (from its newest session), as a
 * share of the estimated one-rep max. Gains only, capped: machines never transfer one for one.
 */
fun carriedGain(before: PastSet?, latest: PastSet?): Double {
    val from = before?.loadKg?.takeIf { it > 0 } ?: return 0.0
    val to = latest?.loadKg ?: return 0.0
    return (e1rm(to, latest.reps) / e1rm(from, before.reps) - 1).coerceIn(0.0, MAX_CARRIED_GAIN)
}

/** Estimated one-rep max (Epley): a strength read that sets of different rep counts share. */
fun e1rm(loadKg: Double, reps: Int): Double = loadKg * (1 + reps / EPLEY_REPS)

private const val EPLEY_REPS = 30.0
const val MAX_CARRIED_GAIN = 0.10

private fun doubleProgression(
    target: RepTarget?,
    lastSets: List<PastSet>,
    unit: WeightUnit,
    loadStepKg: Double?,
    repCap: Int?,
): Progression? {
    val first = lastSets.firstOrNull() ?: return null
    if (target == null || target.amrap) return Progression(first.reps + 1, first.loadKg)
    val cap = repCap ?: target.max
    return when {
        first.reps < target.min && first.loadKg != null && loadStepKg != 0.0 ->
            Progression(target.min, drop(first.loadKg, unit, loadStepKg))
        first.reps >= cap && lastSets.all { it.reps >= target.min } -> when {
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

/** Mirrors [bump] downward, never below zero. */
private fun drop(loadKg: Double, unit: WeightUnit, stepKg: Double?): Double = when {
    stepKg != null -> loadKg - stepKg
    unit == WeightUnit.Kg -> loadKg - 2.5
    else -> unit.toKg((unit.fromKg(loadKg) - 5).roundToInt().toDouble())
}.coerceAtLeast(0.0)
