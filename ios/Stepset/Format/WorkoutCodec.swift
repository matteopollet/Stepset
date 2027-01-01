import Foundation

/// Reads and writes finished workouts: `stepset.workout` for one, `stepset.history` for many.
/// The plan sits next to what was actually done, in the same vocabulary as `stepset.program`,
/// so the user can hand the file to any AI for analysis, or re-import it.
enum WorkoutCodec {
    static let workoutFormatID = "stepset.workout"
    static let historyFormatID = "stepset.history"
    private static let version = 1

    // MARK: Encoding

    static func encode(_ state: WorkoutState, unit: WeightUnit) -> String {
        document(for: state, unit: unit).formatted()
    }

    /// The whole history as one document, in the order given (newest first by convention).
    static func encodeHistory(_ states: [WorkoutState], unit: WeightUnit) -> String {
        historyDocument(for: states, unit: unit).formatted()
    }

    static func historyDocument(for states: [WorkoutState], unit: WeightUnit) -> JSONValue {
        .members([
            "format": .string(historyFormatID),
            "version": .number(version),
            "unit": .string(unit.rawValue),
            "workouts": .array(states.map { document(for: $0, unit: unit) }),
        ])
    }

    private static func document(for state: WorkoutState, unit: WeightUnit) -> JSONValue {
        let end = state.finishedAt ?? state.loggedSets.map(\.completedAt).max() ?? state.startedAt
        return .members([
            "format": .string(workoutFormatID),
            "version": .number(version),
            "name": .string(state.sessionName),
            "program": state.programName.map { .string($0) },
            "unit": .string(unit.rawValue),
            "started": .string(timestamp(state.startedAt)),
            "duration": .number(Int(end.timeIntervalSince(state.startedAt))),
            "volume": .number(unit.fromKg(state.volumeKg)),
            "exercises": .array(state.exercises.map { encodeRun($0, unit: unit) }),
        ])
    }

    private static func encodeRun(_ run: ExerciseRun, unit: WeightUnit) -> JSONValue {
        .members([
            // The machine travels in the name, so a re-import lands in the same history.
            "name": .string(run.historyName),
            "replaced": run.replacedName.map { .string($0) },
            "skipped": run.logged.isEmpty ? .literal("true") : nil,
            "rest": .number(run.restSeconds),
            "notes": run.notes.map { .string($0) },
            "instructions": run.instructions.map { .string($0) },
            "loadStep": run.loadStepKg.map { .number(unit.fromKg($0)) },
            "repCap": run.repCap.map { .number($0) },
            "planned": run.planned.isEmpty ? nil : .array(run.planned.map { ProgramCodec.encodeSet($0, unit: unit) }),
            "performed": .array(run.logged.map { set in
                .members([
                    "reps": .number(set.reps),
                    "load": set.loadKg.map { .number(unit.fromKg($0)) },
                    "rir": set.rir.map { .number($0) },
                    "type": ProgramCodec.encodeType(set.type),
                    "at": .string(timestamp(set.completedAt)),
                ])
            }),
        ])
    }

    private static func timestamp(_ date: Date) -> String {
        date.formatted(Date.ISO8601FormatStyle(timeZoneSeparator: .colon, timeZone: .current))
    }

    // MARK: Decoding

    /// Everything stats and progression need lives in the performed sets; a workout with none is dropped.
    static func decode(_ input: String) throws(DecodeError) -> [WorkoutState] {
        guard let document = try JSONValue.extractObject(from: input) else { throw .notJSON }
        return try decode(document)
    }

    static func decode(_ document: JSONValue) throws(DecodeError) -> [WorkoutState] {
        let documents: [JSONValue]
        switch document["format"]?.text {
        case workoutFormatID: documents = [document]
        case historyFormatID: documents = document["workouts"]?.array ?? []
        default: throw .invalid("not a workout document")
        }
        var states: [WorkoutState] = []
        for item in documents {
            if let state = try decodeWorkout(item) { states.append(state) }
        }
        guard !states.isEmpty else { throw .empty }
        return states
    }

    private static func decodeWorkout(_ json: JSONValue) throws(DecodeError) -> WorkoutState? {
        guard let startedAt = parseDate(json["started"]?.text) else { return nil }
        let unit = ProgramCodec.parseUnit(json["unit"]?.text)
        var lastID = 0
        var runs: [ExerciseRun] = []
        for exercise in json["exercises"]?.array ?? [] {
            let (name, machine) = splitMachine(exercise["name"]?.text ?? "")
            var logged: [LoggedSet] = []
            for set in exercise["performed"]?.array ?? [] {
                guard let reps = set["reps"]?.int else { throw .invalid("a set of \"\(name)\" has no \"reps\"") }
                lastID += 1
                logged.append(LoggedSet(
                    id: lastID,
                    reps: reps,
                    loadKg: set["load"]?.double.map(unit.toKg),
                    rir: set["rir"]?.int,
                    type: ProgramCodec.parseSetType(set["type"]?.text),
                    completedAt: parseDate(set["at"]?.text) ?? startedAt
                ))
            }
            var planned: [SetPlan] = []
            for item in exercise["planned"]?.array ?? [] {
                var set = try ProgramCodec.decodeSet(item, unit: unit, exercise: name)
                set.type = ProgramCodec.parseSetType(item["type"]?.text)
                planned.append(set)
            }
            lastID += 1
            runs.append(ExerciseRun(
                id: lastID,
                name: name,
                planned: planned,
                targetSets: planned.isEmpty ? logged.count : planned.count,
                logged: logged,
                restSeconds: exercise["rest"]?.int ?? 0,
                notes: exercise["notes"]?.text,
                instructions: exercise["instructions"]?.text,
                loadStepKg: exercise["loadStep"]?.double.map { max(0, unit.toKg($0)) },
                repCap: exercise["repCap"]?.int,
                replacedName: exercise["replaced"]?.text,
                machine: machine,
                status: logged.isEmpty ? .skipped : .done
            ))
        }
        guard runs.contains(where: { !$0.logged.isEmpty }) else { return nil }
        return WorkoutState(
            programName: json["program"]?.text,
            sessionName: json["name"]?.text?.trimmed.nonEmpty ?? "Workout",
            startedAt: startedAt,
            exercises: runs,
            finishedAt: startedAt.addingTimeInterval(json["duration"]?.double ?? 0),
            lastID: lastID
        )
    }

    private static func parseDate(_ text: String?) -> Date? {
        guard let text = text?.trimmed else { return nil }
        return (try? Date(text, strategy: .iso8601)) ?? (try? Date(text, strategy: Date.ISO8601FormatStyle(includingFractionalSeconds: true)))
    }
}
