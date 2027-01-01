import Foundation
import SwiftData

/// A workout that ran differently from the session it started from.
struct RoutineDeviation: Identifiable {
    let program: ProgramRecord
    let plan: SessionPlan
    let diff: SessionDiff
    let performed: SessionPlan

    var id: UUID { program.id }
}

/// What to do with the routine when the finished session no longer matches it.
enum SyncChoice { case update, saveAsNew, keep }

extension ModelContext {
    /// Nil when the workout ran as planned, or has nothing to sync back.
    func deviation(of state: WorkoutState, programID: UUID?) -> RoutineDeviation? {
        guard !state.loggedSets.isEmpty, let program = programID.flatMap(program),
              let plan = program.program.sessions.first(where: { $0.name == state.sessionName }),
              let diff = state.deviation(from: plan)
        else { return nil }
        return RoutineDeviation(program: program, plan: plan, diff: diff, performed: state.performedSession(plan: plan))
    }

    func sync(_ deviation: RoutineDeviation, _ choice: SyncChoice) {
        editSessions(of: deviation.program) { sessions in
            switch choice {
            case .keep:
                return sessions
            case .update:
                return sessions.map { $0.name == deviation.plan.name ? deviation.performed : $0 }
            case .saveAsNew:
                var copy = deviation.performed
                copy.name = freeSessionName(copy.name, in: sessions.map(\.name))
                return sessions + [copy]
            }
        }
    }
}
