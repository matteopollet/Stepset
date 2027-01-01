import Foundation

/// Everything that happened, and is about to happen, in one workout.
///
/// The state is a value saved after every change, so a workout survives the app being
/// killed. All transitions live in `WorkoutTransitions.swift` and are pure functions.
struct WorkoutState: Codable, Hashable, Sendable {
    var programName: String?
    var sessionName: String
    var startedAt: Date
    var exercises: [ExerciseRun]
    var currentID: Int?
    var rest: Rest?
    var finishedAt: Date?
    var lastID: Int

    var current: ExerciseRun? { currentID.flatMap(exercise) }

    /// The exercise that follows the current one: its alternating partner, else the next pending one.
    var upNext: ExerciseRun? {
        if let partner = current?.pairedWith.flatMap(exercise), partner.status == .pending { return partner }
        return exercises.first { $0.status == .pending && $0.id != currentID }
    }

    var isComplete: Bool { current == nil && upNext == nil }

    var loggedSets: [LoggedSet] { exercises.flatMap(\.logged) }

    var totalPlannedSets: Int { exercises.reduce(0) { $0 + max($1.targetSets, $1.logged.count) } }

    var volumeKg: Double {
        loggedSets.filter { $0.type != .warmup }.reduce(0) { $0 + Double($1.reps) * ($1.loadKg ?? 0) }
    }

    var performedExercises: [ExerciseRun] { exercises.filter { !$0.logged.isEmpty } }

    var duration: TimeInterval { (finishedAt ?? startedAt).timeIntervalSince(startedAt) }

    func exercise(_ id: Int) -> ExerciseRun? { exercises.first { $0.id == id } }
}

struct ExerciseRun: Codable, Hashable, Identifiable, Sendable {
    let id: Int
    var name: String
    var planned: [SetPlan]
    var targetSets: Int
    var logged: [LoggedSet] = []
    var restSeconds: Int
    var notes: String?
    var instructions: String?
    var loadStepKg: Double?
    var repCap: Int?
    var replacedName: String?
    /// The machine it ran on when not the usual one (another gym's pec deck): see `historyName`.
    var machine: String?
    var status: ExerciseStatus = .pending
    /// The exercise it alternates with set by set (a superset), sharing the rest between them.
    var pairedWith: Int?
    var draft: SetDraft?

    /// The name history, stats and suggestions file this run under: loads only compare on one machine.
    var historyName: String { machineName(name, machine) }

    var remainingSets: Int { max(0, targetSets - logged.count) }

    /// Logged sets that count: warm-ups excluded.
    var workingSets: [LoggedSet] { logged.filter { $0.type != .warmup } }

    /// True when the load is unknown rather than bodyweight: a swapped exercise whose load
    /// the user has not entered yet.
    var needsLoad: Bool {
        replacedName != nil && nextDraft.loadKg == nil && logged.allSatisfy { $0.loadKg == nil }
    }

    /// True when the rep count can only come from the user (AMRAP with no earlier set to copy).
    var needsReps: Bool { nextDraft.reps == 0 && nextPlan.reps?.isAmrap == true }

    /// Plan for the next set; extra sets beyond the plan repeat the last planned set.
    var nextPlan: SetPlan { planned[safe: logged.count] ?? planned.last ?? SetPlan() }

    /// Values proposed for the next set. A load the user adjusted earlier carries over as long
    /// as the plan keeps the same load, so lowering the weight once sticks. Reps repeat the
    /// previous set, or fall back to the plan target when nothing was logged yet.
    var nextDraft: SetDraft {
        if let draft { return draft }
        let plan = nextPlan
        let lastLogged = logged.last { $0.type == plan.type } ?? logged.last
        let previousPlan = planned[safe: logged.count - 1]
        let load = if let lastLogged, previousPlan?.loadKg == plan.loadKg {
            lastLogged.loadKg
        } else {
            plan.loadKg ?? lastLogged?.loadKg
        }
        let reps = lastLogged?.reps ?? plan.reps.map { $0.isAmrap ? $0.min : $0.max } ?? 10
        return SetDraft(reps: reps, loadKg: load, rir: plan.rir, type: plan.type)
    }
}

enum ExerciseStatus: String, Codable, Sendable {
    case pending, done, skipped
}

struct SetDraft: Codable, Hashable, Sendable {
    var reps: Int
    var loadKg: Double?
    var rir: Int?
    var type: SetType = .normal
}

struct LoggedSet: Codable, Hashable, Identifiable, Sendable {
    let id: Int
    var reps: Int
    var loadKg: Double?
    var rir: Int?
    var type: SetType = .normal
    var completedAt: Date
}

struct Rest: Codable, Hashable, Sendable {
    static let almostDone: TimeInterval = 10

    var exerciseID: Int
    var setID: Int
    var startedAt: Date
    var durationSeconds: Int

    var endsAt: Date { startedAt.addingTimeInterval(TimeInterval(durationSeconds)) }

    func phase(at now: Date) -> RestPhase {
        let remaining = endsAt.timeIntervalSince(now)
        if remaining <= 0 { return .overtime }
        return remaining <= Self.almostDone ? .almostDone : .resting
    }
}

enum RestPhase: Sendable { case resting, almostDone, overtime }

// MARK: - Machines

let machineSeparator = " · "

/// The history name of an exercise on a machine. Each machine is its own series in history,
/// so a different gym's machine never shows as a record or a drop on the usual one.
func machineName(_ exercise: String, _ machine: String?) -> String {
    guard let machine = machine?.trimmed.nonEmpty else { return exercise }
    return exercise + machineSeparator + machine
}

/// Splits a history name back into the exercise and its machine.
func splitMachine(_ historyName: String) -> (exercise: String, machine: String?) {
    guard let range = historyName.range(of: machineSeparator, options: .backwards) else {
        return (historyName.trimmed, nil)
    }
    return (String(historyName[..<range.lowerBound]).trimmed, String(historyName[range.upperBound...]).trimmed.nonEmpty)
}

/// Machines already used for `exercise`, read back from the history names of past sets.
func machines(of exercise: String, in historyNames: [String]) -> [String] {
    let key = exerciseKey(exercise)
    return historyNames.map(splitMachine)
        .filter { exerciseKey($0.exercise) == key }
        .compactMap(\.machine)
        .uniqued(by: exerciseKey)
}

extension Array {
    subscript(safe index: Int) -> Element? { indices.contains(index) ? self[index] : nil }

    /// Keeps the first element of each key, in order.
    func uniqued<Key: Hashable>(by key: (Element) -> Key) -> [Element] {
        var seen = Set<Key>()
        return filter { seen.insert(key($0)).inserted }
    }
}
