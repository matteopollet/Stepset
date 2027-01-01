import Foundation
import OSLog
import SwiftData

/// The last sets on one exercise (and machine), with the strength gained since on the usual machine.
struct LastPerformance: Hashable, Sendable {
    var sets: [PastSet]
    var workingSets: [PastSet]
    var carriedGain: Double
}

struct RestoreResult: Equatable {
    var programs: Int
    var workouts: Int
}

/// The app's writes and lookups, on top of SwiftData's own context. Views list records with `@Query`.
extension ModelContext {
    static let appModels: [any PersistentModel.Type] = [ProgramRecord.self, WorkoutRecord.self, PerformedSet.self]

    private func commit() {
        do {
            try save()
        } catch {
            // The change stays in the context, and the next save writes it.
            Logger.data.error("Save failed: \(error)")
        }
    }

    private func all<Model: PersistentModel>(_ descriptor: FetchDescriptor<Model>) -> [Model] {
        do {
            return try fetch(descriptor)
        } catch {
            Logger.data.error("Fetch failed: \(error)")
            return []
        }
    }

    // MARK: Programs

    var programs: [ProgramRecord] { all(FetchDescriptor(sortBy: [SortDescriptor(\.updatedAt, order: .reverse)])) }

    func program(_ id: UUID) -> ProgramRecord? { all(FetchDescriptor(predicate: #Predicate { $0.id == id })).first }

    /// Inserts a new program, or replaces the content of `existing`.
    @discardableResult
    func saveProgram(_ program: Program, replacing existing: ProgramRecord? = nil) -> ProgramRecord {
        let record = existing ?? ProgramRecord(program)
        if existing == nil { insert(record) } else { record.program = program }
        commit()
        return record
    }

    /// Applies a session-list edit; a program left without any exercise could not be started.
    func editSessions(of record: ProgramRecord, _ edit: ([SessionPlan]) -> [SessionPlan]) {
        var program = record.program
        program.sessions = edit(program.sessions)
        guard program.sessions.contains(where: { !$0.exercises.isEmpty }) else { return }
        saveProgram(program, replacing: record)
    }

    func deleteProgram(_ record: ProgramRecord) {
        delete(record)
        commit()
    }

    // MARK: Workouts

    var activeWorkout: WorkoutRecord? {
        all(FetchDescriptor(
            predicate: #Predicate { $0.finishedAt == nil },
            sortBy: [SortDescriptor(\.startedAt, order: .reverse)]
        )).first
    }

    /// Newest first.
    var finishedWorkouts: [WorkoutRecord] {
        all(FetchDescriptor(
            predicate: #Predicate { $0.finishedAt != nil },
            sortBy: [SortDescriptor(\.finishedAt, order: .reverse)]
        ))
    }

    func startWorkout(_ state: WorkoutState, programID: UUID?) -> WorkoutRecord {
        let record = WorkoutRecord(programID: programID, state: state)
        insert(record)
        commit()
        return record
    }

    /// Saves a workout. Once finished, the flat rows feeding stats and suggestions move with it.
    func saveWorkout(_ record: WorkoutRecord, state: WorkoutState) {
        record.save(state)
        if let finishedAt = state.finishedAt {
            for set in record.performedSets { delete(set) }
            record.performedSets = state.exercises.flatMap { run in
                run.logged.enumerated().map { PerformedSet(run: run, index: $0.offset, set: $0.element, finishedAt: finishedAt) }
            }
        }
        commit()
    }

    func deleteWorkout(_ record: WorkoutRecord) {
        delete(record)
        commit()
    }

    /// Adds decoded workouts to the history, skipping empty ones and any already there (same
    /// start second and session name), so importing the same document twice changes nothing.
    /// Returns how many were actually added.
    func importWorkouts(_ states: [WorkoutState]) -> Int {
        func key(_ start: Date, _ name: String) -> String { "\(Int(start.timeIntervalSince1970))|\(name)" }
        var known = Set(finishedWorkouts.map { key($0.startedAt, $0.sessionName) })
        let new = states.filter { !$0.loggedSets.isEmpty && known.insert(key($0.startedAt, $0.sessionName)).inserted }
        for state in new {
            let record = WorkoutRecord(state: state)
            insert(record)
            record.performedSets = state.exercises.flatMap { run in
                run.logged.enumerated().map {
                    PerformedSet(run: run, index: $0.offset, set: $0.element, finishedAt: state.finishedAt ?? state.startedAt)
                }
            }
        }
        commit()
        return new.count
    }

    // MARK: Exercise history

    /// Every history name already lifted, most recent first, machines included.
    var historyNames: [String] {
        all(FetchDescriptor<PerformedSet>(sortBy: [SortDescriptor(\.finishedAt, order: .reverse)]))
            .map(\.exerciseName)
            .uniqued(by: exerciseKey)
    }

    /// The last sets under `historyName`. When it is another machine of `usualName`, also the
    /// strength gained on the usual machine since that visit.
    func lastPerformance(of historyName: String, usualName: String?) -> LastPerformance? {
        let sets = lastSets(of: historyName)
        guard let visit = sets.map(\.finishedAt).max() else { return nil }
        let gain = usualName.map { usual in
            Stepset.carriedGain(before: lastSets(of: usual, until: visit).firstWorking, latest: lastSets(of: usual).firstWorking)
        }
        return LastPerformance(sets: sets.map(\.past), workingSets: sets.filter { !$0.isWarmup }.map(\.past), carriedGain: gain ?? 0)
    }

    private func lastSets(of name: String, until limit: Date = .distantFuture) -> [PerformedSet] {
        let key = exerciseKey(name)
        var newest = FetchDescriptor<PerformedSet>(
            predicate: #Predicate { $0.exerciseKey == key && $0.finishedAt <= limit },
            sortBy: [SortDescriptor(\.finishedAt, order: .reverse)]
        )
        newest.fetchLimit = 1
        guard let finishedAt = all(newest).first?.finishedAt else { return [] }
        return all(FetchDescriptor(
            predicate: #Predicate { $0.exerciseKey == key && $0.finishedAt == finishedAt },
            sortBy: [SortDescriptor(\.setIndex)]
        ))
    }

    /// Every working set of the history, oldest first.
    var workingSets: [DatedSet] {
        all(FetchDescriptor<PerformedSet>(predicate: #Predicate { !$0.isWarmup }, sortBy: [SortDescriptor(\.finishedAt)]))
            .map(\.dated)
    }

    /// The best working set of each workout on an exercise, oldest first.
    func bestSets(of name: String, before limit: Date = .distantFuture) -> [ExercisePoint] {
        let key = exerciseKey(name)
        return sessionBests(all(FetchDescriptor<PerformedSet>(
            predicate: #Predicate { $0.exerciseKey == key && !$0.isWarmup && $0.finishedAt < limit }
        )).map(\.dated))
    }

    /// Records and progress of a finished workout, by exercise, against the ones finished before it.
    func outcomes(of state: WorkoutState) -> [Int: Outcome] {
        guard let finishedAt = state.finishedAt else { return [:] }
        var outcomes: [Int: Outcome] = [:]
        for run in state.performedExercises {
            let sets = run.workingSets.map { ExercisePoint(finishedAt: finishedAt, loadKg: $0.loadKg, reps: $0.reps) }
            guard let best = sets.max(by: { $0.rank < $1.rank }) else { continue }
            outcomes[run.id] = outcome(of: best, earlier: bestSets(of: run.historyName, before: finishedAt))
        }
        return outcomes
    }

    /// Forgets an exercise's sets from workouts finished before `date`, to recalibrate stats and
    /// suggestions when old data isn't comparable. The workouts themselves keep them.
    func forgetSets(of name: String, before date: Date) {
        let key = exerciseKey(name)
        for set in all(FetchDescriptor<PerformedSet>(predicate: #Predicate { $0.exerciseKey == key && $0.finishedAt < date })) {
            delete(set)
        }
        commit()
    }

    // MARK: Backup

    func makeBackup() -> Backup {
        Backup(programs: programs.map(\.program), workouts: finishedWorkouts.compactMap(\.state))
    }

    /// Adds what is missing, programs by name and workouts by start time, and never deletes.
    func restore(_ backup: Backup) -> RestoreResult {
        let known = Set(programs.map { exerciseKey($0.name) })
        let missing = backup.programs.filter { !known.contains(exerciseKey($0.name)) }
        for program in missing { insert(ProgramRecord(program)) }
        return RestoreResult(programs: missing.count, workouts: importWorkouts(backup.workouts))
    }
}

/// What to train next: the routine's program and its session, given the history, newest first.
func nextSession(
    programs: [ProgramRecord], history: [WorkoutRecord], pinned: UUID?
) -> (program: ProgramRecord, session: SessionPlan)? {
    let id = pickRoutine(
        pinned: pinned,
        programs: programs.map { ($0.id, $0.name) },
        recent: history.map { RecentProgram(id: $0.programID, name: $0.programName) }
    )
    guard let record = programs.first(where: { $0.id == id }) else { return nil }
    let sessions = record.program.sessions
    // Its own workouts when there are some, any matching name otherwise: imported history
    // carries no program id.
    let own = history.filter { $0.programID == id }
    let names = (own.isEmpty ? history : own).map(\.sessionName)
    return nextSessionIndex(in: sessions, recentNames: names).map { (record, sessions[$0]) }
}

private extension PerformedSet {
    var past: PastSet { PastSet(reps: reps, loadKg: loadKg) }
}

private extension [PerformedSet] {
    var firstWorking: PastSet? { first { !$0.isWarmup }?.past }
}

extension Logger {
    static let data = Logger(subsystem: "io.github.matteopollet.stepset", category: "data")
    static let session = Logger(subsystem: "io.github.matteopollet.stepset", category: "session")
}
