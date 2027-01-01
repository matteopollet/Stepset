import Foundation

/// A training plan as the user wrote it (or had an AI write it). Plans are proposals:
/// what actually happens during a workout lives in `WorkoutState`, never here.
/// Loads are always stored in kilograms; display units are a preference.
struct Program: Codable, Hashable, Sendable {
    var name: String
    var sessions: [SessionPlan]
}

struct SessionPlan: Codable, Hashable, Sendable {
    var name: String
    var exercises: [ExercisePlan] = []
}

struct ExercisePlan: Codable, Hashable, Sendable {
    var name: String
    var sets: [SetPlan]
    var restSeconds: Int?
    var notes: String?
    var instructions: String?
    /// Load increment for progression suggestions, in kg; `0` disables load bumps.
    var loadStepKg: Double?
    /// Reps to reach on every set before the load bumps; defaults to the rep range top.
    var repCap: Int?
    /// Alternates set by set with the exercise right after it (a superset).
    var alternateWithNext = false
}

struct SetPlan: Codable, Hashable, Sendable {
    var reps: RepTarget?
    var loadKg: Double?
    var rir: Int?
    var rpe: Double?
    var type: SetType = .normal
}

/// A rep goal: a fixed count (`min == max`), a range such as 8–10, or as many as possible.
struct RepTarget: Codable, Hashable, Sendable {
    let min: Int
    let max: Int
    let isAmrap: Bool

    init(_ min: Int, _ max: Int? = nil) {
        self.min = min
        self.max = Swift.max(min, max ?? min)
        isAmrap = false
    }

    private init(amrapFrom min: Int) {
        self.min = min
        max = min
        isAmrap = true
    }

    static func amrap(_ min: Int = 0) -> RepTarget { RepTarget(amrapFrom: min) }

    var isRange: Bool { min != max }
}

enum SetType: String, Codable, Sendable {
    case normal, warmup, drop, failure
}

enum WeightUnit: String, Codable, CaseIterable, Sendable {
    case kg, lb

    private var kgPerUnit: Double { self == .kg ? 1 : 0.45359237 }

    func toKg(_ value: Double) -> Double { value * kgPerUnit }
    func fromKg(_ kg: Double) -> Double { kg / kgPerUnit }
}

/// Normalizes an exercise name so "Bench Press " and "bench press" share their history.
func exerciseKey(_ name: String) -> String {
    name.lowercased().split(whereSeparator: \.isWhitespace).joined(separator: " ")
}

// MARK: - Session list edits

/// A session name free inside `existing`: "Push", "Push (2)", "Push (3)", …
func freeSessionName(_ base: String, in existing: [String]) -> String {
    var name = base
    var n = 1
    while existing.contains(name) {
        n += 1
        name = "\(base) (\(n))"
    }
    return name
}

extension [SessionPlan] {
    func addingSession(named name: String) -> [SessionPlan] {
        self + [SessionPlan(name: freeSessionName(name.trimmed, in: map(\.name)))]
    }

    func renamingSession(at index: Int, to name: String) -> [SessionPlan] {
        guard indices.contains(index) else { return self }
        var copy = self
        let others = enumerated().filter { $0.offset != index }.map(\.element.name)
        copy[index].name = freeSessionName(name.trimmed, in: others)
        return copy
    }

    func duplicatingSession(at index: Int) -> [SessionPlan] {
        guard indices.contains(index) else { return self }
        var source = self[index]
        source.name = freeSessionName(source.name, in: map(\.name))
        var copy = self
        copy.insert(source, at: index + 1)
        return copy
    }

    func removingSession(at index: Int) -> [SessionPlan] {
        guard indices.contains(index) else { return self }
        var copy = self
        copy.remove(at: index)
        return copy
    }
}

// MARK: - What to train next

/// The session to run next in the rotation: the one that follows the most recent entry of
/// `recentNames` (newest first) naming a session here, cycling back to the start. Sessions
/// without exercises are skipped. With no match at all, the first runnable session wins.
func nextSessionIndex(in sessions: [SessionPlan], recentNames: [String]) -> Int? {
    let runnable = sessions.indices.filter { !sessions[$0].exercises.isEmpty }
    let last = recentNames.lazy.compactMap { name in sessions.firstIndex { $0.name == name } }.first ?? -1
    return runnable.first { $0 > last } ?? runnable.first
}

/// A finished workout as far as routine picking cares: the program it came from.
struct RecentProgram {
    var id: UUID?
    var name: String?
}

/// The program whose next session the home screen proposes: the one the user pinned, else the
/// one they trained last, else the only one they have. Restored or imported workouts carry
/// only the program's name, so the name matches too.
func pickRoutine(pinned: UUID?, programs: [(id: UUID, name: String)], recent: [RecentProgram]) -> UUID? {
    let ids = Set(programs.map(\.id))
    if let pinned, ids.contains(pinned) { return pinned }
    for workout in recent {
        if let id = workout.id, ids.contains(id) { return id }
        if let name = workout.name.map(exerciseKey),
           let match = programs.last(where: { exerciseKey($0.name) == name }) { return match.id }
    }
    return programs.count == 1 ? programs[0].id : nil
}

extension String {
    var trimmed: String { trimmingCharacters(in: .whitespacesAndNewlines) }
    var nonEmpty: String? { isEmpty ? nil : self }
}
