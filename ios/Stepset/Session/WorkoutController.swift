import Foundation
import Observation
import SwiftData

/// Single owner of the workout in progress, shared by the session screen and the Live Activity.
/// Every transition is saved at once, so a workout survives the app being killed.
@MainActor @Observable
final class WorkoutController {
    /// A second "Set done" this soon is a bounce or a sweaty double tap, not another set.
    private static let doubleTapGuard: TimeInterval = 1.5

    private(set) var state: WorkoutState?
    /// The last sets on the current exercise and machine.
    private(set) var lastTime: LastPerformance?
    private(set) var programID: UUID?

    @ObservationIgnored private let context: ModelContext
    @ObservationIgnored private var record: WorkoutRecord?
    @ObservationIgnored private var lastCompletedAt = Date.distantPast
    /// Called after every change, with nil once the workout is over.
    @ObservationIgnored var onChange: ((WorkoutState?) -> Void)?

    init(context: ModelContext) {
        self.context = context
        // A record whose state cannot be read is left alone rather than deleted.
        guard let record = context.activeWorkout, let state = record.state else { return }
        self.record = record
        programID = record.programID
        self.state = state
        lastTime = performance(for: state)
    }

    /// A session started empty, not from a program.
    var isFree: Bool { programID == nil }

    /// Starts a workout. Returns false when another one is already in progress.
    func start(_ session: SessionPlan, program: ProgramRecord?, now: Date = .now) -> Bool {
        guard state == nil else { return false }
        let new = WorkoutState.start(
            programName: program?.name, session: session, defaultRestSeconds: Preferences.defaultRestSeconds, now: now
        )
        programID = program?.id
        record = context.startWorkout(new, programID: program?.id)
        apply(new)
        return true
    }

    func update(_ transition: (WorkoutState) -> WorkoutState) {
        guard let state else { return }
        let next = transition(state)
        if next != state { apply(next) }
    }

    /// Logs the next set. Returns true if it was logged.
    @discardableResult
    func completeSet(at now: Date = .now) -> Bool {
        guard state?.current != nil, now.timeIntervalSince(lastCompletedAt) >= Self.doubleTapGuard else { return false }
        lastCompletedAt = now
        update { $0.completingSet(at: now) }
        return true
    }

    /// Freezes the workout into history and returns it. One with no logged set is discarded instead.
    @discardableResult
    func finish(at now: Date = .now) -> WorkoutRecord? {
        guard let state, let record else { return nil }
        guard !state.loggedSets.isEmpty else {
            discard()
            return nil
        }
        context.saveWorkout(record, state: state.finishing(at: now))
        clear()
        return record
    }

    func discard() {
        if let record { context.deleteWorkout(record) }
        clear()
    }

    private func clear() {
        state = nil
        record = nil
        programID = nil
        lastTime = nil
        onChange?(nil)
    }

    private func apply(_ next: WorkoutState) {
        lastTime = performance(for: next)
        let seeded = next.seedingSuggestion(from: lastTime, unit: Preferences.currentUnit)
        state = seeded
        if let record { context.saveWorkout(record, state: seeded) }
        onChange?(seeded)
    }

    private func performance(for state: WorkoutState) -> LastPerformance? {
        guard let run = state.current else { return nil }
        return context.lastPerformance(of: run.historyName, usualName: run.machine == nil ? nil : run.name)
    }
}

extension ExerciseRun {
    /// The double-progression target. It only concerns the first working set: once sets are
    /// logged it would contradict the draft, which repeats what was just lifted.
    func suggestion(from last: LastPerformance?, unit: WeightUnit) -> Progression? {
        guard let last, nextPlan.type == .normal, workingSets.isEmpty else { return nil }
        return suggestNext(
            target: nextPlan.reps, lastSets: last.workingSets, unit: unit,
            loadStepKg: loadStepKg, repCap: repCap, carriedGain: last.carriedGain
        )
    }
}

extension WorkoutState {
    /// Progressive overload: when an exercise starts, its first working set proposes the next
    /// target, so "Set done" logs the push by default.
    func seedingSuggestion(from last: LastPerformance?, unit: WeightUnit) -> WorkoutState {
        guard let run = current, run.draft == nil, !run.needsLoad, run.nextPlan.reps?.isAmrap != true,
              let suggestion = run.suggestion(from: last, unit: unit)
        else { return self }
        return updatingDraft(reps: suggestion.reps, loadKg: suggestion.loadKg)
    }
}
