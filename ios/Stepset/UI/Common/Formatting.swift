import Foundation

/// Load without unit, in the display unit: "80", "82.5", "176.4".
func formatLoad(_ kg: Double, _ unit: WeightUnit) -> String {
    unit.fromKg(kg).formatted(.number.precision(.fractionLength(0...(unit == .kg ? 2 : 1))).grouping(.never))
}

/// Reads a load typed or shown by `formatLoad`, whose decimal separator follows the locale.
func parseLoad(_ text: String) -> Double? { Double(text.replacing(",", with: ".")) }

/// "80 kg", or the bodyweight label when there is no load.
func loadWithUnit(_ kg: Double?, _ unit: WeightUnit) -> String {
    kg.map { "\(formatLoad($0, unit)) \(unit.label)" } ?? String(localized: .bodyweightShort)
}

/// "80 × 12" for a performed set.
func setLabel(_ reps: Int, _ kg: Double?, _ unit: WeightUnit) -> String {
    kg.map { "\(formatLoad($0, unit)) × \(reps)" } ?? "\(reps)"
}

/// "1:05", "12:40" or "1:02:03".
func formatClock(_ seconds: Int) -> String {
    let duration = Duration.seconds(abs(seconds))
    return duration.formatted(.time(pattern: abs(seconds) >= 3600 ? .hourMinuteSecond : .minuteSecond))
}

/// "1 h 12" or "48 min".
func formatDuration(_ interval: TimeInterval) -> String {
    let minutes = Int((interval / 60).rounded())
    return minutes >= 60 ? "\(minutes / 60) h \(String(format: "%02d", minutes % 60))" : "\(minutes) min"
}

/// Volume in the display unit, grouped: "12 450 kg".
func formatVolume(_ kg: Double, _ unit: WeightUnit) -> String {
    "\(unit.fromKg(kg).formatted(.number.precision(.fractionLength(0)))) \(unit.label)"
}

extension Collection where Element == String {
    var dotted: String { joined(separator: " · ") }
}

extension WeightUnit {
    var label: String { String(localized: self == .kg ? .unitKg : .unitLb) }
}

extension SetType {
    var label: String? {
        switch self {
        case .normal: nil
        case .warmup: String(localized: .setTypeWarmup)
        case .drop: String(localized: .setTypeDrop)
        case .failure: String(localized: .setTypeFailure)
        }
    }
}

extension RepTarget {
    var label: String {
        if isAmrap { return min > 0 ? "\(min)+" : String(localized: .amrap) }
        return isRange ? "\(min)–\(max)" : "\(min)"
    }
}

/// Compact plan summary such as "4 × 8–10 · 80 kg · RIR 2".
func planSummary(_ sets: [SetPlan], _ unit: WeightUnit) -> String {
    var working = sets.filter { $0.type != .warmup }
    if working.isEmpty { working = sets }
    guard let first = working.first else { return "" }
    var parts = ["\(working.count) × \(first.reps?.label ?? "–")"]
    if let load = first.loadKg { parts.append(loadWithUnit(load, unit)) }
    if let rir = first.rir { parts.append(String(localized: .rirValue(rir))) }
    let warmups = sets.count - working.count
    if warmups > 0 { parts.append("\(String(localized: .setsCount(warmups))) \(String(localized: .setTypeWarmup).lowercased())") }
    return parts.dotted
}

extension SessionPlan {
    /// What an exercise row says under the name: its plan, and the exercise it alternates with.
    func summary(of index: Int, unit: WeightUnit) -> String {
        let partner: ExercisePlan? = if exercises[index].alternateWithNext {
            exercises[safe: index + 1]
        } else if let previous = exercises[safe: index - 1], previous.alternateWithNext {
            previous
        } else {
            nil
        }
        let plan = planSummary(exercises[index].sets, unit)
        return partner.map { "\(plan)\n\(String(localized: .alternatesWith($0.name)))" } ?? plan
    }
}

extension ExerciseRun {
    /// "Warm-up", "Set 2 of 4" or "Extra set 1": the count is the working sets the plan announces.
    var stepLabel: String {
        if nextPlan.type == .warmup, logged.count < planned.count { return String(localized: .setTypeWarmup) }
        let number = workingSets.count + 1
        let total = targetSets - planned.count { $0.type == .warmup }
        return String(localized: number <= total ? .sessionSetOf(number, total) : .sessionExtraSet(number - total))
    }

    /// The next set to do: "82.5 kg × 12".
    func targetLabel(unit: WeightUnit) -> String {
        let draft = nextDraft
        let reps = needsReps ? String(localized: .amrap) : "\(draft.reps)"
        if needsLoad { return "\(String(localized: .sessionLoadUnknown)) × \(reps)" }
        return draft.loadKg.map { "\(loadWithUnit($0, unit)) × \(reps)" } ?? "\(reps) \(String(localized: .repsShort))"
    }

    /// "Set 2" or "Warm-up": logged sets are numbered among working sets, like the header.
    func name(of set: LoggedSet) -> String {
        guard set.type != .warmup else { return String(localized: .setTypeWarmup) }
        return String(localized: .setNumber((workingSets.firstIndex(of: set) ?? 0) + 1))
    }
}

extension ExercisePoint {
    func label(_ unit: WeightUnit) -> String { "\(loadWithUnit(loadKg, unit)) × \(reps)" }

    /// The same, but "12 reps" rather than "Bodyweight × 12".
    func shortLabel(_ unit: WeightUnit) -> String {
        loadKg == nil ? "\(reps) \(String(localized: .repsShort))" : label(unit)
    }
}

extension ExerciseTrend {
    var needsAttention: Bool { trend == .stalled || trend == .slipping }

    /// "+7.5 kg", "3 workouts without a record".
    func verdict(_ unit: WeightUnit) -> String {
        switch trend {
        case .new:
            return String(localized: .statsTrendNew)
        case .rising:
            if deltaLoadKg > 0.01 { return String(localized: .statsLoadUp(formatLoad(deltaLoadKg, unit), unit.label)) }
            return String(localized: .statsRepsUp(deltaReps))
        case .stalled, .slipping:
            if behindLoadKg < -0.01 {
                return String(localized: .statsLoadDown(formatLoad(-behindLoadKg, unit), unit.label))
            }
            if behindReps < 0 { return String(localized: .statsRepsDown(-behindReps)) }
            return sessionsSinceBest == 0
                ? String(localized: .statsBackAtBest)
                : String(localized: .statsNoBestSessions(sessionsSinceBest))
        }
    }
}
