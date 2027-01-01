import Foundation

enum DecodeError: Error, Hashable, Sendable {
    /// No JSON object could be found in the input.
    case notJSON
    /// The document does not match the format.
    case invalid(String)
    /// The document declares a newer version than this app understands.
    case unsupportedVersion(Int)
    case empty
}

/// Reads and writes the Stepset portable program format (see `docs/format.md`). Forgiving on
/// input, so programs written by people or AI assistants import cleanly; the output is always
/// the canonical, explicit form.
enum ProgramCodec {
    static let formatID = "stepset.program"
    static let version = 1

    static func decode(_ input: String) throws(DecodeError) -> Program {
        guard let document = try JSONValue.extractObject(from: input) else { throw .notJSON }
        return try decode(document)
    }

    static func decode(_ document: JSONValue) throws(DecodeError) -> Program {
        if let version = document["version"]?.int, version > Self.version { throw .unsupportedVersion(version) }
        guard let name = document["name"]?.text else { throw .invalid("\"name\" is missing") }
        guard let sessions = document["sessions"]?.array else { throw .invalid("\"sessions\" is missing") }
        let unit = parseUnit(document["unit"]?.text)
        var program = Program(name: name.trimmed.nonEmpty ?? "Program", sessions: [])
        for session in sessions {
            guard let name = session["name"]?.text else { throw .invalid("a session has no \"name\"") }
            guard let exercises = session["exercises"]?.array else { throw .invalid("\"\(name)\" has no \"exercises\"") }
            var plan = SessionPlan(name: name.trimmed)
            for exercise in exercises { plan.exercises.append(try decodeExercise(exercise, unit: unit)) }
            program.sessions.append(plan)
        }
        guard program.sessions.contains(where: { !$0.exercises.isEmpty }) else { throw .empty }
        return program
    }

    static func encode(_ program: Program, unit: WeightUnit = .kg) -> String {
        document(for: program, unit: unit).formatted()
    }

    static func document(for program: Program, unit: WeightUnit) -> JSONValue {
        .members([
            "format": .string(formatID),
            "version": .number(version),
            "name": .string(program.name),
            "unit": .string(unit.rawValue),
            "sessions": .array(program.sessions.map { session in
                .members([
                    "name": .string(session.name),
                    "exercises": .array(session.exercises.map { encodeExercise($0, unit: unit) }),
                ])
            }),
        ])
    }

    // MARK: Decoding

    private static func decodeExercise(_ json: JSONValue, unit: WeightUnit) throws(DecodeError) -> ExercisePlan {
        guard let name = json["name"]?.text?.trimmed else { throw .invalid("an exercise has no \"name\"") }
        let defaults = try decodeSet(json, unit: unit, exercise: name)
        var sets = [defaults]
        if let raw = json["sets"] {
            if let items = raw.array {
                sets = []
                for item in items where item.isObject {
                    var set = try decodeSet(item, unit: unit, exercise: name)
                    set.reps = set.reps ?? defaults.reps
                    set.loadKg = set.loadKg ?? defaults.loadKg
                    set.rir = set.rir ?? defaults.rir
                    set.rpe = set.rpe ?? defaults.rpe
                    set.type = parseSetType(item["type"]?.text)
                    sets.append(set)
                }
                if sets.isEmpty { sets = [defaults] }
            } else if let count = raw.int {
                guard (1...50).contains(count) else { throw .invalid("\"\(name)\" has \(count) sets") }
                sets = Array(repeating: defaults, count: count)
            } else {
                throw .invalid("\"sets\" of \"\(name)\" must be a number or a list")
            }
        }
        return ExercisePlan(
            name: name,
            sets: sets,
            restSeconds: parseRest(json["rest"]),
            notes: json["notes"]?.text?.trimmed.nonEmpty,
            instructions: parseInstructions(json["instructions"]),
            loadStepKg: try number(json, "loadStep", exercise: name).map { max(0, unit.toKg($0)) },
            repCap: json["repCap"]?.int,
            alternateWithNext: json["alternateWithNext"]?.bool ?? false
        )
    }

    /// The values a set shares with its exercise; the set type is never inherited.
    static func decodeSet(_ json: JSONValue, unit: WeightUnit, exercise: String) throws(DecodeError) -> SetPlan {
        SetPlan(
            reps: try parseReps(json["reps"]),
            loadKg: try number(json, "load", exercise: exercise).map(unit.toKg),
            rir: try number(json, "rir", exercise: exercise).map { Int($0.rounded()) },
            rpe: try number(json, "rpe", exercise: exercise)
        )
    }

    private static func number(_ json: JSONValue, _ key: String, exercise: String) throws(DecodeError) -> Double? {
        guard let value = json[key] else { return nil }
        guard let number = value.double, abs(number) < 100_000 else { throw .invalid("\"\(key)\" of \"\(exercise)\" must be a number") }
        return number
    }

    /// Instructions come as a string or as a list of steps; a list joins into lines.
    private static func parseInstructions(_ value: JSONValue?) -> String? {
        let lines = value?.array?.compactMap { $0.text?.trimmed.nonEmpty }.joined(separator: "\n")
        return (lines ?? value?.text)?.trimmed.nonEmpty
    }

    static func parseReps(_ value: JSONValue?) throws(DecodeError) -> RepTarget? {
        guard let value else { return nil }
        guard let text = value.text?.trimmed.lowercased() else { throw .invalid("Unreadable reps") }
        if text.isEmpty { return nil }
        if text == "amrap" || text == "max" { return .amrap() }
        // Four digits is already far beyond any rep count, and keeps `Int` safe.
        if let count = value.int, (0...9_999).contains(count) { return RepTarget(count) }
        if let match = text.wholeMatch(of: /(\d{1,4})\s*(?:-|–|to|à)\s*(\d{1,4})/), let a = Int(match.1), let b = Int(match.2) {
            return RepTarget(min(a, b), max(a, b))
        }
        if let match = text.wholeMatch(of: /(\d{1,4})\s*\+/), let count = Int(match.1) { return .amrap(count) }
        throw .invalid("Unreadable reps \"\(text)\"")
    }

    static func parseRest(_ value: JSONValue?) -> Int? {
        if let seconds = value?.int { return seconds }
        guard let text = value?.text?.trimmed.lowercased().nonEmpty else { return nil }
        if let match = text.wholeMatch(of: /(\d{1,4}):(\d{1,2})/), let minutes = Int(match.1), let seconds = Int(match.2) {
            return minutes * 60 + seconds
        }
        guard let match = text.wholeMatch(of: /(?:(\d{1,4})\s*(?:min|mn|m)\s*)?(?:(\d{1,5})\s*(?:s|sec|secs|seconds)?)?/) else { return nil }
        let total = (match.1.flatMap { Int($0) } ?? 0) * 60 + (match.2.flatMap { Int($0) } ?? 0)
        return total > 0 ? total : nil
    }

    static func parseUnit(_ unit: String?) -> WeightUnit {
        ["lb", "lbs", "pound", "pounds"].contains(unit?.trimmed.lowercased()) ? .lb : .kg
    }

    static func parseSetType(_ type: String?) -> SetType {
        switch type?.trimmed.lowercased() {
        case "warmup", "warm-up", "warm up", "echauffement", "échauffement": .warmup
        case "drop", "dropset", "drop set": .drop
        case "failure", "echec", "échec": .failure
        default: .normal
        }
    }

    // MARK: Encoding

    private static func encodeExercise(_ exercise: ExercisePlan, unit: WeightUnit) -> JSONValue {
        let first = exercise.sets.first ?? SetPlan()
        // Identical sets collapse into a count that shares the exercise-level values.
        let shared = first.type == .normal && exercise.sets.allSatisfy { $0 == first } ? first : nil
        return .members([
            "name": .string(exercise.name),
            "sets": shared == nil ? .array(exercise.sets.map { encodeSet($0, unit: unit) }) : .number(max(1, exercise.sets.count)),
            "reps": shared?.reps.map(encodeReps),
            "load": shared?.loadKg.map { .number(unit.fromKg($0)) },
            "rir": shared?.rir.map { .number($0) },
            "rpe": shared?.rpe.map { .number($0) },
            "rest": exercise.restSeconds.map { .number($0) },
            "notes": exercise.notes.map { .string($0) },
            "instructions": exercise.instructions.map { .string($0) },
            "loadStep": exercise.loadStepKg.map { .number(unit.fromKg($0)) },
            "repCap": exercise.repCap.map { .number($0) },
            "alternateWithNext": exercise.alternateWithNext ? .literal("true") : nil,
        ])
    }

    /// One planned set in the shared wire shape, also used by the workout export.
    static func encodeSet(_ set: SetPlan, unit: WeightUnit) -> JSONValue {
        .members([
            "reps": set.reps.map(encodeReps),
            "load": set.loadKg.map { .number(unit.fromKg($0)) },
            "rir": set.rir.map { .number($0) },
            "rpe": set.rpe.map { .number($0) },
            "type": encodeType(set.type),
        ])
    }

    static func encodeType(_ type: SetType) -> JSONValue? { type == .normal ? nil : .string(type.rawValue) }

    private static func encodeReps(_ target: RepTarget) -> JSONValue {
        target.isAmrap || target.isRange ? .string(target.notation) : .number(target.min)
    }
}

extension RepTarget {
    /// The format's own notation: "10", "8-10", "AMRAP" or "15+".
    var notation: String {
        if isAmrap { return min > 0 ? "\(min)+" : "AMRAP" }
        return isRange ? "\(min)-\(max)" : "\(min)"
    }
}
