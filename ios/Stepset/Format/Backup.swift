import Foundation

/// One file with every program and the whole history. It wraps the two public formats as they
/// are, so a backup stays readable, its parts are importable alone, and it moves between the
/// Android and iOS apps.
struct Backup: Sendable {
    static let formatID = "stepset.backup"

    var programs: [Program]
    var workouts: [WorkoutState]

    func encode(unit: WeightUnit) -> String {
        JSONValue.members([
            "format": .string(Self.formatID),
            "version": .number(1),
            "programs": .array(programs.map { ProgramCodec.document(for: $0, unit: unit) }),
            "history": WorkoutCodec.historyDocument(for: workouts, unit: unit),
        ]).formatted()
    }

    /// Nil when `input` is not a Stepset backup. A part that fails to decode is skipped, not fatal.
    static func decode(_ input: String) -> Backup? {
        guard let document = try? JSONValue.extractObject(from: input), document["format"]?.text == formatID else { return nil }
        return Backup(
            programs: (document["programs"]?.array ?? []).compactMap { try? ProgramCodec.decode($0) },
            workouts: document["history"].flatMap { try? WorkoutCodec.decode($0) } ?? []
        )
    }
}
