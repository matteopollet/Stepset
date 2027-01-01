import Foundation
import Testing
@testable import Stepset

struct WorkoutTransitionsTests {
    @Test func `a set logs the planned values and starts the rest`() throws {
        let state = startPush().completingSet(at: at(1))
        let run = try #require(state.exercise(bench))
        let set = try #require(run.logged.first)
        #expect(run.logged.count == 1)
        #expect(set.reps == 12)
        #expect(set.loadKg == 80)
        #expect(state.rest == Rest(exerciseID: bench, setID: set.id, startedAt: at(1), durationSeconds: 120))
        #expect(state.currentID == bench)
        #expect(run.instructions == "Tuck your shoulder blades")
    }

    @Test func `fewer reps on the third set is corrected during the rest`() throws {
        let logged = startPush().completingSets(3)
        let third = try #require(logged.exercise(bench)?.logged[2])
        let state = logged.editingSet(third.id, of: bench, reps: 10, loadKg: third.loadKg)
        #expect(state.exercise(bench)?.logged.map(\.reps) == [12, 12, 10])
    }

    @Test func `a forgotten set is added after the last one with its time`() throws {
        let logged = startPush().completingSets(2)
        let state = logged.addingLoggedSet(to: bench, reps: 9, loadKg: 75)
        let sets = try #require(state.exercise(bench)?.logged)
        #expect(sets.map(\.reps) == [12, 12, 9])
        #expect(sets[2].loadKg == 75)
        #expect(sets[2].completedAt == at(2))
        #expect(sets[2].id == state.lastID)
        #expect(sets[2].id > logged.lastID)
    }

    @Test func `a corrected set can drop to bodyweight`() throws {
        let logged = startPush().completingSets(1)
        let set = try #require(logged.exercise(bench)?.logged.first)
        let edited = logged.editingSet(set.id, of: bench, reps: 15, loadKg: nil).exercise(bench)?.logged.first
        #expect(edited?.reps == 15)
        #expect(edited?.loadKg == nil)
    }

    @Test func `stopping after three sets moves on to the next exercise`() {
        let state = startPush().completingSets(3).finishingExercise(bench)
        #expect(state.exercise(bench)?.status == .done)
        #expect(state.exercise(bench)?.targetSets == 3)
        #expect(state.currentID == incline)
    }

    @Test func `logging the last planned set moves on automatically`() {
        let state = startPush().completingSets(4)
        #expect(state.exercise(bench)?.status == .done)
        #expect(state.currentID == incline)
        #expect(state.rest?.exerciseID == bench)
    }

    @Test func `an extra set can be added after the plan is done`() {
        let state = startPush().completingSets(4).addingSet(to: bench).selectingExercise(bench).completingSet(at: at(10))
        #expect(state.exercise(bench)?.logged.count == 5)
        #expect(state.exercise(bench)?.status == .done)
    }

    @Test func `a superset alternates set by set, then the partner finishes alone`() {
        var state = startPush().pairing(bench, with: incline)
        var order: [Int?] = []
        for second in 0..<7 {
            order.append(state.currentID)
            state = state.completingSet(at: at(Double(second)))
        }
        #expect(order == [bench, incline, bench, incline, bench, incline, bench])
        #expect(state.currentID == dips)
    }

    @Test func `a session plan can start with two exercises alternating`() {
        var plan = push
        plan.exercises[1].alternateWithNext = true
        let state = WorkoutState.start(programName: "PPL", session: plan, defaultRestSeconds: 90, now: at(0))
        #expect(state.exercise(incline)?.pairedWith == dips)
        #expect(state.exercise(dips)?.pairedWith == incline)
        #expect(state.exercise(bench)?.pairedWith == nil)
    }

    @Test func `pairing again ends the previous superset`() {
        let state = startPush().pairing(bench, with: incline).pairing(incline, with: dips)
        #expect(state.exercise(bench)?.pairedWith == nil)
        #expect(state.exercise(incline)?.pairedWith == dips)
        #expect(state.unpairing(dips).exercise(incline)?.pairedWith == nil)
    }

    @Test func `exercises can be done in any order`() {
        let state = startPush().selectingExercise(dips)
        #expect(state.currentID == dips)
        #expect(state.completingSets(3).currentID == bench)
    }

    @Test func `a lowered load carries over to the following sets`() {
        let state = startPush().updatingDraft(loadKg: 75).completingSets(1)
        #expect(state.exercise(bench)?.nextDraft.loadKg == 75)
    }

    @Test func `a load can be applied to all remaining sets`() {
        let state = startPush().updatingDraft(reps: 12, loadKg: 70, applyLoadToRemaining: true)
        #expect(state.exercise(bench)?.planned.map(\.loadKg) == [70, 70, 70, 70])
    }

    @Test func `rep ranges propose the top of the range on the first set, then repeat what was logged`() {
        var state = startPush().selectingExercise(incline)
        #expect(state.current?.nextDraft.reps == 10)
        state = state.updatingDraft(reps: 10).completingSets(1)
        #expect(state.exercise(incline)?.nextDraft.reps == 10)
        state = state.updatingDraft(reps: 9).completingSets(1, from: 2)
        #expect(state.exercise(incline)?.nextDraft.reps == 9)
    }

    @Test func `AMRAP proposes the previous count`() {
        var state = startPush().selectingExercise(dips)
        #expect(state.current?.needsReps == true)
        state = state.updatingDraft(reps: 15).completingSets(1)
        #expect(state.exercise(dips)?.nextDraft.reps == 15)
        #expect(state.exercise(dips)?.needsReps == false)
    }

    @Test func `swapping an exercise keeps its structure but drops planned loads`() throws {
        let state = startPush().swappingExercise(bench, for: "Machine chest press")
        let run = try #require(state.exercise(bench))
        #expect(run.name == "Machine chest press")
        #expect(run.replacedName == "Bench press")
        #expect(run.targetSets == 4)
        #expect(run.nextDraft.loadKg == nil)
        #expect(run.instructions == nil)
        #expect(run.needsLoad)
        #expect(state.updatingDraft(loadKg: 50).exercise(bench)?.needsLoad == false)
    }

    @Test func `an unplanned exercise is inserted right after the current one`() {
        let state = startPush().addingExercise(named: "Cable fly", sets: 3, reps: RepTarget(15), restSeconds: 60)
        #expect(state.exercises.map(\.name) == ["Bench press", "Cable fly", "Incline press", "Dips"])
        #expect(state.upNext?.name == "Cable fly")
    }

    @Test func `undoing a set reopens the exercise and cancels its rest`() throws {
        let logged = startPush().completingSets(4)
        let last = try #require(logged.exercise(bench)?.logged.last)
        let state = logged.deletingSet(last.id, of: bench)
        #expect(state.exercise(bench)?.status == .pending)
        #expect(state.rest == nil)
    }

    @Test func `skipping untouched exercises completes the workout`() {
        let state = startPush().completingSets(4).finishingExercise(incline).finishingExercise(dips)
        #expect(state.exercise(dips)?.status == .skipped)
        #expect(state.isComplete)
    }

    @Test func `the final set does not start a rest`() {
        let state = startPush().finishingExercise(incline).finishingExercise(dips).completingSets(4)
        #expect(state.rest == nil)
        #expect(state.isComplete)
    }

    @Test func `rest phases follow the clock and can be adjusted`() throws {
        let rest = try #require(startPush().completingSet(at: at(0)).adjustingRest(by: 30).rest)
        #expect(rest.durationSeconds == 150)
        #expect(rest.phase(at: at(100)) == .resting)
        #expect(rest.phase(at: at(145)) == .almostDone)
        #expect(rest.phase(at: at(151)) == .overtime)
    }

    @Test func `volume ignores warm-up sets`() {
        let session = SessionPlan(name: "Legs", exercises: [ExercisePlan(name: "Squat", sets: [
            SetPlan(reps: RepTarget(5), loadKg: 60, type: .warmup), SetPlan(reps: RepTarget(5), loadKg: 100),
        ])])
        let state = WorkoutState.start(programName: nil, session: session, defaultRestSeconds: 90, now: at(0)).completingSets(2)
        #expect(state.volumeKg == 500)
        #expect(state.loggedSets.count == 2)
    }

    @Test func `a forgotten session ends shortly after its last set`() {
        let logged = startPush().completingSet(at: at(60))
        #expect(logged.finishing(at: at(120)).finishedAt == at(120))
        #expect(logged.finishing(at: at(9 * 3600)).finishedAt == at(60 + WorkoutState.forgottenAfter))
    }

    @Test func `spare time goes to the exercises with the fewest sets, up to four`() {
        #expect(startPush().extended(by: 600).exercises.map(\.targetSets) == [4, 4, 4])
    }

    @Test func `extra sets stop when the time left fits no more and skip finished exercises`() {
        #expect(startPush().extended(by: 200).exercises.map(\.targetSets) == [4, 4, 3])
        #expect(startPush().finishingExercise(incline).extended(by: 600).exercises.map(\.targetSets) == [4, 0, 4])
    }

    @Test func `another machine files the exercise apart and the same gym's machines follow`() {
        let known = ["Incline press · Gerland", "Bench press · Part-Dieu"]
        let state = startPush().completingSets(1).settingMachine(" Gerland ", for: bench, knownHistoryNames: known)
        #expect(state.exercise(bench)?.historyName == "Bench press · Gerland")
        #expect(state.exercise(bench)?.logged.count == 1)
        #expect(state.exercise(incline)?.historyName == "Incline press · Gerland")
        #expect(state.exercise(dips)?.historyName == "Dips")
        #expect(state.settingMachine(nil, for: bench).exercise(bench)?.machine == nil)
        #expect(state.swappingExercise(bench, for: "Dumbbell press").exercise(bench)?.machine == nil)
    }

    @Test func `known machines are read back from history names`() {
        let names = ["Chest fly · Gerland", "chest fly · Part-Dieu", "Chest fly", "Chest fly machine · Gerland"]
        #expect(machines(of: "Chest fly", in: names) == ["Gerland", "Part-Dieu"])
    }
}
