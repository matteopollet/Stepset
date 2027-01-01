import Charts
import SwiftData
import SwiftUI

/// The best working set of each workout for one exercise, as a line of loads over time.
struct ProgressSheet: View {
    @Environment(\.modelContext) private var context
    @AppStorage(Preferences.unit) private var unit = WeightUnit.kg

    let name: String
    /// When set, offers to file the exercise under another machine (from a past workout).
    var onChangeMachine: (() -> Void)?

    @State private var points: [ExercisePoint] = []

    var body: some View {
        NavigationStack {
            List {
                if !points.isEmpty {
                    Section { ProgressChart(points: points, unit: unit) }
                    Section {
                        ForEach(points.suffix(6).reversed()) { point in
                            LabeledContent(point.finishedAt.formatted(date: .abbreviated, time: .omitted)) {
                                Text(point.label(unit)).font(.numeral(.body))
                            }
                        }
                    }
                }
                Section {
                    if points.count >= 2 {
                        NavigationLink { RecalibrateView(name: name, points: points) { load() } } label: {
                            Label(.statsResetAction, systemImage: "scope")
                        }
                    }
                    if let onChangeMachine {
                        Button(.machineChange, systemImage: "building.2", action: onChangeMachine)
                    }
                }
            }
            .navigationTitle(name)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar { SheetCloseButton() }
        }
        .onAppear(perform: load)
    }

    private func load() { points = context.bestSets(of: name) }
}

/// Tap or slide to read a workout: its date and set sit above the line, the latest by default.
private struct ProgressChart: View {
    let points: [ExercisePoint]
    let unit: WeightUnit
    @State private var selectedDate: Date?

    var body: some View {
        let byLoad = points.contains { $0.loadKg != nil }
        let read = selectedDate.flatMap { date in
            points.min { abs($0.finishedAt.timeIntervalSince(date)) < abs($1.finishedAt.timeIntervalSince(date)) }
        } ?? points[points.count - 1]
        VStack(alignment: .leading, spacing: 12) {
            HStack(alignment: .firstTextBaseline) {
                Text(read.finishedAt.formatted(date: .abbreviated, time: .omitted)).foregroundStyle(.secondary)
                Spacer()
                Text(read.label(unit)).font(.numeral(.title2))
            }
            Chart(points) { point in
                let value = byLoad ? unit.fromKg(point.loadKg ?? 0) : Double(point.reps)
                LineMark(x: .value("", point.finishedAt), y: .value("", value))
                    .lineStyle(StrokeStyle(lineWidth: 3, lineCap: .round, lineJoin: .round))
                PointMark(x: .value("", point.finishedAt), y: .value("", value))
                    .symbolSize(point == read ? 160 : 40)
                    .accessibilityLabel(point.finishedAt.formatted(date: .abbreviated, time: .omitted))
                    .accessibilityValue(point.label(unit))
                if point == read {
                    RuleMark(x: .value("", point.finishedAt)).foregroundStyle(.tertiary).lineStyle(StrokeStyle(lineWidth: 1))
                }
            }
            .chartYScale(domain: .automatic(includesZero: false))
            .chartYAxisLabel(byLoad ? unit.label : String(localized: .repsShort))
            .chartXSelection(value: $selectedDate)
            .frame(height: 200)
            .sensoryFeedback(.selection, trigger: read)
        }
        .padding(.vertical, 4)
    }
}

/// Picks the first session that still counts; sets from earlier workouts are forgotten.
private struct RecalibrateView: View {
    @Environment(\.modelContext) private var context
    @Environment(\.dismiss) private var dismiss
    @AppStorage(Preferences.unit) private var unit = WeightUnit.kg

    let name: String
    let points: [ExercisePoint]
    let onDone: () -> Void

    @State private var cutoff: Date?

    var body: some View {
        Form {
            Section {
                Picker(.statsResetTitle, selection: $cutoff) {
                    // The first workout would forget nothing: every later one is offered.
                    ForEach(points.dropFirst().reversed()) { point in
                        VStack(alignment: .leading) {
                            Text(.statsResetSince(point.finishedAt.formatted(date: .abbreviated, time: .omitted)))
                            Text(point.label(unit)).font(.subheadline).foregroundStyle(.secondary)
                        }
                        .tag(Date?.some(point.finishedAt))
                    }
                    Text(.statsResetAll).tag(Date?.some(.distantFuture))
                }
                .pickerStyle(.inline)
                .labelsHidden()
            } footer: {
                Text(.statsResetBody)
            }
            Button(.statsResetConfirm, role: .destructive) {
                guard let cutoff else { return }
                context.forgetSets(of: name, before: cutoff)
                onDone()
                dismiss()
            }
            .disabled(cutoff == nil)
        }
        .navigationTitle(.statsResetTitle)
    }
}
