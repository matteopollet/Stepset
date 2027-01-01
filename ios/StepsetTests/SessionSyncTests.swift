import Foundation
import Testing
@testable import Stepset

struct SessionSyncTests {
    /// Moves to each exercise in turn and logs one set.
    private func logging(_ exercises: Int..., from state: WorkoutState = startPush()) -> WorkoutState {
        exercises.enumerated().reduce(state) { $0.selectingExercise($1.element).completingSet(at: at(Double($1.offset + 1))) }
    }

    @Test func `a session ran as planned has nothing to sync`() {
        #expect(logging(1, 2, 3).deviation(from: push) == nil)
    }

    @Test func `an exercise added mid-session shows as added`() throws {
        let start = startPush().addingExercise(named: "Face pull", sets: 3, reps: RepTarget(15), restSeconds: 90)
        let diff = try #require(logging(1, 2, 3, 4, from: start).deviation(from: push))
        #expect(diff.added == ["Face pull"])
        #expect(diff.removed.isEmpty)
    }

    @Test func `a superset stays one when the plan is updated`() {
        let performed = logging(1, 2, 3, from: startPush().pairing(1, with: 2)).performedSession(plan: push)
        #expect(performed.exercises.map(\.alternateWithNext) == [true, false, false])
    }

    @Test func `leaving before the last exercises is not a change of plan`() {
        #expect(logging(1).deviation(from: push) == nil)
        #expect(logging(1).performedSession(plan: push).exercises.map(\.name) == push.exercises.map(\.name))
    }

    @Test func `an explicitly skipped exercise shows as removed`() throws {
        let diff = try #require(logging(1, 2).finishingExercise(3).deviation(from: push))
        #expect(diff.removed == ["Dips"])
        #expect(diff.added.isEmpty)
    }

    @Test func `a swapped exercise reads as a rename`() throws {
        let diff = try #require(logging(1, 2, 3, from: startPush().swappingExercise(1, for: "Machine press")).deviation(from: push))
        #expect(diff.added == ["Machine press"])
        #expect(diff.removed == ["Bench press"])
    }

    @Test func `same exercises in another order reads as reordered`() {
        #expect(logging(2, 1, 3).deviation(from: push) == SessionDiff(added: [], removed: [], reordered: true))
    }

    @Test func `the performed session keeps the lifted exercises in order`() {
        let performed = logging(2, 1).performedSession(plan: push)
        #expect(performed.name == "Push")
        // Lifted ones in the order they were done; the untouched one keeps its place after them.
        #expect(performed.exercises.map(\.name) == ["Incline press", "Bench press", "Dips"])
    }

    @Test func `the performed session writes as many sets as the run targeted`() {
        let performed = logging(1, from: startPush().addingSet(to: 1)).performedSession(plan: push)
        #expect(performed.exercises[0].sets.count == 5)
        #expect(performed.exercises[0].sets.last?.reps == RepTarget(12))
    }

    @Test func `a kept exercise inherits the plan rest while a swapped one keeps its own`() {
        let performed = logging(1, 2, from: startPush().swappingExercise(1, for: "Machine press")).performedSession(plan: push)
        #expect(performed.exercises[1].restSeconds == nil) // Incline press keeps inheriting the default
        #expect(performed.exercises[0].restSeconds == 120)
        #expect(performed.exercises[0].name == "Machine press")
        #expect(performed.exercises[0].loadStepKg == nil)
    }

    @Test func `a free session becomes the plan of what was added`() {
        let free = WorkoutState.start(programName: nil, session: SessionPlan(name: "Free"), defaultRestSeconds: 90, now: at(0))
        #expect(free.currentID == nil)
        let state = free.addingExercise(named: "Squat", sets: 3, reps: RepTarget(8), restSeconds: 120).completingSets(1)
        let plan = state.performedSession(plan: SessionPlan(name: "Leg day"))
        #expect(plan.exercises.map(\.name) == ["Squat"])
        #expect(plan.exercises.first?.sets.count == 3)
        #expect(plan.exercises.first?.restSeconds == 120)
    }
}
