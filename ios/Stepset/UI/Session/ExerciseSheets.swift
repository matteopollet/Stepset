import SwiftData
import SwiftUI

/// Asks for the exercise that replaces `currentName`, or for another machine of the same one.
struct SwapExerciseSheet: View {
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @State private var name = ""
    @State private var known: [String] = []
    @FocusState private var isFocused: Bool

    let currentName: String
    let onOtherMachine: () -> Void
    let onConfirm: (String) -> Void

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField(.exerciseName, text: $name).focused($isFocused).textInputAutocapitalization(.sentences)
                    NameSuggestions(names: known, typed: $name)
                }
                Section {
                    // The same movement on another gym's machine is not a swap: its history stays its own.
                    Button(.machineOther, systemImage: "building.2", action: onOtherMachine)
                }
            }
            .navigationTitle(.swapTitle(currentName))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ConfirmationToolbar(isValid: !name.trimmed.isEmpty) { onConfirm(name) } }
        }
        .onAppear {
            known = context.historyNames.withoutMachines.filter { exerciseKey($0) != exerciseKey(currentName) }
            isFocused = true
        }
        .presentationDetents([.medium, .large])
    }
}

/// Asks for an unplanned exercise: name, number of sets and target reps.
struct AddExerciseSheet: View {
    @Environment(\.modelContext) private var context
    @State private var name = ""
    @State private var sets = 3
    @State private var reps = 10
    @State private var known: [String] = []
    @FocusState private var isFocused: Bool

    let onConfirm: (_ name: String, _ sets: Int, _ reps: RepTarget) -> Void

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField(.exerciseName, text: $name)
                        .focused($isFocused)
                        .textInputAutocapitalization(.sentences)
                        .accessibilityIdentifier("exercise-name-field")
                    NameSuggestions(names: known, typed: $name)
                }
                Section {
                    CountStepper(.setsLabel, value: $sets, in: 1...20)
                    CountStepper(.repsLabel, value: $reps, in: 1...100)
                }
            }
            .navigationTitle(.addExerciseTitle)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ConfirmationToolbar(isValid: !name.trimmed.isEmpty) { onConfirm(name, sets, RepTarget(reps)) } }
        }
        .onAppear {
            known = context.historyNames.withoutMachines
            isFocused = true
        }
        .presentationDetents([.medium, .large])
    }
}

/// Picks the machine an exercise runs on. Loads only compare on one machine, so each keeps its
/// own history; naming it after the gym lets the other exercises of that gym follow.
struct MachineSheet: View {
    @Environment(\.modelContext) private var context
    @State private var machine: String
    @State private var historyNames: [String] = []
    private let exercise: String
    private let onConfirm: (_ machine: String?, _ historyNames: [String]) -> Void

    init(exercise: String, current: String?, onConfirm: @escaping (_ machine: String?, _ historyNames: [String]) -> Void) {
        self.exercise = exercise
        self.onConfirm = onConfirm
        _machine = State(initialValue: current ?? "")
    }

    /// This exercise's known machines, then the other gyms already named.
    private var choices: [String] {
        let gyms = historyNames.compactMap { splitMachine($0).machine }
        return Array((machines(of: exercise, in: historyNames) + gyms).uniqued(by: exerciseKey).prefix(6))
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    choice(.init(localized: .machineUsual), value: "")
                    ForEach(choices, id: \.self) { choice($0, value: $0) }
                    TextField(.machineName, text: $machine).textInputAutocapitalization(.words)
                } footer: {
                    Text(.machineBody)
                }
            }
            .navigationTitle(.machineTitle(exercise))
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ConfirmationToolbar(isValid: true) { onConfirm(machine.trimmed.nonEmpty, historyNames) } }
        }
        .onAppear { historyNames = context.historyNames }
        .presentationDetents([.medium, .large])
    }

    private func choice(_ label: String, value: String) -> some View {
        let isSelected = exerciseKey(machine) == exerciseKey(value)
        return Button { machine = value } label: {
            HStack {
                Text(label).foregroundStyle(Color.primary)
                Spacer()
                if isSelected { Image(systemName: "checkmark").foregroundStyle(.tint) }
            }
        }
        .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

/// Cancel and confirm, for a sheet that asks for something.
struct ConfirmationToolbar: ToolbarContent {
    @Environment(\.dismiss) private var dismiss
    let isValid: Bool
    let onConfirm: () -> Void

    var body: some ToolbarContent {
        ToolbarItem(placement: .cancellationAction) {
            Button(role: .cancel) { dismiss() }
        }
        ToolbarItem(placement: .confirmationAction) {
            Button(role: .confirm) {
                onConfirm()
                dismiss()
            }
            .disabled(!isValid)
            .accessibilityIdentifier("confirm")
        }
    }
}

/// A stepper that shows its value: "Sets  3".
struct CountStepper: View {
    private let title: LocalizedStringResource
    @Binding private var value: Int
    private let range: ClosedRange<Int>

    init(_ title: LocalizedStringResource, value: Binding<Int>, in range: ClosedRange<Int>) {
        self.title = title
        _value = value
        self.range = range
    }

    var body: some View {
        Stepper(value: $value, in: range) {
            LabeledContent { Text(verbatim: "\(value)").font(.numeral(.body)) } label: { Text(title) }
        }
    }
}

extension [String] {
    /// Machines are picked on their own: suggesting "Pec deck · Gym B" as an exercise would mislead.
    var withoutMachines: [String] { filter { splitMachine($0).machine == nil } }
}
