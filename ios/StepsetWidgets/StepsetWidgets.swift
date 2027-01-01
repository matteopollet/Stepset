import SwiftUI
import WidgetKit

@main
struct StepsetWidgets: WidgetBundle {
    var body: some Widget {
        WorkoutWidget()
        MonthWidget()
        HistoryWidget()
        RhythmWidget()
        LiftsWidget()
        ExerciseWidget()
        WorkoutLiveActivity()
    }
}

struct SnapshotEntry: TimelineEntry {
    var date: Date
    var snapshot: WidgetSnapshot
}

/// The app reloads the widgets when something changes; on their own they only turn the page at
/// midnight, and at the end of a rest.
struct SnapshotProvider: TimelineProvider {
    func placeholder(in context: Context) -> SnapshotEntry { SnapshotEntry(date: .now, snapshot: .sample) }

    func getSnapshot(in context: Context, completion: @escaping (SnapshotEntry) -> Void) {
        completion(SnapshotEntry(date: .now, snapshot: .current(isPreview: context.isPreview)))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<SnapshotEntry>) -> Void) {
        let snapshot = WidgetSnapshot.current(isPreview: false)
        var dates = [Date.now]
        if let restEnd = snapshot.active?.content.rest?.upperBound, restEnd > .now { dates.append(restEnd) }
        completion(Timeline(entries: dates.map { SnapshotEntry(date: $0, snapshot: snapshot) }, policy: .after(.tomorrow)))
    }
}

extension Date {
    static var tomorrow: Date {
        let calendar = Calendar.current
        return calendar.date(byAdding: .day, value: 1, to: calendar.startOfDay(for: .now)) ?? .now.addingTimeInterval(86_400)
    }
}

extension WidgetSnapshot {
    /// The widget gallery shows sample data until there is a history to show.
    static func current(isPreview: Bool) -> WidgetSnapshot {
        let saved = load() ?? WidgetSnapshot()
        return isPreview && saved.workouts.isEmpty ? sample : saved
    }

    /// Names that read the same in every language of the app.
    static let sample: WidgetSnapshot = {
        let calendar = Calendar.current
        let names = ["Push", "Pull", "Legs"]
        let workouts = (0..<20).map { index in
            Workout(
                id: UUID(), name: names[index % 3],
                finishedAt: calendar.date(byAdding: .day, value: -1 - index * 7 / 3, to: .now) ?? .now,
                duration: Double(3_000 + index % 4 * 420), volumeKg: Double(9_800 - index * 120), setCount: 14 + index % 3
            )
        }
        func lift(_ name: String, from start: Double, gain: Double, steps: [Double]) -> Lift {
            Lift(id: name, name: name, verdict: String(localized: .statsLoadUp(formatLoad(gain, .kg), WeightUnit.kg.label)), needsAttention: false, points: steps.enumerated().map { index, step in
                ExercisePoint(
                    finishedAt: calendar.date(byAdding: .day, value: (index - steps.count) * 7, to: .now) ?? .now,
                    loadKg: start + step, reps: 8
                )
            })
        }
        return WidgetSnapshot(
            next: Next(programName: "Push Pull Legs", sessionName: "Push", exercises: ["Dips", "Face pull", "Triceps"]),
            workouts: workouts,
            finishedDates: workouts.map(\.finishedAt),
            lifts: [
                lift("Squat", from: 90, gain: 7.5, steps: [0, 2.5, 2.5, 5, 5, 7.5, 10]),
                lift("Hip thrust", from: 100, gain: 5, steps: [0, 0, 5, 5, 5, 10, 10]),
                lift("Face pull", from: 20, gain: 2.5, steps: [0, 0, 1.25, 1.25, 2.5, 2.5, 2.5]),
            ]
        )
    }()
}

/// What a widget says before there is anything to show.
struct EmptyNote: View {
    let systemImage: String
    let text: LocalizedStringResource

    var body: some View {
        VStack(spacing: 8) {
            Image(systemName: systemImage).font(.title2).foregroundStyle(.tint).widgetAccentable()
            Text(text).font(.footnote).foregroundStyle(.secondary).multilineTextAlignment(.center).minimumScaleFactor(0.8)
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

/// The small tinted line every widget opens with.
struct WidgetTitle: View {
    let text: String

    init(_ text: String) { self.text = text }
    init(_ text: LocalizedStringResource) { self.text = String(localized: text) }

    var body: some View {
        Text(text).font(.caption.weight(.semibold)).foregroundStyle(.tint).lineLimit(1).widgetAccentable()
    }
}

extension ShapeStyle where Self == Color {
    /// In a widget, the tint and `Color.accentColor` are the system's blue, not the app's.
    static var accent: Color { Color("AccentColor") }
}

extension View {
    func widgetBackground() -> some View { tint(.accent).containerBackground(.background, for: .widget) }
}
