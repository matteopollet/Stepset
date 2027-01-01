import SwiftData
import SwiftUI

/// The workout in progress: one exercise, one next set, one big button.
struct SessionView: View {
    private enum Sheet: Identifiable {
        case overview, swap, addExercise, info
        case machine(ExerciseRun)
        case numpad(NumpadRequest)
        case sync(RoutineDeviation)

        var id: String {
            switch self {
            case .overview: "overview"
            case .swap: "swap"
            case .addExercise: "add"
            case .info: "info"
            case .machine: "machine"
            case .numpad(let request): "numpad-\(request.target)"
            case .sync: "sync"
            }
        }
    }

    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @Environment(WorkoutController.self) private var workout
    @Environment(Router.self) private var router
    @AppStorage(Preferences.keepScreenOn) private var keepScreenOn = true

    @State private var sheet: Sheet?
    @State private var isDiscarding = false
    @State private var isSavingFree = false
    @State private var programName = ""
    @State private var setsDone = 0
    /// What stays on screen while it slides away once the workout is over.
    @State private var ended: WorkoutState?

    var body: some View {
        NavigationStack {
            if let state = ended ?? workout.state { content(state) }
        }
        .sheet(item: $sheet, content: sheetContent)
        .sensoryFeedback(.success, trigger: setsDone)
        .onAppear { UIApplication.shared.isIdleTimerDisabled = keepScreenOn }
        .onDisappear { UIApplication.shared.isIdleTimerDisabled = false }
    }

    private func content(_ state: WorkoutState) -> some View {
        VStack(spacing: 14) {
            // The bar fills when a set is logged, so the tap visibly counts toward the session.
            ProgressView(value: Double(state.loggedSets.count), total: Double(max(1, state.totalPlannedSets)))
                .animation(.easeInOut(duration: 0.4), value: state.loggedSets.count)
                .accessibilityLabel(Text(.sessionOverview))
            if let run = state.current {
                ExerciseHeader(run: run, onInfo: { sheet = .info }, onMachine: { sheet = .machine(run) })
                SessionStage(run: run, rest: state.rest) { sheet = .numpad(.draft(of: run, field: $0)) }
            } else {
                ContentUnavailableView(
                    state.exercises.isEmpty ? .emptySessionTitle : .sessionAllDoneTitle,
                    systemImage: state.exercises.isEmpty ? "dumbbell" : "checkmark.circle",
                    description: Text(state.exercises.isEmpty ? .emptySessionBody : .sessionAllDoneBody)
                )
                if !state.exercises.isEmpty {
                    Button(.nextAddExercise, systemImage: "plus") { sheet = .addExercise }
                        .buttonStyle(.bordered)
                        .controlSize(.large)
                }
            }
            if let rest = state.rest, let run = state.exercise(rest.exerciseID), let set = run.logged.first(where: { $0.id == rest.setID }) {
                LoggedSetCorrection(
                    run: run, set: set, isOtherExercise: run.id != state.currentID,
                    onEdit: { sheet = .numpad(.correcting(set, of: run)) },
                    onOtherMachine: { sheet = .machine(run) }
                )
                .id(set.id)
                .transition(.opacity)
            }
            primaryButton(state)
        }
        .padding(.horizontal)
        .padding(.bottom, 8)
        .animation(.easeOut(duration: 0.22), value: state.rest?.setID)
        .toolbar { toolbar(state) }
        .navigationBarTitleDisplayMode(.inline)
        .confirmationDialog(.sessionDiscardTitle, isPresented: $isDiscarding, titleVisibility: .visible) {
            Button(.sessionDiscard, role: .destructive) {
                end {
                    workout.discard()
                    return nil
                }
            }
        } message: {
            Text(.sessionDiscardBody)
        }
        .alert(.saveFreeTitle, isPresented: $isSavingFree) {
            TextField(.programName, text: $programName)
            Button(.actionSave) { finishAsProgram(state) }.disabled(programName.trimmed.isEmpty)
            Button(.actionNoThanks) { finish() }
            Button(.actionCancel, role: .cancel) {}
        } message: {
            Text(.saveFreeBody)
        }
    }

    @ToolbarContentBuilder
    private func toolbar(_ state: WorkoutState) -> some ToolbarContent {
        ToolbarItem(placement: .cancellationAction) {
            Button(.navPrograms, systemImage: "chevron.down") { dismiss() }
        }
        ToolbarItem(placement: .principal) {
            VStack(spacing: 0) {
                Text(state.sessionName).font(.headline).lineLimit(1)
                TimelineView(.periodic(from: state.startedAt, by: 1)) { context in
                    Text(formatClock(Int(context.date.timeIntervalSince(state.startedAt))))
                        .font(.numeral(.footnote))
                        .foregroundStyle(.secondary)
                }
            }
        }
        ToolbarItemGroup(placement: .primaryAction) {
            Button(.sessionOverview, systemImage: "list.bullet") { sheet = .overview }
                .accessibilityIdentifier("overview")
            Menu(.actionMore, systemImage: "ellipsis") {
                Button(.sessionFinish, systemImage: "checkmark") { requestFinish(state) }
                Button(.sessionDiscard, systemImage: "trash", role: .destructive) { isDiscarding = true }
            }
            .accessibilityIdentifier("session-menu")
        }
    }

    private func primaryButton(_ state: WorkoutState) -> some View {
        Button {
            if let run = state.current {
                // An AMRAP set has no count to propose yet: ask for it, then log.
                if run.needsReps {
                    sheet = .numpad(.draft(of: run, field: .reps, completesSet: true))
                } else {
                    completeSet()
                }
            } else if state.exercises.isEmpty {
                sheet = .addExercise
            } else {
                requestFinish(state)
            }
        } label: {
            Group {
                if let run = state.current {
                    // During rest the label names the set it will log, so the tap is never ambiguous.
                    Label(state.rest == nil || run.nextPlan.type == .warmup ? .sessionSetDone : .sessionSetNDone(run.workingSets.count + 1), systemImage: "checkmark")
                } else if state.exercises.isEmpty {
                    Label(.nextAddExercise, systemImage: "plus")
                } else {
                    Text(.sessionFinish)
                }
            }
            .font(.title2.weight(.semibold))
            .frame(maxWidth: .infinity, minHeight: 72)
        }
        .buttonStyle(.borderedProminent)
        .buttonBorderShape(.capsule)
        .accessibilityIdentifier("primary")
    }

    // MARK: Sheets

    @ViewBuilder
    private func sheetContent(_ sheet: Sheet) -> some View {
        switch sheet {
        case .overview:
            if let state = workout.state { overview(state) }
        case .swap:
            if let run = workout.state?.current {
                SwapExerciseSheet(
                    currentName: run.name,
                    onOtherMachine: { self.sheet = .machine(run) },
                    onConfirm: { name in workout.update { $0.swappingExercise(run.id, for: name) } }
                )
            }
        case .addExercise:
            AddExerciseSheet { name, sets, reps in
                workout.update {
                    $0.addingExercise(named: name, sets: sets, reps: reps, restSeconds: Preferences.defaultRestSeconds)
                }
            }
        case .info:
            if let run = workout.state?.current {
                ExerciseInfoSheet(name: run.name, instructions: run.instructions, notes: run.notes)
            }
        case .machine(let run):
            MachineSheet(exercise: run.name, current: run.machine) { machine, historyNames in
                workout.update { $0.settingMachine(machine, for: run.id, knownHistoryNames: historyNames) }
            }
        case .numpad(let request):
            NumpadSheet(request: request, onConfirm: { apply(request, reps: $0, loadKg: $1, toRemaining: $2) }, onDelete: deletion(of: request))
        case .sync(let deviation):
            FinishSyncSheet(deviation: deviation) { choice in
                finish()
                context.sync(deviation, choice)
            }
        }
    }

    private func overview(_ state: WorkoutState) -> some View {
        OverviewSheet(
            state: state,
            onSelect: { id in workout.update { $0.selectingExercise(id) } },
            onEditSet: { run, set in sheet = .numpad(.correcting(set, of: run)) },
            onAddSet: { id in workout.update { $0.addingSet(to: id).selectingExercise(id) } },
            onFinishExercise: { id in workout.update { $0.finishingExercise(id) } },
            onSwap: { sheet = .swap },
            onAddExercise: { sheet = .addExercise },
            onExtend: { workout.update { $0.extended(by: OverviewSheet.extension) } },
            onPair: { first, second in workout.update { $0.pairing(first, with: second) } },
            onUnpair: { id in workout.update { $0.unpairing(id) } }
        )
    }

    private func apply(_ request: NumpadRequest, reps: Int, loadKg: Double?, toRemaining: Bool) {
        switch request.target {
        case .draft:
            workout.update { $0.updatingDraft(reps: reps, loadKg: loadKg, applyLoadToRemaining: toRemaining) }
            if request.completesSet, reps > 0 { completeSet() }
        case .logged(let exerciseID, let setID):
            workout.update { $0.editingSet(setID, of: exerciseID, reps: reps, loadKg: loadKg) }
        case .forgotten(let exerciseID):
            workout.update { $0.addingLoggedSet(to: exerciseID, reps: reps, loadKg: loadKg) }
        }
    }

    private func deletion(of request: NumpadRequest) -> (() -> Void)? {
        guard case .logged(let exerciseID, let setID) = request.target else { return nil }
        return { workout.update { $0.deletingSet(setID, of: exerciseID) } }
    }

    // MARK: Ending

    private func completeSet() {
        if workout.completeSet() { setsDone += 1 }
    }

    private func requestFinish(_ state: WorkoutState) {
        if workout.isFree, !state.loggedSets.isEmpty {
            // Named after its day, so it never reads like the "Free session" action that made it.
            programName = String(localized: .freeProgramName(state.startedAt.formatted(.dateTime.day().month(.wide))))
            isSavingFree = true
        } else if let deviation = context.deviation(of: state, programID: workout.programID) {
            sheet = .sync(deviation)
        } else {
            finish()
        }
    }

    private func finishAsProgram(_ state: WorkoutState) {
        let name = programName.trimmed
        var session = state.performedSession(plan: SessionPlan(name: name))
        session.name = name
        context.saveProgram(Program(name: name, sessions: [session]))
        finish()
    }

    private func finish() { end { workout.finish() } }

    private func end(_ close: () -> WorkoutRecord?) {
        ended = workout.state
        router.closeSession(showing: close())
    }
}
