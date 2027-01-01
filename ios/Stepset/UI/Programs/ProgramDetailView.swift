import SwiftData
import SwiftUI

struct ProgramDetailView: View {
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @Environment(Router.self) private var router
    @AppStorage(Preferences.routineProgram) private var pinnedRoutine: String?

    let record: ProgramRecord

    @State private var isDeleting = false
    @State private var isNaming = false
    @State private var newName = ""
    @State private var info: ExercisePlan?

    var body: some View {
        let program = record.program
        let isRoutine = pinnedRoutine == record.id.uuidString
        List {
            ForEach(Array(program.sessions.enumerated()), id: \.offset) { index, session in
                SessionSection(record: record, sessions: program.sessions, index: index, info: $info)
            }
            Section {
                Button(.sessionAdd, systemImage: "plus") {
                    newName = ""
                    isNaming = true
                }
            }
        }
        .navigationTitle(program.name)
        .navigationSubtitle(Text(.sessionsCount(program.sessions.count)))
        .toolbar {
            ToolbarItemGroup(placement: .primaryAction) {
                ShareLink(file: .program(program)) { Label(.actionExport, systemImage: "square.and.arrow.up") }
                Menu(.actionMore, systemImage: "ellipsis") {
                    Button(isRoutine ? .routineUnset : .routineSet, systemImage: "arrow.triangle.2.circlepath") {
                        pinnedRoutine = isRoutine ? nil : record.id.uuidString
                    }
                    Button(.editProgramTitle, systemImage: "pencil") { router.importRequest = .edit(record) }
                    Button(.actionDeleteProgram, systemImage: "trash", role: .destructive) { isDeleting = true }
                }
            }
        }
        .confirmationDialog(.deleteProgramTitle(program.name), isPresented: $isDeleting, titleVisibility: .visible) {
            Button(.actionDelete, role: .destructive) {
                dismiss()
                context.deleteProgram(record)
            }
        } message: {
            Text(.deleteProgramBody)
        }
        .nameAlert(.sessionAdd, field: .sessionName, isPresented: $isNaming, name: $newName) { name in
            context.editSessions(of: record) { $0.addingSession(named: name) }
        }
        .sheet(item: $info) { ExerciseInfoSheet(name: $0.name, instructions: $0.instructions, notes: $0.notes) }
    }
}

extension ExercisePlan: Identifiable {
    var id: Self { self }
}

private struct SessionSection: View {
    @Environment(\.modelContext) private var context
    @Environment(WorkoutController.self) private var workout
    @Environment(Router.self) private var router
    @AppStorage(Preferences.unit) private var unit = WeightUnit.kg

    let record: ProgramRecord
    let sessions: [SessionPlan]
    let index: Int
    @Binding var info: ExercisePlan?

    @State private var isRenaming = false
    @State private var isDeleting = false
    @State private var name = ""

    private var session: SessionPlan { sessions[index] }
    /// The last session with exercises stays: without it the program could not be started.
    private var canDelete: Bool { sessions.removingSession(at: index).contains { !$0.exercises.isEmpty } }

    var body: some View {
        Section {
            ForEach(Array(session.exercises.enumerated()), id: \.offset) { index, exercise in
                HStack {
                    VStack(alignment: .leading, spacing: 2) {
                        Text(exercise.name)
                        Text([session.summary(of: index, unit: unit), exercise.notes].compactMap(\.self).joined(separator: "\n"))
                            .font(.subheadline)
                            .foregroundStyle(.secondary)
                            .lineLimit(3)
                    }
                    Spacer()
                    if exercise.instructions != nil {
                        Button(.exerciseInfo, systemImage: "info.circle") { info = exercise }
                            .labelStyle(.iconOnly)
                            .buttonStyle(.borderless)
                    }
                }
            }
        } header: {
            HStack {
                VStack(alignment: .leading) {
                    Text(session.name).font(.title3.weight(.semibold)).foregroundStyle(Color.primary)
                    Text(.exercisesCount(session.exercises.count)).font(.subheadline)
                }
                Spacer()
                Menu(.actionMore, systemImage: "ellipsis") {
                    Button(.sessionRename, systemImage: "pencil") {
                        name = session.name
                        isRenaming = true
                    }
                    Button(.sessionDuplicate, systemImage: "plus.square.on.square") {
                        context.editSessions(of: record) { $0.duplicatingSession(at: index) }
                    }
                    if canDelete {
                        Button(.sessionDelete, systemImage: "trash", role: .destructive) { isDeleting = true }
                    }
                }
                .labelStyle(.iconOnly)
                .frame(minWidth: 44, minHeight: 44)
                Button(.actionStart, systemImage: "play.fill") {
                    router.start(session, of: record, with: workout)
                }
                .buttonStyle(.borderedProminent)
                .buttonBorderShape(.capsule)
                .disabled(session.exercises.isEmpty)
                .accessibilityIdentifier("start-\(index)")
            }
            .textCase(nil)
        }
        .nameAlert(.sessionRename, field: .sessionName, isPresented: $isRenaming, name: $name) { name in
            context.editSessions(of: record) { $0.renamingSession(at: index, to: name) }
        }
        .confirmationDialog(.sessionDeleteTitle(session.name), isPresented: $isDeleting, titleVisibility: .visible) {
            Button(.actionDelete, role: .destructive) {
                context.editSessions(of: record) { $0.removingSession(at: index) }
            }
        } message: {
            Text(.sessionDeleteBody)
        }
    }
}
