import SwiftUI

/// The whole workout, and the one place to change it: one row per exercise, one cell per set.
/// Tap an exercise to move to it (reopening it if finished), a logged cell to correct it.
struct OverviewSheet: View {
    /// Spare time offered as extra sets, in seconds.
    static let `extension` = 600

    @Environment(\.dismiss) private var dismiss

    let state: WorkoutState
    let onSelect: (Int) -> Void
    let onEditSet: (ExerciseRun, LoggedSet) -> Void
    let onAddSet: (Int) -> Void
    let onFinishExercise: (Int) -> Void
    let onSwap: () -> Void
    let onAddExercise: () -> Void
    let onExtend: () -> Void
    let onPair: (Int, Int) -> Void
    let onUnpair: (Int) -> Void

    var body: some View {
        NavigationStack {
            List {
                Section {
                    ForEach(state.exercises) { run in
                        row(run)
                    }
                } footer: {
                    Text(.overviewHint)
                }
                Section {
                    Button(.nextAddExercise, systemImage: "plus", action: onAddExercise)
                    if let current = state.current, let partner = state.upNext {
                        if current.pairedWith == partner.id {
                            Button(.overviewUnpair, systemImage: "repeat") { onUnpair(current.id) }
                        } else {
                            DetailButton(.overviewPair(partner.name), body: .overviewPairBody, systemImage: "repeat") {
                                onPair(current.id, partner.id)
                            }
                        }
                    }
                    // Offered only on request, never pushed: hidden once no exercise can take another set.
                    if state.extended(by: Self.extension) != state {
                        DetailButton(
                            .overviewExtend, body: .overviewExtendBody(Self.extension / 60),
                            systemImage: "clock.badge.plus", action: onExtend
                        )
                    }
                }
            }
            .navigationTitle(.sessionOverview)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { SheetCloseButton() }
        }
    }

    private func row(_ run: ExerciseRun) -> some View {
        let isCurrent = run.id == state.currentID
        return VStack(alignment: .leading, spacing: 10) {
            Button { leave { onSelect(run.id) } } label: {
                HStack {
                    Text(run.name)
                        .font(.headline)
                        .foregroundStyle(run.status == .skipped ? .secondary : .primary)
                    Spacer()
                    if let status = status(of: run) {
                        Text(status).font(.footnote).foregroundStyle(.secondary)
                    }
                    if isCurrent { Image(systemName: "play.fill").font(.footnote).foregroundStyle(.tint) }
                }
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(isCurrent ? .isSelected : [])
            SetCells(run: run, isCurrent: isCurrent) { onEditSet(run, $0) }
            if isCurrent { actions(run) }
        }
        .padding(.vertical, 6)
        .listRowBackground(isCurrent ? AnyView(Rectangle().fill(.background.secondary).overlay(.tint.opacity(0.14))) : nil)
    }

    private func actions(_ run: ExerciseRun) -> some View {
        HStack {
            Button(.overviewAddSet, systemImage: "plus") { leave { onAddSet(run.id) } }
                .accessibilityLabel(Text(.nextAddSet))
            if run.logged.isEmpty {
                Button(.overviewSkip, systemImage: "forward.end") { leave { onFinishExercise(run.id) } }
                    .accessibilityLabel(Text(.nextSkipExercise))
            } else {
                Button(.overviewFinish, systemImage: "checkmark") { leave { onFinishExercise(run.id) } }
                    .accessibilityLabel(Text(.nextFinishExercise))
            }
            Button(.overviewSwap, systemImage: "arrow.left.arrow.right", action: onSwap)
                .accessibilityLabel(Text(.nextSwap))
        }
        .buttonStyle(.bordered)
        .buttonBorderShape(.capsule)
        // A list aligns its icons in a wide column, which these small buttons have no room for.
        .labelReservedIconWidth(16)
        .labelIconToTitleSpacing(6)
        .lineLimit(1)
        .minimumScaleFactor(0.8)
    }

    private func status(of run: ExerciseRun) -> LocalizedStringResource? {
        if run.status == .skipped { return .nextSkipped }
        if run.pairedWith != nil { return .overviewPaired }
        return run.id == state.upNext?.id ? .sessionUpNext : nil
    }

    private func leave(_ action: () -> Void) {
        action()
        dismiss()
    }
}

private struct SetCells: View {
    @AppStorage(Preferences.unit) private var unit = WeightUnit.kg

    let run: ExerciseRun
    let isCurrent: Bool
    let onEdit: (LoggedSet) -> Void

    var body: some View {
        ScrollView(.horizontal) {
            HStack(spacing: 6) {
                ForEach(run.logged) { set in
                    Button { onEdit(set) } label: { SetCell(text: setLabel(set.reps, set.loadKg, unit)) }
                        .buttonStyle(.plain)
                        .accessibilityLabel(Text(run.label(of: set)))
                }
                ForEach(run.logged.count..<max(run.targetSets, run.logged.count), id: \.self) { index in
                    let isNext = index == run.logged.count
                    SetCell(text: isNext ? nextText : planText(run.planned[safe: index] ?? run.planned.last), status: isNext && isCurrent ? .next : .pending)
                }
            }
            .padding(1)
        }
        .scrollIndicators(.hidden)
    }

    private var nextText: String {
        let draft = run.nextDraft
        return text(draft.loadKg, run.needsReps ? run.nextPlan.reps?.label ?? "–" : "\(draft.reps)")
    }

    private func planText(_ plan: SetPlan?) -> String { text(plan?.loadKg, plan?.reps?.label ?? "–") }

    private func text(_ loadKg: Double?, _ reps: String) -> String {
        loadKg.map { "\(formatLoad($0, unit)) × \(reps)" } ?? reps
    }
}

/// A list action with one line saying what it does.
struct DetailButton: View {
    private let title: LocalizedStringResource
    private let detail: LocalizedStringResource
    private let systemImage: String
    private let action: () -> Void

    init(_ title: LocalizedStringResource, body: LocalizedStringResource, systemImage: String, action: @escaping () -> Void) {
        self.title = title
        detail = body
        self.systemImage = systemImage
        self.action = action
    }

    var body: some View {
        Button(action: action) {
            Label {
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                    Text(detail).font(.footnote).foregroundStyle(Color.secondary)
                }
            } icon: {
                Image(systemName: systemImage)
            }
        }
    }
}
