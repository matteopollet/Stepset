import Charts
import SwiftData
import SwiftUI

/// A finished workout, still editable: a wrong set there would follow into every suggestion.
struct WorkoutDetailView: View {
    private enum Sheet: Identifiable {
        case numpad(NumpadRequest)
        case progress(ExerciseRun)
        case machine(ExerciseRun)

        var id: String {
            switch self {
            case .numpad(let request): "numpad-\(request.target)"
            case .progress(let run): "progress-\(run.id)"
            case .machine(let run): "machine-\(run.id)"
            }
        }
    }

    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @AppStorage(Preferences.unit) private var unit = WeightUnit.kg

    let record: WorkoutRecord

    @State private var sheet: Sheet?
    @State private var isDeleting = false
    @State private var outcomes: [Int: Outcome] = [:]

    var body: some View {
        if let state = record.state { content(state) }
    }

    private func content(_ state: WorkoutState) -> some View {
        List {
            Section {
                summary(state)
            }
            Section {
                WorkoutTimeline(state: state)
            } header: {
                Text(.historyTimeline)
            } footer: {
                Text(.historyTimelineHint)
            }
            Section {
                ForEach(state.performedExercises) { exerciseRow($0) }
            } header: {
                Text(.exercisesCount(state.performedExercises.count))
            } footer: {
                Text(.historyEditHint)
            }
        }
        .navigationTitle(state.sessionName)
        .navigationSubtitle(state.startedAt.formatted(date: .abbreviated, time: .shortened))
        .navigationBarTitleDisplayMode(.inline)
        .toolbar {
            ToolbarItemGroup(placement: .primaryAction) {
                ShareLink(file: .workout(state)) { Label(.shareWorkout, systemImage: "square.and.arrow.up") }
                Menu(.actionMore, systemImage: "ellipsis") {
                    Button(.deleteWorkout, systemImage: "trash", role: .destructive) { isDeleting = true }
                }
            }
        }
        .confirmationDialog(.deleteWorkoutTitle, isPresented: $isDeleting, titleVisibility: .visible) {
            Button(.actionDelete, role: .destructive) {
                dismiss()
                context.deleteWorkout(record)
            }
        } message: {
            Text(.deleteWorkoutBody)
        }
        .sheet(item: $sheet) { sheetContent($0, state) }
        .onChange(of: state, initial: true) { outcomes = context.outcomes(of: state) }
    }

    private func summary(_ state: WorkoutState) -> some View {
        VStack(alignment: .leading, spacing: 6) {
            Text([
                formatDuration(state.duration),
                formatVolume(state.volumeKg, unit),
                String(localized: .setsCount(state.loggedSets.count)),
            ].dotted)
            .font(.headline)
            // The end of the session is its peak: say what moved before the details.
            let records = outcomes.values.count { $0 == .record }
            let better = outcomes.count - records
            if !outcomes.isEmpty {
                Text([
                    records > 0 ? String(localized: .historyRecords(records)) : nil,
                    better > 0 ? String(localized: .historyImproved(better)) : nil,
                ].compactMap(\.self).dotted)
                .font(.headline)
                .foregroundStyle(.tint)
            }
        }
    }

    private func exerciseRow(_ run: ExerciseRun) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            Button { sheet = .progress(run) } label: {
                HStack {
                    Text(run.historyName).font(.headline)
                    if let outcome = outcomes[run.id] { OutcomeBadge(outcome: outcome, unit: unit) }
                    Spacer()
                    Image(systemName: "chevron.forward").font(.footnote.weight(.semibold)).foregroundStyle(.tertiary)
                }
                .contentShape(.rect)
            }
            ScrollView(.horizontal) {
                HStack(spacing: 6) {
                    ForEach(run.logged) { set in
                        Button { sheet = .numpad(.correcting(set, of: run)) } label: {
                            SetCell(text: setLabel(set.reps, set.loadKg, unit))
                        }
                        .accessibilityLabel(Text(run.label(of: set)))
                    }
                    Button { sheet = .numpad(.addingForgottenSet(to: run)) } label: {
                        SetCell(text: "+", status: .pending)
                    }
                    .accessibilityLabel(Text(.nextAddSet))
                }
                .padding(1)
            }
            .scrollIndicators(.hidden)
        }
        .buttonStyle(.plain)
        .padding(.vertical, 6)
    }

    @ViewBuilder
    private func sheetContent(_ sheet: Sheet, _ state: WorkoutState) -> some View {
        switch sheet {
        case .numpad(let request):
            NumpadSheet(request: request, onConfirm: { reps, loadKg, _ in
                switch request.target {
                case .logged(let exerciseID, let setID):
                    save(state.editingSet(setID, of: exerciseID, reps: reps, loadKg: loadKg))
                case .forgotten(let exerciseID):
                    save(state.addingLoggedSet(to: exerciseID, reps: reps, loadKg: loadKg))
                case .draft:
                    break
                }
            }, onDelete: deletion(of: request, in: state))
        case .progress(let run):
            ProgressSheet(name: run.historyName) { self.sheet = .machine(run) }
        case .machine(let run):
            MachineSheet(exercise: run.name, current: run.machine) { machine, _ in
                save(state.settingMachine(machine, for: run.id))
            }
        }
    }

    private func deletion(of request: NumpadRequest, in state: WorkoutState) -> (() -> Void)? {
        guard case .logged(let exerciseID, let setID) = request.target else { return nil }
        return { save(state.deletingSet(setID, of: exerciseID)) }
    }

    private func save(_ state: WorkoutState) { context.saveWorkout(record, state: state) }
}

/// "PR", or what beat last time: "+2.5 kg", "+1 rep".
private struct OutcomeBadge: View {
    let outcome: Outcome
    let unit: WeightUnit

    var body: some View {
        Group {
            switch outcome {
            case .record:
                Label(.outcomeRecord, systemImage: "trophy.fill")
                    .labelIconToTitleSpacing(4)
                    .foregroundStyle(.white)
                    .modifier(Capsuled(style: AnyShapeStyle(.tint)))
            case .better(let loadDeltaKg, let repsDelta):
                Text(loadDeltaKg > 0.01 ? "+\(loadWithUnit(loadDeltaKg, unit))" : String(localized: .statsRepsUp(repsDelta)))
                    .modifier(Capsuled(style: AnyShapeStyle(.tint.opacity(0.18))))
            }
        }
        .font(.caption.weight(.semibold))
        .fixedSize()
    }

    private struct Capsuled: ViewModifier {
        let style: AnyShapeStyle
        func body(content: Content) -> some View {
            content.padding(.horizontal, 8).padding(.vertical, 3).background(style, in: .capsule)
        }
    }
}

/// The workout on a time axis: each exercise is a block as long as it actually took, from the
/// end of the previous one to its last set; each set is a tick; gaps are rest.
private struct WorkoutTimeline: View {
    private struct Block: Identifiable {
        let id: Int
        let name: String
        let start: Date
        let end: Date
        let sets: [Date]
        let color: Color
    }

    let state: WorkoutState

    private var blocks: [Block] {
        let colors: [Color] = [.accentColor, .orange, .teal]
        var previousEnd = state.startedAt
        return state.performedExercises
            .map { ($0, $0.logged.map(\.completedAt).sorted()) }
            .sorted { $0.1[0] < $1.1[0] }
            .enumerated()
            .map { index, entry in
                let (run, sets) = entry
                let start = max(previousEnd, sets[0].addingTimeInterval(-60))
                let end = max(sets[sets.count - 1], start.addingTimeInterval(15))
                previousEnd = end
                return Block(id: run.id, name: run.name, start: start, end: end, sets: sets, color: colors[index % colors.count])
            }
    }

    var body: some View {
        let blocks = blocks
        let end = max(state.finishedAt ?? state.startedAt, blocks.last?.end ?? state.startedAt.addingTimeInterval(60))
        Chart(blocks) { block in
            RectangleMark(xStart: .value("", block.start), xEnd: .value("", block.end))
                .foregroundStyle(block.color.opacity(0.28))
                .cornerRadius(8)
                .accessibilityLabel(block.name)
                .accessibilityValue(formatDuration(block.end.timeIntervalSince(block.start)))
            ForEach(block.sets, id: \.self) { date in
                RuleMark(x: .value("", date), yStart: 10, yEnd: 46)
                    .foregroundStyle(block.color)
                    .lineStyle(StrokeStyle(lineWidth: 3, lineCap: .round))
                    .accessibilityHidden(true)
            }
        }
        .chartXScale(domain: state.startedAt...end)
        .chartYAxis(.hidden)
        .chartXAxis { AxisMarks(values: .automatic(desiredCount: 4)) { AxisValueLabel(format: .dateTime.hour().minute()) } }
        .frame(height: 76)
    }
}
