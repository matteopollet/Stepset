import Foundation
@testable import Stepset

/// Seconds since the epoch, the tests' clock.
func at(_ seconds: TimeInterval) -> Date { Date(timeIntervalSince1970: seconds) }

func sets(_ count: Int, _ reps: RepTarget? = nil, _ loadKg: Double? = nil, rir: Int? = nil) -> [SetPlan] {
    Array(repeating: SetPlan(reps: reps, loadKg: loadKg, rir: rir), count: count)
}

let push = SessionPlan(name: "Push", exercises: [
    ExercisePlan(
        name: "Bench press", sets: sets(4, RepTarget(12), 80), restSeconds: 120,
        instructions: "Tuck your shoulder blades", loadStepKg: 2.5
    ),
    ExercisePlan(name: "Incline press", sets: sets(3, RepTarget(8, 10), 30)),
    ExercisePlan(name: "Dips", sets: sets(3, .amrap())),
])
let bench = 1, incline = 2, dips = 3

func startPush() -> WorkoutState {
    .start(programName: "PPL", session: push, defaultRestSeconds: 90, now: at(0))
}

extension WorkoutState {
    func completingSets(_ count: Int, from first: TimeInterval = 1) -> WorkoutState {
        (0..<count).reduce(self) { $0.completingSet(at: at(first + Double($1))) }
    }

    func updatingDraft(loadKg: Double) -> WorkoutState {
        updatingDraft(reps: current?.nextDraft.reps ?? 0, loadKg: loadKg)
    }

    func updatingDraft(reps: Int) -> WorkoutState { updatingDraft(reps: reps, loadKg: current?.nextDraft.loadKg) }
}
