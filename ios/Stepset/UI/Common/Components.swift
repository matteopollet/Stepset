import SwiftUI

/// One set in a row of sets: filled once done, outlined while pending, ringed when next.
struct SetCell: View {
    enum Status { case done, next, pending }

    let text: String
    var status = Status.done

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 12)
        Text(text)
            .font(.numeral(.subheadline))
            .foregroundStyle(status == .done ? .primary : .secondary)
            .padding(.horizontal, 12)
            .frame(minWidth: 72, minHeight: 44)
            .background(status == .done ? AnyShapeStyle(.tint.opacity(0.18)) : AnyShapeStyle(.clear), in: shape)
            .overlay {
                switch status {
                case .done: EmptyView()
                case .next: shape.strokeBorder(.tint, lineWidth: 2)
                case .pending: shape.strokeBorder(.quaternary)
                }
            }
            .contentShape(shape)
    }
}

/// Exercises already lifted that match what is typed: a tap fills the name, so the history and
/// the suggestions find it under the same spelling.
struct NameSuggestions: View {
    let names: [String]
    @Binding var typed: String

    var body: some View {
        let query = exerciseKey(typed)
        let matches = names.filter { exerciseKey($0) != query && (query.isEmpty || exerciseKey($0).contains(query)) }.prefix(6)
        if !matches.isEmpty {
            ScrollView(.horizontal) {
                HStack {
                    ForEach(matches, id: \.self) { name in
                        Button(name) { typed = name }
                    }
                }
                .buttonStyle(.bordered)
                .buttonBorderShape(.capsule)
            }
            .scrollIndicators(.hidden)
        }
    }
}

/// How to perform an exercise: the cues plus the user's own notes, one tap away mid-workout.
struct ExerciseInfoSheet: View {
    let name: String
    let instructions: String?
    let notes: String?

    var body: some View {
        NavigationStack {
            List {
                if let instructions {
                    Section(.exerciseHowTo) { Text(instructions) }
                }
                if let notes {
                    Section(.exerciseNotes) { Text(notes) }
                }
            }
            .navigationTitle(name)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { SheetCloseButton() }
        }
        .presentationDetents([.medium, .large])
    }
}

/// The standard way out of a sheet that saves nothing.
struct SheetCloseButton: ToolbarContent {
    @Environment(\.dismiss) private var dismiss

    var body: some ToolbarContent {
        ToolbarItem(placement: .cancellationAction) {
            Button(role: .close) { dismiss() }
        }
    }
}

extension View {
    /// An alert that asks for one name.
    func nameAlert(
        _ title: LocalizedStringResource, field: LocalizedStringResource, isPresented: Binding<Bool>,
        name: Binding<String>, onConfirm: @escaping (String) -> Void
    ) -> some View {
        alert(title, isPresented: isPresented) {
            TextField(field, text: name)
            Button(.actionCancel, role: .cancel) {}
            Button(.actionConfirm) { onConfirm(name.wrappedValue) }
                .disabled(name.wrappedValue.trimmed.isEmpty)
        }
    }
}

extension Optional {
    /// For presentations: `$item.isPresent` is true while there is an item, and clears it on dismissal.
    var isPresent: Bool {
        get { self != nil }
        set { if !newValue { self = nil } }
    }
}
