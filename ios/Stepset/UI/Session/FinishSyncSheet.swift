import SwiftUI

/// The workout ran differently from the routine: offer to write the performed exercises back
/// into the session, save them as a new session, or leave the routine untouched.
struct FinishSyncSheet: View {
    let deviation: RoutineDeviation
    let onChoice: (SyncChoice) -> Void

    var body: some View {
        NavigationStack {
            List {
                Section {
                    ForEach(deviation.diff.added, id: \.self) { Label($0, systemImage: "plus") }
                    ForEach(deviation.diff.removed, id: \.self) { name in
                        Label(name, systemImage: "minus").foregroundStyle(.secondary)
                    }
                    if deviation.diff.reordered { Label(.finishSyncReordered, systemImage: "arrow.up.arrow.down") }
                } header: {
                    Text(.finishSyncTitle(deviation.plan.name))
                        .font(.title3.weight(.semibold))
                        .foregroundStyle(Color.primary)
                        .textCase(nil)
                }
                Section {
                    Button(.finishSyncUpdate(deviation.plan.name), systemImage: "arrow.triangle.2.circlepath") { onChoice(.update) }
                    Button(.finishSyncNew, systemImage: "doc.badge.plus") { onChoice(.saveAsNew) }
                    Button(.finishSyncKeep(deviation.plan.name), systemImage: "xmark") { onChoice(.keep) }
                }
            }
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { SheetCloseButton() }
        }
        .presentationDetents([.medium, .large])
    }
}
