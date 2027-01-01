import SwiftUI

enum NumpadField { case load, reps }

/// What the numpad starts from. `previous` feeds the "copy the last set" key.
struct NumpadRequest: Hashable, Identifiable {
    /// What the values go to: the set about to be done, a logged one, or one that was never logged.
    enum Target: Hashable {
        case draft
        case logged(exerciseID: Int, setID: Int)
        case forgotten(exerciseID: Int)
    }

    var target: Target
    var field = NumpadField.load
    var reps: Int
    var loadKg: Double?
    var previous: PastSet?
    /// Offers to change the load of every remaining set too.
    var canApplyToRemaining = false
    /// Logs the set as soon as the values are confirmed, when reps must be entered first.
    var completesSet = false
    /// Names the set when asking to delete it.
    var label = ""

    var id: Target { target }

    static func draft(of run: ExerciseRun, field: NumpadField, completesSet: Bool = false) -> NumpadRequest {
        let draft = run.nextDraft
        return NumpadRequest(
            target: .draft, field: field, reps: draft.reps, loadKg: draft.loadKg,
            previous: run.logged.last.map { PastSet(reps: $0.reps, loadKg: $0.loadKg) },
            canApplyToRemaining: run.remainingSets > 1, completesSet: completesSet
        )
    }

    static func correcting(_ set: LoggedSet, of run: ExerciseRun) -> NumpadRequest {
        NumpadRequest(
            target: .logged(exerciseID: run.id, setID: set.id), reps: set.reps, loadKg: set.loadKg, label: run.label(of: set)
        )
    }

    static func addingForgottenSet(to run: ExerciseRun) -> NumpadRequest {
        let last = run.logged.last.map { PastSet(reps: $0.reps, loadKg: $0.loadKg) }
        return NumpadRequest(target: .forgotten(exerciseID: run.id), reps: last?.reps ?? 0, loadKg: last?.loadKg, previous: last)
    }
}

extension ExerciseRun {
    /// "Bench press · Set 2 · 80 kg × 12"
    func label(of set: LoggedSet) -> String {
        [name, self.name(of: set), "\(loadWithUnit(set.loadKg, Preferences.currentUnit)) × \(set.reps)"].dotted
    }
}

/// Deletes a logged set after naming it, so the wrong one is never removed by accident.
struct DeleteSetButton: View {
    let setLabel: String
    var systemImage = "trash"
    let onDelete: () -> Void
    @State private var isConfirming = false

    var body: some View {
        Button { isConfirming = true } label: {
            Label(.actionDeleteSet, systemImage: systemImage).labelStyle(.iconOnly).frame(minHeight: 36)
        }
        .confirmationDialog(.deleteSetTitle, isPresented: $isConfirming, titleVisibility: .visible) {
            Button(.actionDelete, role: .destructive, action: onDelete)
        } message: {
            Text(setLabel)
        }
    }
}

/// A gym-grade keypad: the first key replaces the value, ± steps by a plate increment,
/// "Previous" copies the last set, and a load can be applied to all remaining sets.
struct NumpadSheet: View {
    @Environment(\.dismiss) private var dismiss
    @AppStorage(Preferences.unit) private var unit = WeightUnit.kg

    let request: NumpadRequest
    let onConfirm: (_ reps: Int, _ loadKg: Double?, _ applyToRemaining: Bool) -> Void
    var onDelete: (() -> Void)?

    @State private var field: NumpadField
    @State private var loadText: String
    @State private var repsText: String
    @State private var replacesNext = true
    @State private var appliesToRemaining = false

    private let decimal = Character(Locale.current.decimalSeparator ?? ".")

    init(
        request: NumpadRequest,
        onConfirm: @escaping (_ reps: Int, _ loadKg: Double?, _ applyToRemaining: Bool) -> Void,
        onDelete: (() -> Void)? = nil
    ) {
        self.request = request
        self.onConfirm = onConfirm
        self.onDelete = onDelete
        _field = State(initialValue: request.field)
        _loadText = State(initialValue: request.loadKg.map { formatLoad($0, Preferences.currentUnit) } ?? "")
        _repsText = State(initialValue: "\(request.reps)")
    }

    var body: some View {
        VStack(spacing: 10) {
            HStack(spacing: 10) {
                fieldButton(.load, .numpadLoad, value: loadText.isEmpty ? String(localized: .bodyweightShort) : "\(loadText) \(unit.label)")
                fieldButton(.reps, .numpadReps, value: repsText.isEmpty ? "0" : repsText)
            }
            Grid(horizontalSpacing: 8, verticalSpacing: 8) {
                GridRow {
                    digits("123")
                    key(.numpadIncrease, systemImage: "plus") { step(by: 1) }
                }
                GridRow {
                    digits("456")
                    key(.numpadDecrease, systemImage: "minus") { step(by: -1) }
                }
                GridRow {
                    digits("789")
                    key(.numpadPrevious, systemImage: "clock.arrow.circlepath", action: copyPrevious)
                        .disabled(request.previous == nil)
                }
                GridRow {
                    digits(String(decimal)).disabled(field == .reps)
                    digits("0")
                    key(.numpadBackspace, systemImage: "delete.left", action: backspace)
                    Button(action: clearLoad) {
                        Text(.bodyweightShort).font(.headline).keySize()
                    }
                }
            }
            .buttonStyle(.bordered)
            .buttonBorderShape(.roundedRectangle(radius: 16))
            .tint(.primary)

            if request.canApplyToRemaining {
                Toggle(.numpadApplyRemaining, isOn: $appliesToRemaining).padding(.vertical, 4)
            }

            HStack(spacing: 10) {
                if let onDelete {
                    DeleteSetButton(setLabel: request.label) {
                        onDelete()
                        dismiss()
                    }
                    .buttonStyle(.bordered)
                    .tint(.red)
                }
                Button {
                    onConfirm(Int(repsText) ?? request.reps, parseLoad(loadText).map(unit.toKg), appliesToRemaining)
                    dismiss()
                } label: {
                    Text(.actionDone).font(.headline).frame(maxWidth: .infinity, minHeight: 36)
                }
                .buttonStyle(.borderedProminent)
                .accessibilityIdentifier("numpad-done")
            }
            .controlSize(.large)
        }
        .padding()
        .padding(.top, 8)
        .fittedSheet()
        .sensoryFeedback(.selection, trigger: loadText + "|" + repsText)
    }

    private func fieldButton(_ target: NumpadField, _ label: LocalizedStringResource, value: String) -> some View {
        Button { select(target) } label: {
            VStack(spacing: 2) {
                Text(label).font(.caption).foregroundStyle(.secondary)
                Text(value).font(.numeral(30)).lineLimit(1).minimumScaleFactor(0.5)
            }
            .padding(8)
            .frame(maxWidth: .infinity, minHeight: 80)
            .background(field == target ? AnyShapeStyle(.tint.opacity(0.18)) : AnyShapeStyle(.fill.quaternary), in: .rect(cornerRadius: 20))
            .overlay { if field == target { RoundedRectangle(cornerRadius: 20).strokeBorder(.tint, lineWidth: 2) } }
        }
        .buttonStyle(.plain)
        .accessibilityAddTraits(field == target ? .isSelected : [])
    }

    private func digits(_ keys: String) -> some View {
        ForEach(Array(keys), id: \.self) { character in
            Button { type(character) } label: {
                Text(String(character)).font(.numeral(24)).keySize()
            }
        }
    }

    private func key(_ label: LocalizedStringResource, systemImage: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Label(label, systemImage: systemImage).labelStyle(.iconOnly).font(.title3).keySize()
        }
    }

    // MARK: Editing

    private var text: String {
        get { field == .load ? loadText : repsText }
        nonmutating set { if field == .load { loadText = newValue } else { repsText = newValue } }
    }

    private func select(_ target: NumpadField) {
        field = target
        replacesNext = true
    }

    private func type(_ character: Character) {
        let base = replacesNext ? "" : text
        replacesNext = false
        if character == decimal {
            if !base.contains(decimal) { text = (base.isEmpty ? "0" : base) + String(decimal) }
        } else if base.count < 6 {
            text = base + String(character)
        }
    }

    private func backspace() {
        replacesNext = false
        text = String(text.dropLast())
    }

    private func step(by direction: Int) {
        replacesNext = true
        if field == .load {
            let value = (parseLoad(loadText) ?? 0) + Double(direction) * (unit == .kg ? 2.5 : 5)
            loadText = formatLoad(unit.toKg(max(0, value)), unit)
        } else {
            repsText = "\(max(0, (Int(repsText) ?? 0) + direction))"
        }
    }

    private func copyPrevious() {
        guard let previous = request.previous else { return }
        repsText = "\(previous.reps)"
        loadText = previous.loadKg.map { formatLoad($0, unit) } ?? ""
        replacesNext = true
    }

    private func clearLoad() {
        loadText = ""
        select(.load)
    }
}

private extension View {
    func keySize() -> some View { frame(maxWidth: .infinity, minHeight: 44) }

    /// Sizes the sheet to its content.
    func fittedSheet() -> some View { modifier(FittedSheet()) }
}

private struct FittedSheet: ViewModifier {
    @State private var height: CGFloat = 480

    func body(content: Content) -> some View {
        content
            .fixedSize(horizontal: false, vertical: true)
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
            .presentationDetents([.height(height)])
            .presentationDragIndicator(.visible)
    }
}
