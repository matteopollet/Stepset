import SwiftData
import SwiftUI
import UniformTypeIdentifiers

/// A document handed to the share sheet or saved to Files, written only when it is needed.
struct JSONFile: Transferable, Sendable {
    let name: String
    let content: @MainActor @Sendable () -> String

    static var transferRepresentation: some TransferRepresentation {
        DataRepresentation(exportedContentType: .json) { Data(await $0.content().utf8) }
            .suggestedFileName { "\($0.name).json" }
    }

    static func program(_ program: Program) -> JSONFile {
        JSONFile(name: program.name) { ProgramCodec.encode(program, unit: Preferences.currentUnit) }
    }

    @MainActor static func workout(_ state: WorkoutState) -> JSONFile {
        JSONFile(name: state.sessionName) { WorkoutCodec.encode(state, unit: Preferences.currentUnit) }
    }

    @MainActor static func history(_ workouts: [WorkoutRecord]) -> JSONFile {
        JSONFile(name: String(localized: .navHistory)) {
            WorkoutCodec.encodeHistory(workouts.compactMap(\.state), unit: Preferences.currentUnit)
        }
    }
}

extension ShareLink where PreviewImage == Never, PreviewIcon == Never, Data == CollectionOfOne<JSONFile> {
    init(file: JSONFile, @ViewBuilder label: () -> Label) {
        self.init(item: file, preview: SharePreview(file.name), label: label)
    }
}

extension URL {
    /// Reads a text file picked by the user or opened from another app.
    func readUserFile() throws -> String {
        let scoped = startAccessingSecurityScopedResource()
        defer { if scoped { stopAccessingSecurityScopedResource() } }
        return try String(contentsOf: self, encoding: .utf8)
    }
}
