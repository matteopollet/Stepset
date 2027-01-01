import Foundation
import SwiftData
import Testing
@testable import Stepset

@MainActor
struct StoreTests {
    private let container: ModelContainer
    private var context: ModelContext { container.mainContext }

    init() throws {
        container = try ModelContainer(
            for: Schema(ModelContext.appModels), configurations: ModelConfiguration(isStoredInMemoryOnly: true)
        )
    }

    /// A finished workout of one bench set.
    private func workout(start: TimeInterval, reps: Int, loadKg: Double, machine: String? = nil) -> WorkoutState {
        WorkoutState.start(programName: "PPL", session: push, defaultRestSeconds: 90, now: at(start))
            .settingMachine(machine, for: bench)
            .updatingDraft(reps: reps, loadKg: loadKg)
            .completingSet(at: at(start + 60))
            .finishing(at: at(start + 120))
    }

    @Test func `a workout survives the app being killed`() throws {
        let program = context.saveProgram(Program(name: "PPL", sessions: [push]))
        let first = WorkoutController(context: context)
        #expect(first.start(push, program: program, now: at(0)))
        #expect(first.completeSet(at: at(10)))

        let relaunched = WorkoutController(context: context)
        #expect(relaunched.state == first.state)
        #expect(relaunched.state?.loggedSets.count == 1)
        #expect(relaunched.programID == program.id)
        #expect(!relaunched.start(push, program: program), "only one workout runs at a time")
    }

    @Test func `a double tap logs one set`() {
        let controller = WorkoutController(context: context)
        _ = controller.start(push, program: nil, now: at(0))
        #expect(controller.completeSet(at: at(10)))
        #expect(!controller.completeSet(at: at(11)))
        #expect(controller.completeSet(at: at(12)))
        #expect(controller.state?.loggedSets.count == 2)
    }

    @Test func `the next target is seeded from the last workout`() {
        _ = context.importWorkouts([workout(start: 0, reps: 12, loadKg: 80)])
        let controller = WorkoutController(context: context)
        _ = controller.start(push, program: nil, now: at(9000))
        // 12 reps reached the target: the load goes up by the exercise's own step.
        #expect(controller.state?.current?.nextDraft.loadKg == 82.5)
        #expect(controller.state?.current?.nextDraft.reps == 12)
    }

    @Test func `another machine has its own last time`() {
        _ = context.importWorkouts([workout(start: 0, reps: 12, loadKg: 80), workout(start: 5000, reps: 10, loadKg: 50, machine: "Gerland")])
        let controller = WorkoutController(context: context)
        _ = controller.start(push, program: nil, now: at(9000))
        #expect(controller.lastTime?.sets == [PastSet(reps: 12, loadKg: 80)])
        controller.update { $0.settingMachine("Gerland", for: bench) }
        #expect(controller.lastTime?.sets == [PastSet(reps: 10, loadKg: 50)])
        #expect(controller.state?.current?.nextDraft.loadKg != 82.5, "the usual machine's suggestion must not stick")
    }

    @Test func `finishing files the sets, and an empty workout is dropped`() throws {
        let controller = WorkoutController(context: context)
        _ = controller.start(push, program: nil, now: at(0))
        #expect(controller.finish(at: at(5)) == nil)
        #expect(context.finishedWorkouts.isEmpty)
        #expect(context.activeWorkout == nil)

        _ = controller.start(push, program: nil, now: at(10))
        controller.completeSet(at: at(20))
        let record = try #require(controller.finish(at: at(30)))
        #expect(controller.state == nil)
        #expect(context.finishedWorkouts == [record])
        #expect(context.historyNames == ["Bench press"])
    }

    @Test func `correcting a past workout moves its stats`() throws {
        _ = context.importWorkouts([workout(start: 0, reps: 12, loadKg: 80)])
        let record = try #require(context.finishedWorkouts.first)
        let state = try #require(record.state)
        context.saveWorkout(record, state: state.editingSet(state.loggedSets[0].id, of: bench, reps: 8, loadKg: 100))
        #expect(context.bestSets(of: "bench  PRESS").map(\.rank) == [.init(loadKg: 100, reps: 8)])
        #expect(record.volumeKg == 800)
        #expect(try context.fetchCount(FetchDescriptor<PerformedSet>()) == 1)

        context.deleteWorkout(record)
        #expect(try context.fetchCount(FetchDescriptor<PerformedSet>()) == 0)
    }

    @Test func `recalibrating forgets earlier sets but keeps the workouts`() {
        _ = context.importWorkouts([workout(start: 0, reps: 12, loadKg: 100), workout(start: 5000, reps: 10, loadKg: 60)])
        context.forgetSets(of: "Bench press", before: at(5120))
        #expect(context.bestSets(of: "Bench press").map(\.loadKg) == [60])
        #expect(context.finishedWorkouts.count == 2)
    }

    @Test func `outcomes compare with earlier workouts only`() throws {
        let states = [workout(start: 0, reps: 12, loadKg: 80), workout(start: 5000, reps: 8, loadKg: 82.5)]
        _ = context.importWorkouts(states)
        #expect(context.outcomes(of: states[1]) == [bench: .record])
        #expect(context.outcomes(of: states[0]).isEmpty)
    }

    @Test func `importing or restoring twice adds nothing`() {
        let states = [workout(start: 0, reps: 12, loadKg: 80), workout(start: 5000, reps: 8, loadKg: 82.5)]
        #expect(context.importWorkouts(states) == 2)
        #expect(context.importWorkouts(states) == 0)

        context.saveProgram(Program(name: "PPL", sessions: [push]))
        let backup = context.makeBackup()
        #expect(context.restore(backup) == RestoreResult(programs: 0, workouts: 0))
        for record in context.programs { context.deleteProgram(record) }
        for record in context.finishedWorkouts { context.deleteWorkout(record) }
        #expect(context.restore(backup) == RestoreResult(programs: 1, workouts: 2))
    }

    @Test func `a changed session can update its program or join it as a new one`() throws {
        let program = context.saveProgram(Program(name: "PPL", sessions: [push]))
        let state = startPush().addingExercise(named: "Face pull", sets: 2, reps: RepTarget(15), restSeconds: 60)
            .completingSets(1).selectingExercise(4).completingSets(1, from: 2)
        let deviation = try #require(context.deviation(of: state, programID: program.id))
        #expect(deviation.diff.added == ["Face pull"])

        context.sync(deviation, .keep)
        #expect(program.program.sessions == [push])
        context.sync(deviation, .saveAsNew)
        #expect(program.program.sessions.map(\.name) == ["Push", "Push (2)"])
        context.sync(deviation, .update)
        #expect(program.program.sessions[0].exercises.map(\.name) == ["Bench press", "Face pull", "Incline press", "Dips"])
    }

    @Test func `a program always keeps a session that can be started`() {
        let program = context.saveProgram(Program(name: "PPL", sessions: [push]))
        context.editSessions(of: program) { $0.removingSession(at: 0) }
        #expect(program.program.sessions == [push])
    }
}
