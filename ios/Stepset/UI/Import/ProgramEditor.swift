import SwiftData
import SwiftUI

/// Checks an imported program, edits a saved one, or writes one by hand.
struct ProgramEditor: View {
    enum Mode {
        case review, create
        case edit(ProgramRecord)

        var record: ProgramRecord? { if case .edit(let record) = self { record } else { nil } }

        var title: LocalizedStringResource {
            switch self {
            case .review: .reviewTitle
            case .create: .newProgramTitle
            case .edit: .editProgramTitle
            }
        }
    }

    /// The exercise open in the form; a nil index means a new one.
    private struct Editing: Identifiable {
        let session: Int
        let index: Int?
        var id: [Int?] { [session, index] }
    }

    @Environment(\.modelContext) private var context
    @Environment(Router.self) private var router
    @AppStorage(Preferences.unit) private var unit = WeightUnit.kg

    @State var program: Program
    let mode: Mode

    @State private var editing: Editing?
    @State private var conflict: ProgramRecord?

    var body: some View {
        Form {
            Section {
                TextField(.programName, text: $program.name).textInputAutocapitalization(.sentences)
            } header: {
                Text(.programName)
            } footer: {
                if case .create = mode { Text(.createBody) } else { Text(.reviewBody) }
            }
            ForEach(program.sessions.indices, id: \.self) { index in sessionSection(index) }
            Section {
                Button(.sessionAdd, systemImage: "plus") {
                    let letter = String(UnicodeScalar(UInt8(65 + program.sessions.count % 26)))
                    program.sessions = program.sessions.addingSession(named: String(localized: .newSessionName(letter)))
                }
            }
        }
        .navigationTitle(mode.title)
        .navigationBarTitleDisplayMode(.inline)
        .bottomButton(.reviewSave, isEnabled: program.sessions.contains { !$0.exercises.isEmpty }) {
            let key = exerciseKey(program.name)
            if mode.record == nil, let existing = context.programs.first(where: { exerciseKey($0.name) == key }) {
                conflict = existing
            } else {
                save(replacing: mode.record)
            }
        }
        .sheet(item: $editing, content: exerciseForm)
        .alert(
            .replaceProgramTitle(conflict?.name ?? ""), isPresented: $conflict.isPresent, presenting: conflict
        ) { existing in
            Button(.actionUpdate) { save(replacing: existing) }
            Button(.actionSaveNew) { save(replacing: nil) }
            Button(.actionCancel, role: .cancel) {}
        } message: { _ in
            Text(.replaceProgramBody)
        }
    }

    private func sessionSection(_ sessionIndex: Int) -> some View {
        let session = program.sessions[sessionIndex]
        return Section {
            TextField(.sessionName, text: $program.sessions[sessionIndex].name).font(.headline)
            ForEach(Array(session.exercises.enumerated()), id: \.offset) { index, exercise in
                Button { editing = Editing(session: sessionIndex, index: index) } label: {
                    HStack {
                        VStack(alignment: .leading, spacing: 2) {
                            Text(exercise.name).foregroundStyle(Color.primary)
                            Text(session.summary(of: index, unit: unit)).font(.subheadline).foregroundStyle(Color.secondary)
                        }
                        Spacer()
                        Image(systemName: "chevron.forward").font(.footnote.weight(.semibold)).foregroundStyle(Color(.tertiaryLabel))
                    }
                }
            }
            .onDelete { program.sessions[sessionIndex].exercises.remove(atOffsets: $0) }
            Button(.nextAddExercise, systemImage: "plus") { editing = Editing(session: sessionIndex, index: nil) }
                .accessibilityIdentifier("add-exercise-\(sessionIndex)")
        } header: {
            Text(.sessionName)
        }
    }

    private func exerciseForm(_ target: Editing) -> some View {
        let exercises = program.sessions[target.session].exercises
        return ExerciseForm(
            exercise: target.index.map { exercises[$0] },
            unit: unit,
            canAlternate: target.index.map { $0 + 1 < exercises.count } ?? false
        ) { result in
            switch (target.index, result) {
            case (let index?, let exercise?): program.sessions[target.session].exercises[index] = exercise
            case (let index?, nil): program.sessions[target.session].exercises.remove(at: index)
            case (nil, let exercise?): program.sessions[target.session].exercises.append(exercise)
            case (nil, nil): break
            }
        }
    }

    private func save(replacing existing: ProgramRecord?) {
        var cleaned = program
        cleaned.name = program.name.trimmed.nonEmpty ?? String(localized: .newProgramName)
        cleaned.sessions.removeAll { $0.exercises.isEmpty }
        router.showProgram(context.saveProgram(cleaned, replacing: existing))
    }
}
