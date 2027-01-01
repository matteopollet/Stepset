import SwiftData
import SwiftUI

/// Edits one planned exercise. Changes apply to the working sets: warm-ups are kept, and so are
/// the differences between sets on any field left untouched.
struct ExerciseForm: View {
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss

    private let original: ExercisePlan
    private let isNew: Bool
    private let unit: WeightUnit
    private let canAlternate: Bool
    /// Gets the edited exercise, or nil to remove it.
    private let onDone: (ExercisePlan?) -> Void
    private let initial: Fields

    @State private var fields: Fields
    @State private var known: [String] = []

    private struct Fields: Equatable {
        var name: String
        var sets: Int
        var reps: String
        var load: String
        var rest: String
        var loadStep: String
        var repCap: String
        var instructions: String
        var alternates: Bool

        var target: RepTarget? { try? ProgramCodec.parseReps(.string(reps)) }
        var isValid: Bool { !name.trimmed.isEmpty && (reps.trimmed.isEmpty || target != nil) }
    }

    init(exercise: ExercisePlan?, unit: WeightUnit, canAlternate: Bool, onDone: @escaping (ExercisePlan?) -> Void) {
        let original = exercise ?? ExercisePlan(name: "", sets: Array(repeating: SetPlan(reps: RepTarget(10)), count: 3))
        let working = original.sets.filter { $0.type != .warmup }
        let initial = Fields(
            name: original.name,
            sets: max(1, working.count),
            reps: working.first?.reps?.notation ?? "",
            load: working.first?.loadKg.map { formatLoad($0, unit) } ?? "",
            rest: original.restSeconds.map(String.init) ?? "",
            loadStep: original.loadStepKg.map { formatLoad($0, unit) } ?? "",
            repCap: original.repCap.map(String.init) ?? "",
            instructions: original.instructions ?? "",
            alternates: original.alternateWithNext
        )
        self.original = original
        self.initial = initial
        self.unit = unit
        self.canAlternate = canAlternate
        self.onDone = onDone
        isNew = exercise == nil
        _fields = State(initialValue: initial)
    }

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField(.exerciseName, text: $fields.name)
                        .textInputAutocapitalization(.sentences)
                        .accessibilityIdentifier("exercise-name-field")
                    NameSuggestions(names: known, typed: $fields.name)
                }
                Section {
                    CountStepper(.setsLabel, value: $fields.sets, in: 1...50)
                    row(.repsLabel, text: $fields.reps, prompt: "8-10", keyboard: .numbersAndPunctuation)
                        .foregroundStyle(fields.target == nil && !fields.reps.trimmed.isEmpty ? .red : .primary)
                    row(.loadLabel(unit.label), text: $fields.load, prompt: String(localized: .bodyweightShort), keyboard: .decimalPad)
                    row(.restLabel, text: $fields.rest, prompt: "\(Preferences.defaultRestSeconds)", keyboard: .numberPad)
                }
                Section {
                    row(.loadStepLabel(unit.label), text: $fields.loadStep, prompt: "–", keyboard: .decimalPad)
                    row(.repCapLabel, text: $fields.repCap, prompt: "–", keyboard: .numberPad)
                }
                if canAlternate {
                    Section {
                        Toggle(.alternateWithNext, isOn: $fields.alternates)
                    } footer: {
                        Text(.overviewPairBody)
                    }
                }
                Section(.instructionsLabel) {
                    TextField(.instructionsLabel, text: $fields.instructions, axis: .vertical).lineLimit(3...8).labelsHidden()
                }
                if !isNew {
                    Button(.removeExercise, role: .destructive) {
                        onDone(nil)
                        dismiss()
                    }
                }
            }
            .navigationTitle(isNew ? .addExerciseTitle : .editExercise)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { ConfirmationToolbar(isValid: fields.isValid) { onDone(edited) } }
        }
        .onAppear { known = context.historyNames }
        .interactiveDismissDisabled(fields != initial)
    }

    private func row(
        _ title: LocalizedStringResource, text: Binding<String>, prompt: String, keyboard: UIKeyboardType
    ) -> some View {
        LabeledContent {
            TextField(title, text: text, prompt: Text(verbatim: prompt))
                .keyboardType(keyboard)
                .multilineTextAlignment(.trailing)
        } label: {
            Text(title)
        }
    }

    private var edited: ExercisePlan {
        var exercise = original
        let working = original.sets.filter { $0.type != .warmup }
        let sets = (0..<fields.sets).map { index in
            var set = working[safe: index] ?? working.last ?? SetPlan()
            if fields.reps != initial.reps { set.reps = fields.target }
            if fields.load != initial.load { set.loadKg = parseLoad(fields.load).map(unit.toKg) }
            return set
        }
        exercise.name = fields.name.trimmed
        exercise.sets = original.sets.filter { $0.type == .warmup } + sets
        exercise.restSeconds = Int(fields.rest)
        if fields.loadStep != initial.loadStep { exercise.loadStepKg = parseLoad(fields.loadStep).map { max(0, unit.toKg($0)) } }
        exercise.repCap = Int(fields.repCap)
        exercise.instructions = fields.instructions.trimmed.nonEmpty
        exercise.alternateWithNext = fields.alternates
        return exercise
    }
}
