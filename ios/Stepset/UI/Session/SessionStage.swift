import SwiftUI

/// The stage: the current target while lifting, the rest instrument while resting.
struct SessionStage: View {
    @Environment(WorkoutController.self) private var workout
    @AppStorage(Preferences.unit) private var unit = WeightUnit.kg

    let run: ExerciseRun
    let rest: Rest?
    let onEdit: (NumpadField) -> Void

    var body: some View {
        ZStack {
            if let rest {
                RestStage(run: run, rest: rest, onEdit: onEdit).transition(.opacity)
            } else {
                TargetStage(run: run, last: workout.lastTime, unit: unit, onEdit: onEdit).transition(.opacity)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(rest == nil ? AnyShapeStyle(.tint.opacity(0.16)) : AnyShapeStyle(.fill.quaternary), in: .rect(cornerRadius: 36))
        .animation(.easeOut(duration: 0.22), value: rest == nil)
    }
}

private struct RestStage: View {
    @Environment(WorkoutController.self) private var workout
    @AppStorage(Preferences.unit) private var unit = WeightUnit.kg

    let run: ExerciseRun
    let rest: Rest
    let onEdit: (NumpadField) -> Void

    var body: some View {
        VStack(spacing: 12) {
            RestInstrument(rest: rest).frame(maxHeight: .infinity)
            HStack {
                Button(.restMinus) { workout.update { $0.adjustingRest(by: -15) } }
                Button(.restPlus) { workout.update { $0.adjustingRest(by: 30) } }
                Button(.restSkip) { workout.update { $0.skippingRest() } }
            }
            .buttonStyle(.bordered)
            .buttonBorderShape(.capsule)
            .controlSize(.large)
            Button { onEdit(.load) } label: {
                // The header already names the exercise; repeat it only when rest ends on another one.
                let target = run.targetLabel(unit: unit)
                Label(.sessionNextLabel(rest.exerciseID == run.id ? target : "\(run.name) · \(target)"), systemImage: "pencil")
                    .lineLimit(1)
                    .frame(minHeight: 44)
            }
            .font(.subheadline.weight(.semibold))
            .accessibilityHint(Text(.sessionEditTarget))
        }
        .padding()
    }
}

private struct TargetStage: View {
    let run: ExerciseRun
    let last: LastPerformance?
    let unit: WeightUnit
    let onEdit: (NumpadField) -> Void

    var body: some View {
        let draft = run.nextDraft
        let plan = run.nextPlan
        VStack(spacing: 10) {
            Spacer()
            // The header already says "Warm-up"; other set types are named here.
            if draft.type != .warmup, let type = draft.type.label { Text(type).font(.headline) }
            HStack(spacing: 8) {
                TappableValue(text: loadText, value: draft.loadKg, suffix: draft.loadKg == nil ? nil : unit.label) { onEdit(.load) }
                    .accessibilityIdentifier("load")
                Text(verbatim: "×").font(.largeTitle)
                TappableValue(
                    text: run.needsReps ? String(localized: .amrap) : "\(draft.reps)", value: Double(draft.reps), suffix: nil
                ) { onEdit(.reps) }
                    .accessibilityIdentifier("reps")
            }
            if let caption = caption(plan) { Text(caption).font(.headline) }
            if let source = suggestionLabel { Text(source).font(.headline).foregroundStyle(.tint) }
            Spacer()
            Group {
                if let last {
                    Text(.sessionLastTime(last.sets.map { setLabel($0.reps, $0.loadKg, unit) }.dotted))
                } else {
                    Text(.sessionFirstTime)
                }
            }
            .foregroundStyle(.secondary)
            .lineLimit(2)
        }
        .multilineTextAlignment(.center)
        .padding(20)
    }

    private var loadText: String {
        if let load = run.nextDraft.loadKg { return formatLoad(load, unit) }
        return String(localized: run.needsLoad ? .sessionLoadUnknown : .bodyweightShort)
    }

    private func caption(_ plan: SetPlan) -> String? {
        var parts: [String] = []
        if let reps = plan.reps, reps.isRange || reps.isAmrap { parts.append("\(reps.label) \(String(localized: .repsShort))") }
        if let rir = plan.rir { parts.append(String(localized: .rirValue(rir))) }
        if let rpe = plan.rpe { parts.append(String(localized: .rpeValue(rpe.formatted()))) }
        return parts.isEmpty ? nil : parts.dotted
    }

    /// Whenever the draft is the suggestion, says where it comes from: a push, an easing off, or
    /// the same target again. When the user moved off it, names the target instead.
    private var suggestionLabel: LocalizedStringResource? {
        guard let next = run.suggestion(from: last, unit: unit), let previous = last?.workingSets.first else { return nil }
        guard next.reps == run.nextDraft.reps, next.loadKg == run.nextDraft.loadKg else {
            return .sessionTarget(next.loadKg.map { "\(loadWithUnit($0, unit)) × \(next.reps)" } ?? "\(next.reps) \(String(localized: .repsShort))")
        }
        let loadDelta = (next.loadKg ?? 0) - (previous.loadKg ?? 0)
        let repsDelta = next.reps - previous.reps
        if next.carriedGain > 0 {
            return .sessionCarried("+" + loadWithUnit(loadDelta, unit), max(1, Int((next.carriedGain * 100).rounded())))
        }
        if loadDelta > 0.01 { return .sessionProgression("+" + loadWithUnit(loadDelta, unit)) }
        if loadDelta < -0.01 { return .sessionDeload("−" + loadWithUnit(-loadDelta, unit)) }
        return repsDelta > 0 ? .sessionProgression(String(localized: .statsRepsUp(repsDelta))) : .sessionRepeat
    }
}

/// A stage numeral that shrinks to fit instead of wrapping, and opens the numpad. A new value
/// rolls in like a clock digit, so a change made by a progression is seen.
private struct TappableValue: View {
    let text: String
    let value: Double?
    let suffix: String?
    let action: () -> Void

    var body: some View {
        Button(action: action) {
            HStack(alignment: .firstTextBaseline, spacing: 4) {
                Text(text)
                    .font(.numeral(84))
                    .contentTransition(.numericText(value: value ?? 0))
                    .animation(.snappy, value: text)
                if let suffix { Text(suffix).font(.title3.weight(.medium)) }
            }
            .lineLimit(1)
            .minimumScaleFactor(0.35)
            .padding(.horizontal, 12)
            .frame(maxWidth: .infinity, minHeight: 120)
            .background(.fill.tertiary, in: .rect(cornerRadius: 24))
        }
        .buttonStyle(.plain)
        .accessibilityHint(Text(.sessionEditTarget))
    }
}
