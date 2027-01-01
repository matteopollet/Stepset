import SwiftUI

/// Log first, correct during rest: the set just logged, with one-tap rep corrections around the
/// target, a full edit and an undo.
struct LoggedSetCorrection: View {
    /// Load ratio to the plan beyond which a logged set is likely on another machine.
    private static let offMachineRatio = 1.5

    @Environment(WorkoutController.self) private var workout
    @AppStorage(Preferences.unit) private var unit = WeightUnit.kg

    private let run: ExerciseRun
    private let set: LoggedSet
    private let isOtherExercise: Bool
    private let onEdit: () -> Void
    private let onOtherMachine: () -> Void
    /// Fixed when the set is logged: picking the top choice must not shift them all under the thumb.
    @State private var choices: [Int]

    init(run: ExerciseRun, set: LoggedSet, isOtherExercise: Bool, onEdit: @escaping () -> Void, onOtherMachine: @escaping () -> Void) {
        self.run = run
        self.set = set
        self.isOtherExercise = isOtherExercise
        self.onEdit = onEdit
        self.onOtherMachine = onOtherMachine
        let planned = run.logged.firstIndex(of: set).flatMap { run.planned[safe: $0] }
        let top = max(planned?.reps?.max ?? set.reps, set.reps)
        _choices = State(initialValue: Array(max(1, top - 3)...top + 1))
    }

    var body: some View {
        VStack(spacing: 8) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(title)
                        .font(.subheadline.weight(.semibold))
                        .lineLimit(1)
                        .contentTransition(.numericText(value: Double(set.reps)))
                        .animation(.snappy, value: set.reps)
                    if isOffMachine {
                        Button(.machinePrompt, action: onOtherMachine).font(.footnote)
                    } else {
                        Text(.loggedRepsHint).font(.footnote).foregroundStyle(.secondary)
                    }
                }
                Spacer()
                Button(action: onEdit) {
                    Label(.actionEdit, systemImage: "pencil").labelStyle(.iconOnly).frame(minHeight: 36)
                }
                DeleteSetButton(setLabel: run.label(of: set), systemImage: "arrow.uturn.backward") {
                    workout.update { $0.deletingSet(set.id, of: run.id) }
                }
            }
            .buttonStyle(.borderless)
            Picker(.repsLabel, selection: Binding {
                set.reps
            } set: { reps in
                workout.update { $0.editingSet(set.id, of: run.id, reps: reps, loadKg: set.loadKg) }
            }) {
                ForEach(choices, id: \.self) { Text(verbatim: "\($0)").tag($0) }
            }
            .pickerStyle(.segmented)
            .controlSize(.extraLarge)
            .sensoryFeedback(.selection, trigger: set.reps)
        }
    }

    private var title: String {
        // The set may belong to the exercise we just left: name it then.
        var parts = isOtherExercise ? [run.name] : []
        parts.append(String(localized: set.type == .warmup
            ? .warmupLogged
            : .loggedSet((run.workingSets.firstIndex(of: set) ?? 0) + 1)))
        parts.append("\(loadWithUnit(set.loadKg, unit)) × \(set.reps)")
        return parts.dotted
    }

    /// A load far off the plan's on the usual machine is most likely another gym's machine.
    private var isOffMachine: Bool {
        guard run.machine == nil, let load = set.loadKg,
              let planned = run.logged.firstIndex(of: set).flatMap({ run.planned[safe: $0]?.loadKg }), planned > 0
        else { return false }
        return load / planned >= Self.offMachineRatio || load / planned <= 1 / Self.offMachineRatio
    }
}
