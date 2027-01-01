import SwiftData
import SwiftUI
import UniformTypeIdentifiers

/// Adds a program (or a shared history): text or a file, then a review, then saved. Nothing is
/// written before the user confirms.
struct ImportView: View {
    private enum Step: Hashable {
        case review(Program)
        case create(Program)
        case history([WorkoutState])
    }

    let request: Router.ImportRequest

    @State private var path: [Step] = []
    @State private var text = ""
    @State private var error: LocalizedStringResource?
    @State private var isPickingFile = false
    @State private var promptCopies = 0

    var body: some View {
        if case .edit(let record) = request {
            NavigationStack {
                ProgramEditor(program: record.program, mode: .edit(record)).toolbar { SheetCloseButton() }
            }
        } else {
            NavigationStack(path: $path) {
                form
                    .navigationTitle(.importTitle)
                    .navigationBarTitleDisplayMode(.inline)
                    .toolbar { SheetCloseButton() }
                    .navigationDestination(for: Step.self) { step in
                        switch step {
                        case .review(let program): ProgramEditor(program: program, mode: .review)
                        case .create(let program): ProgramEditor(program: program, mode: .create)
                        case .history(let states): HistoryImportView(states: states)
                        }
                    }
            }
            .onAppear {
                if case .text(let shared) = request, text.isEmpty { read(shared) }
            }
        }
    }

    private var form: some View {
        Form {
            Section {
                VStack(alignment: .leading, spacing: 8) {
                    Label(.importAiTitle, systemImage: "sparkles").font(.headline)
                    Text(.importAiBody).font(.subheadline).foregroundStyle(.secondary)
                }
                Button(
                    promptCopies == 0 ? .importCopyPrompt : .importPromptCopied,
                    systemImage: promptCopies == 0 ? "doc.on.doc" : "checkmark"
                ) {
                    UIPasteboard.general.string = String(localized: .aiPromptText(ExamplePrograms.promptExample))
                    promptCopies += 1
                }
                .sensoryFeedback(.success, trigger: promptCopies)
            }
            Section {
                TextField(.importPasteHint, text: $text, axis: .vertical)
                    .lineLimit(5...12)
                    .font(.footnote.monospaced())
                    .autocorrectionDisabled()
                    .textInputAutocapitalization(.never)
                    .accessibilityIdentifier("import-text")
                    .onChange(of: text) { error = nil }
                HStack {
                    // The system button pastes without asking for permission.
                    PasteButton(payloadType: String.self) { strings in
                        read(strings.joined(separator: "\n"))
                    }
                    Spacer()
                    Button(.importRead) { read(text) }
                        .buttonStyle(.borderedProminent)
                        .disabled(text.trimmed.isEmpty)
                        .accessibilityIdentifier("import-read")
                }
                .buttonBorderShape(.capsule)
            } footer: {
                if let error { Text(error).foregroundStyle(.red) }
            }
            Section {
                Button(.importOpenFile, systemImage: "folder") { isPickingFile = true }
                DetailButton(.createByHand, body: .createByHandBody, systemImage: "square.and.pencil") {
                    let session = SessionPlan(name: String(localized: .newSessionName("A")))
                    path = [.create(Program(name: String(localized: .newProgramName), sessions: [session]))]
                }
            }
        }
        .fileImporter(isPresented: $isPickingFile, allowedContentTypes: [.json, .plainText]) { result in
            do {
                read(try result.get().readUserFile())
            } catch {
                self.error = .importErrorFile
            }
        }
    }

    private func read(_ input: String) {
        text = input
        do {
            path = [.review(try ProgramCodec.decode(input))]
        } catch {
            if let states = try? WorkoutCodec.decode(input) {
                path = [.history(states)]
            } else {
                // After the field's own change handler, which clears the previous error.
                Task { self.error = error.message }
            }
        }
    }
}

private extension DecodeError {
    var message: LocalizedStringResource {
        switch self {
        case .notJSON: .importErrorNotJson
        case .empty: .importErrorEmpty
        case .invalid(let detail): .importErrorInvalid(detail)
        case .unsupportedVersion(let version): .importErrorVersion(version)
        }
    }
}

/// A history document: what it holds, then how many workouts were new.
private struct HistoryImportView: View {
    @Environment(\.modelContext) private var context
    @Environment(Router.self) private var router
    @State private var added: Int?

    let states: [WorkoutState]

    var body: some View {
        List {
            Section {
                ForEach(Array(states.enumerated()), id: \.offset) { _, state in
                    VStack(alignment: .leading, spacing: 2) {
                        Text([state.sessionName, state.programName].compactMap(\.self).dotted).font(.headline)
                        Text([
                            state.startedAt.formatted(date: .abbreviated, time: .omitted),
                            String(localized: .setsCount(state.loggedSets.count)),
                        ].dotted)
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                    }
                }
            } header: {
                Group {
                    if let added {
                        Text(.importHistoryDone(added))
                    } else {
                        Text(.importHistoryBody(states.count, states.reduce(0) { $0 + $1.loggedSets.count }))
                    }
                }
                .textCase(nil)
            }
        }
        .navigationTitle(.importHistoryTitle)
        .bottomButton(added == nil ? .importHistoryAction : .actionDone) {
            if added == nil { added = context.importWorkouts(states) } else { router.importRequest = nil }
        }
    }
}

extension View {
    /// The one action that ends a step, within thumb reach.
    func bottomButton(_ title: LocalizedStringResource, isEnabled: Bool = true, action: @escaping () -> Void) -> some View {
        safeAreaBar(edge: .bottom) {
            Button(action: action) {
                Text(title).font(.headline).frame(maxWidth: .infinity, minHeight: 32)
            }
            .buttonStyle(.borderedProminent)
            .controlSize(.large)
            .disabled(!isEnabled)
            .padding(.horizontal)
            .padding(.bottom, 8)
            .accessibilityIdentifier("bottom-action")
        }
    }
}
