import Foundation

/// What actually got lifted, as a diff against the session's plan.
struct SessionDiff: Hashable, Sendable {
    var added: [String]
    var removed: [String]
    var reordered: Bool
}

extension WorkoutState {
    /// Runs that were actually lifted, in the order their first set was completed, followed by
    /// the ones never touched. Leaving early is running out of time, not a change of plan: only
    /// an explicit skip or a swap takes an exercise out of the routine.
    private var performedRuns: [ExerciseRun] {
        let lifted = performedExercises.enumerated().sorted {
            ($0.element.firstSetAt, $0.offset) < ($1.element.firstSetAt, $1.offset)
        }
        return lifted.map(\.element) + exercises.filter { $0.logged.isEmpty && $0.status == .pending }
    }

    /// How the performed exercises differ from the plan, or nil when there is nothing to sync back.
    func deviation(from plan: SessionPlan) -> SessionDiff? {
        let performed = performedRuns.map(\.name)
        let performedKeys = performed.map(exerciseKey)
        let planKeys = plan.exercises.map { exerciseKey($0.name) }
        guard performedKeys != planKeys else { return nil }
        return SessionDiff(
            added: performed.filter { !planKeys.contains(exerciseKey($0)) },
            removed: plan.exercises.map(\.name).filter { !performedKeys.contains(exerciseKey($0)) },
            reordered: Set(performedKeys) == Set(planKeys)
        )
    }

    /// The session plan matching what was lifted: exercises in order, as many sets as each run
    /// targeted, and the run's own progression settings. An exercise that stayed under its
    /// planned name inherits the plan's rest override; a swapped or added one keeps its own.
    func performedSession(plan: SessionPlan) -> SessionPlan {
        let runs = performedRuns
        return SessionPlan(name: sessionName, exercises: runs.enumerated().map { index, run in
            let source = run.replacedName == nil
                ? plan.exercises.last { exerciseKey($0.name) == exerciseKey(run.name) }
                : nil
            return ExercisePlan(
                name: run.name,
                sets: (0..<max(1, run.targetSets)).map { run.planned[safe: $0] ?? run.planned.last ?? SetPlan() },
                restSeconds: source.map(\.restSeconds) ?? run.restSeconds,
                notes: run.notes,
                instructions: run.instructions,
                loadStepKg: run.loadStepKg,
                repCap: run.repCap,
                alternateWithNext: run.pairedWith != nil && run.pairedWith == runs[safe: index + 1]?.id
            )
        })
    }
}

private extension ExerciseRun {
    var firstSetAt: Date { logged.map(\.completedAt).min() ?? .distantFuture }
}
