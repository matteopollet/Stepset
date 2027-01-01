import Foundation
import SwiftData

// Programs and workout states are values edited as a whole, so each record keeps its value as
// one JSON blob next to the few columns the lists sort and show. Performed sets are the
// exception: stats and suggestions query them, so they get rows of their own.

@Model
final class ProgramRecord {
    #Index<ProgramRecord>([\.updatedAt])

    var id = UUID()
    var name = ""
    private var sessionsData = Data()
    var updatedAt = Date.now

    init(_ program: Program) {
        self.program = program
    }

    var program: Program {
        get { Program(name: name, sessions: decoded(sessionsData) ?? []) }
        set {
            name = newValue.name
            sessionsData = encoded(newValue.sessions)
            updatedAt = .now
        }
    }
}

/// A workout, in progress (`finishedAt == nil`) or finished. The state is rewritten after
/// every action while in progress.
@Model
final class WorkoutRecord {
    #Index<WorkoutRecord>([\.finishedAt])

    var id = UUID()
    var programID: UUID?
    var programName: String?
    var sessionName = ""
    var startedAt = Date.now
    var finishedAt: Date?
    var volumeKg = 0.0
    var setCount = 0
    private var stateData = Data()

    @Relationship(deleteRule: .cascade, inverse: \PerformedSet.workout)
    var performedSets: [PerformedSet] = []

    init(programID: UUID? = nil, state: WorkoutState) {
        self.programID = programID
        save(state)
    }

    var state: WorkoutState? { decoded(stateData) }

    var duration: TimeInterval { (finishedAt ?? startedAt).timeIntervalSince(startedAt) }

    func save(_ state: WorkoutState) {
        programName = state.programName
        sessionName = state.sessionName
        startedAt = state.startedAt
        finishedAt = state.finishedAt
        volumeKg = state.volumeKg
        setCount = state.loggedSets.count
        stateData = encoded(state)
    }
}

/// One performed set of a finished workout, flattened for history and progression queries.
@Model
final class PerformedSet {
    #Index<PerformedSet>([\.exerciseKey, \.finishedAt])

    var workout: WorkoutRecord?
    var exerciseKey = ""
    var exerciseName = ""
    var setIndex = 0
    var reps = 0
    var loadKg: Double?
    var isWarmup = false
    var completedAt = Date.now
    /// Copied from the workout, so every query sorts and filters on this table alone.
    var finishedAt = Date.now

    init(run: ExerciseRun, index: Int, set: LoggedSet, finishedAt: Date) {
        exerciseName = run.historyName
        exerciseKey = Stepset.exerciseKey(run.historyName)
        setIndex = index
        reps = set.reps
        loadKg = set.loadKg
        isWarmup = set.type == .warmup
        completedAt = set.completedAt
        self.finishedAt = finishedAt
    }

    var dated: DatedSet {
        DatedSet(exerciseKey: exerciseKey, exerciseName: exerciseName, reps: reps, loadKg: loadKg, finishedAt: finishedAt)
    }
}

private func encoded(_ value: some Encodable) -> Data {
    // These are plain structs of strings, numbers and dates: encoding them cannot fail.
    (try? JSONEncoder().encode(value)) ?? Data()
}

private func decoded<Value: Decodable>(_ data: Data) -> Value? {
    try? JSONDecoder().decode(Value.self, from: data)
}
