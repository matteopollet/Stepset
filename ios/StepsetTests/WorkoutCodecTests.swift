import Foundation
import Testing
@testable import Stepset

struct WorkoutCodecTests {
    private let session = SessionPlan(name: "Push", exercises: [
        ExercisePlan(
            name: "Bench press",
            sets: [SetPlan(reps: RepTarget(10), loadKg: 40, type: .warmup)] + sets(3, RepTarget(8, 10), 80, rir: 2),
            restSeconds: 150, notes: "Feet flat", instructions: "Brace, touch chest, press", loadStepKg: 2.5, repCap: 12
        ),
        ExercisePlan(name: "Dips", sets: sets(3, .amrap())),
    ])

    private func start(at second: TimeInterval = 1000) -> WorkoutState {
        .start(programName: "PPL", session: session, defaultRestSeconds: 90, now: at(second))
    }

    private func json(_ text: String) throws -> [String: Any] {
        try #require(try JSONSerialization.jsonObject(with: Data(text.utf8)) as? [String: Any])
    }

    @Test func `exports the plan and what was done in the shared format`() throws {
        let logged = start().completingSets(4, from: 1001)
        let last = try #require(logged.exercise(1)?.logged.last)
        let state = logged.editingSet(last.id, of: 1, reps: 9, loadKg: last.loadKg).finishing(at: at(1600))
        let document = try json(WorkoutCodec.encode(state, unit: .kg))
        #expect(document["format"] as? String == "stepset.workout")
        #expect(document["version"] as? Int == 1)
        #expect(document["name"] as? String == "Push")
        #expect(document["program"] as? String == "PPL")
        #expect(document["unit"] as? String == "kg")
        #expect(document["duration"] as? Int == 600)
        #expect(document["volume"] as? Double == 2320)

        let exercises = try #require(document["exercises"] as? [[String: Any]])
        #expect(exercises[0]["name"] as? String == "Bench press")
        #expect(exercises[0]["rest"] as? Int == 150)
        #expect(exercises[0]["notes"] as? String == "Feet flat")
        #expect(exercises[0]["loadStep"] as? Double == 2.5)
        #expect(exercises[0]["repCap"] as? Int == 12)
        // Planned sets use the program format's shape.
        let planned = try #require(exercises[0]["planned"] as? [[String: Any]])
        #expect(planned.count == 4)
        #expect(planned[0]["type"] as? String == "warmup")
        #expect(planned[1]["reps"] as? String == "8-10")
        // Performed sets record the actual reps and the completion time.
        let performed = try #require(exercises[0]["performed"] as? [[String: Any]])
        #expect(performed.map { $0["reps"] as? Int } == [10, 10, 10, 9])
        #expect(performed[0]["type"] as? String == "warmup")
        #expect(performed[3]["rir"] as? Int == 2)
        #expect((performed[3]["at"] as? String)?.contains("T") == true)
        #expect(exercises[1]["skipped"] as? Bool == true)
        #expect((exercises[1]["performed"] as? [Any])?.isEmpty == true)
    }

    @Test func `marks swapped exercises and converts loads to the display unit`() throws {
        let state = start().completingSets(4, from: 1001)
            .swappingExercise(2, for: "Triceps pushdown")
            .updatingDraft(reps: 10, loadKg: nil)
            .completingSets(2, from: 1010)
            .finishing(at: at(1020))
        let exercises = try #require(try json(WorkoutCodec.encode(state, unit: .lb))["exercises"] as? [[String: Any]])
        let load = try #require((exercises[0]["performed"] as? [[String: Any]])?[3]["load"] as? Double)
        #expect(abs(load - 176.37) < 0.01)
        #expect(exercises[1]["name"] as? String == "Triceps pushdown")
        #expect(exercises[1]["replaced"] as? String == "Dips")
        let performed = try #require(exercises[1]["performed"] as? [[String: Any]])
        #expect(performed.count == 2)
        // Bodyweight sets omit "load", like the program format.
        #expect(performed[0]["load"] == nil)
    }

    @Test func `history wraps full workout documents and reads back`() throws {
        let first = start().completingSets(1, from: 1001).finishing(at: at(1002))
        let second = start(at: 5000).completingSets(1, from: 5001).finishing(at: at(5002))
        let text = WorkoutCodec.encodeHistory([second, first], unit: .kg)
        let document = try json(text)
        #expect(document["format"] as? String == "stepset.history")
        let workouts = try #require(document["workouts"] as? [[String: Any]])
        #expect(workouts.map { $0["format"] as? String } == ["stepset.workout", "stepset.workout"])
        #expect(try WorkoutCodec.decode(text).map(\.startedAt) == [at(5000), at(1000)])
    }

    @Test func `a workout survives the export round trip`() throws {
        let state = start().settingMachine("Gerland", for: 1).completingSets(4, from: 1001).finishing(at: at(1060))
        let decoded = try #require(try WorkoutCodec.decode(WorkoutCodec.encode(state, unit: .kg)).first)
        #expect(decoded.sessionName == "Push")
        #expect(decoded.programName == "PPL")
        #expect(decoded.startedAt == at(1000))
        #expect(decoded.finishedAt == at(1060))
        let bench = decoded.exercises[0]
        #expect(bench.name == "Bench press")
        #expect(bench.machine == "Gerland")
        #expect(bench.logged.map(\.type) == [.warmup, .normal, .normal, .normal])
        #expect(bench.logged[1].loadKg == 80)
        #expect(bench.logged[1].rir == 2)
        #expect(bench.planned[1].reps == RepTarget(8, 10))
        #expect(bench.loadStepKg == 2.5)
        #expect(bench.repCap == 12)
        #expect(bench.status == .done)
        #expect(decoded.exercises[1].status == .skipped)
        #expect(decoded.exercises[1].logged.isEmpty)
    }

    @Test func `workouts with no performed sets are dropped`() throws {
        let workouts = try WorkoutCodec.decode("""
            {"format":"stepset.history","version":1,"unit":"kg","workouts":[
              {"format":"stepset.workout","name":"Pull","started":"2026-09-28T21:04:36+02:00",
               "exercises":[{"name":"Lat pulldown","performed":[{"reps":10,"load":55.0},{"reps":9,"load":55.0}]}]},
              {"format":"stepset.workout","name":"Empty","started":"2026-09-27T10:00:00+02:00",
               "exercises":[{"name":"Fly","skipped":true,"performed":[]}]}
            ]}
            """)
        #expect(workouts.map(\.sessionName) == ["Pull"])
        #expect(workouts[0].exercises[0].logged.count == 2)
    }

    @Test func `loads in pounds are converted and a set without a time takes the workout's start`() throws {
        let state = try #require(try WorkoutCodec.decode("""
            {"format":"stepset.workout","name":"Push","unit":"lb","started":"2026-09-28T21:04:36+02:00",
             "exercises":[{"name":"Bench press","performed":[{"reps":8,"load":100.0}]}]}
            """).first)
        let set = state.exercises[0].logged[0]
        #expect(abs((set.loadKg ?? 0) - 45.3592) < 0.0001)
        #expect(set.completedAt == state.startedAt)
    }

    @Test(arguments: [
        "not json", #"{"format":"stepset.program","version":1}"#,
        #"{"format":"stepset.history","version":1,"unit":"kg","workouts":[{"name":"x","exercises":[]}]}"#,
    ])
    func `rejects input that is not a workout document`(text: String) {
        #expect(throws: DecodeError.self) { try WorkoutCodec.decode(text) }
    }
}

struct BackupTests {
    private let program = Program(name: "PPL", sessions: [push])

    @Test func `a backup gives back its programs and workouts`() throws {
        let workout = startPush().completingSets(1).finishing(at: at(3))
        let restored = try #require(Backup.decode(Backup(programs: [program], workouts: [workout]).encode(unit: .kg)))
        #expect(restored.programs == [program])
        #expect(restored.workouts.map(\.loggedSets.count) == [1])
    }

    @Test func `an empty history still restores the programs`() throws {
        let restored = try #require(Backup.decode(Backup(programs: [program], workouts: []).encode(unit: .kg)))
        #expect(restored.programs.count == 1)
        #expect(restored.workouts.isEmpty)
    }

    @Test func `anything else is not a backup`() {
        #expect(Backup.decode("not json") == nil)
        #expect(Backup.decode(ProgramCodec.encode(program)) == nil)
    }
}
