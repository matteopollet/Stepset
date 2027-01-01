import Foundation
import Testing
@testable import Stepset

struct ProgramCodecTests {
    private func exercises(_ text: String) throws -> [ExercisePlan] {
        try ProgramCodec.decode(text).sessions.flatMap(\.exercises)
    }

    private func exercises(_ list: String, unit: String = "kg") throws -> [ExercisePlan] {
        try exercises(#"{"name": "P", "unit": "\#(unit)", "sessions": [{"name": "A", "exercises": [\#(list)]}]}"#)
    }

    @Test func `decodes count form with shared parameters`() throws {
        let bench = try exercises(#"{"name": "Bench press", "sets": 4, "reps": 12, "load": 80, "rir": 2, "rest": 120}"#, unit: "kg")[0]
        #expect(bench.sets == sets(4, RepTarget(12), 80, rir: 2))
        #expect(bench.restSeconds == 120)
    }

    @Test func `decodes explicit set list and inherits exercise defaults`() throws {
        let decoded = try exercises(
            #"{"name": "Squat", "reps": "5", "load": 100, "sets": [{"type": "warmup", "load": 60}, {}, {"reps": "AMRAP"}]}"#, unit: "kg"
        )[0].sets
        #expect(decoded[0].type == .warmup)
        #expect(decoded[0].loadKg == 60)
        #expect(decoded[1] == SetPlan(reps: RepTarget(5), loadKg: 100))
        #expect(decoded[2].reps?.isAmrap == true)
    }

    @Test func `tolerates markdown fences, prose, comments and trailing commas`() throws {
        let row = try exercises("""
            Here is your program:
            ```json
            {
              // generated
              "name": "Upper",
              "sessions": [{"name": "A", "exercises": [{"name": "Row", "sets": "3", "reps": "8-10",},],},],
            }
            ```
            Good luck!
            """)[0]
        #expect(row.sets == sets(3, RepTarget(8, 10)))
    }

    @Test func `tolerates unquoted keys and words, and numbers in quotes`() throws {
        let curl = try exercises(#"{name: Curl, "sets": "3", "reps": AMRAP, "load": "12.5", "rir": "1"}"#, unit: "kg")[0]
        #expect(curl.name == "Curl")
        #expect(curl.sets == sets(3, .amrap(), 12.5, rir: 1))
    }

    @Test func `converts pounds to kilograms`() throws {
        let curl = try exercises(#"{"name": "Curl", "sets": 1, "load": 100, "loadStep": 2}"#, unit: "lbs")[0]
        #expect(abs((curl.sets[0].loadKg ?? 0) - 45.359237) < 1e-9)
        #expect(curl.loadStepKg == WeightUnit.lb.toKg(2))
    }

    @Test(arguments: [
        (JSONValue.number(10), RepTarget(10)), (.string("8–12"), RepTarget(8, 12)), (.string("6 à 8"), RepTarget(6, 8)),
        (.string("max"), .amrap()), (.string("15+"), .amrap(15)),
    ])
    func `parses rep notations`(value: JSONValue, expected: RepTarget) throws {
        #expect(try ProgramCodec.parseReps(value) == expected)
    }

    @Test func `missing reps are no target, unreadable ones an error`() throws {
        #expect(try ProgramCodec.parseReps(nil) == nil)
        #expect(throws: DecodeError.self) { try ProgramCodec.parseReps(.string("a few")) }
    }

    @Test(arguments: [
        (.number(90), 90), (.string("90s"), 90), (.string("2 min"), 120), (.string("1:30"), 90),
        (.string("2min30"), 150), (.string("soon"), nil),
    ] as [(JSONValue, Int?)])
    func `parses rest notations`(value: JSONValue, expected: Int?) {
        #expect(ProgramCodec.parseRest(value) == expected)
    }

    @Test func `decodes instructions as string or list`() throws {
        let decoded = try exercises(#"""
            {"name": "Squat", "sets": 1, "instructions": "Brace\nHips back"},
            {"name": "Row", "sets": 1, "instructions": ["Flat back", "Pull to ribs"]},
            {"name": "Curl", "sets": 1, "instructions": "  "},
            {"name": "Dip", "sets": 1}
            """#, unit: "kg")
        #expect(decoded.map(\.instructions) == ["Brace\nHips back", "Flat back\nPull to ribs", nil, nil])
    }

    @Test func `decodes the progression settings`() throws {
        let decoded = try exercises(#"""
            {"name": "Raise", "sets": 1, "loadStep": 1.25, "repCap": 18},
            {"name": "Curl", "sets": 1, "loadStep": 0, "repCap": "15"},
            {"name": "Squat", "sets": 1}
            """#, unit: "kg")
        #expect(decoded.map(\.loadStepKg) == [1.25, 0, nil])
        #expect(decoded.map(\.repCap) == [18, 15, nil])
    }

    @Test func `reports errors`() {
        #expect(throws: DecodeError.notJSON) { try ProgramCodec.decode("4x12 bench press") }
        #expect(throws: DecodeError.unsupportedVersion(2)) { try ProgramCodec.decode(#"{"version": 2, "name": "P", "sessions": []}"#) }
        #expect(throws: DecodeError.empty) { try ProgramCodec.decode(#"{"name": "P", "sessions": [{"name": "A", "exercises": []}]}"#) }
        #expect(throws: DecodeError.self) { try ProgramCodec.decode(#"{"sessions": []}"#) }
    }

    @Test(arguments: WeightUnit.allCases)
    func `round-trips through the canonical form`(unit: WeightUnit) throws {
        let original = Program(name: "PPL \"v2\" é\n", sessions: [
            SessionPlan(name: "Push", exercises: [
                ExercisePlan(
                    name: "Bench", sets: sets(4, RepTarget(8, 10), 80, rir: 2), restSeconds: 120, notes: "Pause",
                    instructions: "Tuck blades\nBar to chest", loadStepKg: 1.25, repCap: 12, alternateWithNext: true
                ),
                ExercisePlan(name: "Dips", sets: [SetPlan(reps: RepTarget(12)), SetPlan(reps: .amrap(10), rpe: 9.5, type: .drop)]),
            ]),
            SessionPlan(name: "Pull", exercises: [ExercisePlan(name: "Row", sets: sets(3, RepTarget(10), 60))]),
        ])
        let decoded = try ProgramCodec.decode(ProgramCodec.encode(original, unit: unit))
        #expect(rounded(decoded) == rounded(original))
    }

    @Test(arguments: [true, false])
    func `the example program survives the format`(french: Bool) throws {
        let example = ExamplePrograms.pushPullLegs(french: french)
        #expect(try ProgramCodec.decode(ProgramCodec.encode(example)) == example)
    }

    @Test func `the example given to AI assistants can be imported`() throws {
        #expect(try !exercises(ExamplePrograms.promptExample).isEmpty)
    }

    /// The format writes loads with two decimals, so converted ones come back a hair off.
    private func rounded(_ program: Program) -> Program {
        func round(_ kg: Double?) -> Double? { kg.map { ($0 * 10).rounded() / 10 } }
        var copy = program
        copy.name = program.name.trimmed
        for s in copy.sessions.indices {
            for e in copy.sessions[s].exercises.indices {
                copy.sessions[s].exercises[e].loadStepKg = round(copy.sessions[s].exercises[e].loadStepKg)
                for i in copy.sessions[s].exercises[e].sets.indices {
                    copy.sessions[s].exercises[e].sets[i].loadKg = round(copy.sessions[s].exercises[e].sets[i].loadKg)
                }
            }
        }
        return copy
    }
}

struct FormattingTests {
    @Test(arguments: [("22,5", 22.5), ("22.5", 22.5), ("20", 20), ("", nil)] as [(String, Double?)])
    func `a load reads with either decimal separator`(text: String, expected: Double?) {
        #expect(parseLoad(text) == expected)
    }

    @Test func `durations and clocks`() {
        #expect(formatDuration(72 * 60) == "1 h 12")
        #expect(formatDuration(48 * 60) == "48 min")
        #expect(formatClock(65) == "1:05")
        #expect(formatClock(3723) == "1:02:03")
        let rest = Rest(exerciseID: 1, setID: 1, startedAt: at(0), durationSeconds: 90)
        #expect(rest.clock(at: at(1)) == "1:29")
        #expect(rest.clock(at: at(102)) == "+0:12")
    }
}
