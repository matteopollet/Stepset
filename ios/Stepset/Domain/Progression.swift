import Foundation

/// One working set of a previous performance of the same exercise.
struct PastSet: Hashable, Sendable {
    var reps: Int
    var loadKg: Double?
}

/// The target to aim for next. `carriedGain` is the share of strength gained on the usual
/// machine that set this target, 0 when it played no part.
struct Progression: Hashable, Sendable {
    var reps: Int
    var loadKg: Double?
    var carriedGain: Double = 0
}

let maxCarriedGain = 0.10
private let epleyReps = 30.0

/// Double progression for hypertrophy, driven by the previous workout's working sets (see
/// `docs/progression.md`). The first set is the freshest read on strength:
/// - under the range floor: the load is too heavy, step down and rebuild;
/// - at the rep ceiling with every set inside the range: raise the load, restart at the bottom;
/// - otherwise keep the load and ask for one rep more than the first set.
///
/// On another gym's machine the last sets can be weeks old while the lifter kept progressing on
/// the usual one: `carriedGain` carries that strength over, in whole load steps, rounded down.
func suggestNext(
    target: RepTarget?,
    lastSets: [PastSet],
    unit: WeightUnit,
    loadStepKg: Double? = nil,
    repCap: Int? = nil,
    carriedGain: Double = 0
) -> Progression? {
    guard let first = lastSets.first else { return nil }
    let base = doubleProgression(target: target, first: first, lastSets: lastSets, unit: unit, step: loadStepKg, repCap: repCap)
    guard carriedGain > 0, let target, !target.isAmrap, let lastLoad = first.loadKg,
          // A step that does not move the load up would never reach the goal.
          bump(lastLoad, unit, loadStepKg) > lastLoad
    else { return base }

    let goal = e1rm(lastLoad, first.reps) * (1 + carriedGain) / (1 + Double(target.min) / epleyReps)
    var load = lastLoad
    while bump(load, unit, loadStepKg) <= goal + 1e-6 { load = bump(load, unit, loadStepKg) }
    return load > (base.loadKg ?? 0) + 1e-6 ? Progression(reps: target.min, loadKg: load, carriedGain: carriedGain) : base
}

/// Strength gained on the usual machine between its last session before the visit to the other
/// machine and its newest one, as a share of the estimated one-rep max. Gains only, capped.
func carriedGain(before: PastSet?, latest: PastSet?) -> Double {
    guard let before, let from = before.loadKg, from > 0, let latest, let to = latest.loadKg else { return 0 }
    return min(max(e1rm(to, latest.reps) / e1rm(from, before.reps) - 1, 0), maxCarriedGain)
}

/// Estimated one-rep max (Epley): a strength read that sets of different rep counts share.
private func e1rm(_ loadKg: Double, _ reps: Int) -> Double { loadKg * (1 + Double(reps) / epleyReps) }

private func doubleProgression(
    target: RepTarget?, first: PastSet, lastSets: [PastSet], unit: WeightUnit, step: Double?, repCap: Int?
) -> Progression {
    guard let target, !target.isAmrap else { return Progression(reps: first.reps + 1, loadKg: first.loadKg) }
    let cap = repCap ?? target.max
    if first.reps < target.min, let load = first.loadKg, step != 0 {
        return Progression(reps: target.min, loadKg: drop(load, unit, step))
    }
    if first.reps >= cap, lastSets.allSatisfy({ $0.reps >= target.min }) {
        // A step of 0 or a bodyweight set leaves only the rep lever.
        guard step != 0, let load = first.loadKg else { return Progression(reps: cap + 1, loadKg: first.loadKg) }
        return Progression(reps: target.min, loadKg: bump(load, unit, step))
    }
    return Progression(reps: min(first.reps + 1, cap), loadKg: first.loadKg)
}

/// The exercise's own step, or by default 2.5 kg, or 5 lb rounded to whole pounds.
private func bump(_ loadKg: Double, _ unit: WeightUnit, _ step: Double?) -> Double { shift(loadKg, unit, step, by: 1) }

/// Mirrors `bump` downward, never below zero.
private func drop(_ loadKg: Double, _ unit: WeightUnit, _ step: Double?) -> Double { max(0, shift(loadKg, unit, step, by: -1)) }

private func shift(_ loadKg: Double, _ unit: WeightUnit, _ step: Double?, by sign: Double) -> Double {
    if let step { return loadKg + sign * step }
    return unit == .kg ? loadKg + sign * 2.5 : unit.toKg((unit.fromKg(loadKg) + sign * 5).rounded())
}
