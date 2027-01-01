import SwiftUI

/// The exercise being done, where it stands in its plan, and what the plan's jargon means.
struct ExerciseHeader: View {
    @AppStorage(Preferences.unit) private var unit = WeightUnit.kg
    @State private var isExplaining = false

    let run: ExerciseRun
    let onInfo: () -> Void
    let onMachine: () -> Void

    var body: some View {
        VStack(alignment: .leading, spacing: 4) {
            HStack(alignment: .firstTextBaseline) {
                Text(run.name)
                    .font(.title.weight(.bold))
                    .lineLimit(2)
                    .minimumScaleFactor(0.7)
                    .contentTransition(.opacity)
                    .animation(.easeOut(duration: 0.22), value: run.name)
                    .accessibilityAddTraits(.isHeader)
                    .accessibilityIdentifier("exercise-name")
                Spacer()
                if run.instructions != nil || run.notes != nil {
                    Button(.exerciseInfo, systemImage: "info.circle", action: onInfo)
                        .labelStyle(.iconOnly)
                        .font(.title2)
                }
            }
            if terms.isEmpty {
                planLine
            } else {
                Button { isExplaining = true } label: {
                    HStack(spacing: 6) {
                        planLine
                        Image(systemName: "questionmark.circle").foregroundStyle(.secondary).font(.footnote)
                    }
                }
                .buttonStyle(.plain)
                .accessibilityHint(Text(.termsTitle))
                .popover(isPresented: $isExplaining) {
                    VStack(alignment: .leading, spacing: 10) {
                        Text(.termsTitle).font(.headline)
                        ForEach(terms, id: \.self) { Text($0).font(.subheadline) }
                    }
                    .fixedSize(horizontal: false, vertical: true)
                    .frame(width: 300, alignment: .leading)
                    .padding()
                    .presentationCompactAdaptation(.popover)
                }
            }
            if let machine = run.machine {
                Button(.machineOn(machine), action: onMachine).font(.footnote).padding(.vertical, 6)
            }
            if let replaced = run.replacedName {
                Text(.sessionReplaces(replaced)).font(.footnote).foregroundStyle(.secondary)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private var planLine: some View {
        // The plan's loads are the usual machine's: meaningless on another one.
        let sets = run.machine == nil ? run.planned : run.planned.map { set in
            var copy = set
            copy.loadKg = nil
            return copy
        }
        return HStack(spacing: 6) {
            Text(run.stepLabel).font(.headline).foregroundStyle(.tint).layoutPriority(1)
            Text(verbatim: "·").foregroundStyle(.secondary)
            Text(planSummary(sets, unit)).font(.subheadline).foregroundStyle(.secondary).lineLimit(1)
        }
    }

    /// One plain sentence per abbreviation this plan uses.
    private var terms: [String] {
        let plan = run.planned.first { $0.type != .warmup } ?? run.nextPlan
        var terms: [String] = []
        if let reps = plan.reps {
            if reps.isAmrap {
                terms.append(String(localized: .termAmrap))
            } else if reps.isRange {
                terms.append(String(localized: .termRange(reps.label, reps.min, run.repCap ?? reps.max)))
            }
        }
        if let rir = plan.rir { terms.append(String(localized: .termRir(rir))) }
        if let rpe = plan.rpe { terms.append(String(localized: .termRpe(rpe.formatted()))) }
        if !terms.isEmpty, run.nextDraft.loadKg == nil, !run.needsLoad { terms.append(String(localized: .termBodyweight)) }
        return terms
    }
}
