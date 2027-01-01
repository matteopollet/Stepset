import AppIntents
import Charts
import SwiftUI
import WidgetKit

/// The progress of one exercise, picked by the user when they edit the widget.
struct ExerciseWidget: Widget {
    var body: some WidgetConfiguration {
        AppIntentConfiguration(kind: "exercise", intent: SelectExerciseIntent.self, provider: ExerciseProvider()) {
            ExerciseWidgetView(entry: $0).widgetBackground()
        }
        .configurationDisplayName(.widgetExerciseName)
        .description(.widgetExerciseBody)
        .supportedFamilies([.systemSmall, .systemMedium])
    }
}

struct SelectExerciseIntent: WidgetConfigurationIntent {
    static let title: LocalizedStringResource = "widget_exercise_name"

    @Parameter(title: "widget_exercise_name")
    var exercise: ExerciseEntity?
}

struct ExerciseEntity: AppEntity {
    static let typeDisplayRepresentation = TypeDisplayRepresentation(name: "widget_exercise_name")
    static let defaultQuery = ExerciseQuery()

    let id: String
    let name: String

    var displayRepresentation: DisplayRepresentation { DisplayRepresentation(title: "\(name)") }
}

struct ExerciseQuery: EntityStringQuery {
    private var all: [ExerciseEntity] { (WidgetSnapshot.load()?.lifts ?? []).map { ExerciseEntity(id: $0.id, name: $0.name) } }

    func entities(for identifiers: [String]) async throws -> [ExerciseEntity] { all.filter { identifiers.contains($0.id) } }

    func entities(matching string: String) async throws -> [ExerciseEntity] {
        all.filter { $0.name.localizedStandardContains(string) }
    }

    func suggestedEntities() async throws -> [ExerciseEntity] { all }
}

private struct ExerciseEntry: TimelineEntry {
    var date = Date.now
    var lift: WidgetSnapshot.Lift?
    var unit: WeightUnit
}

private struct ExerciseProvider: AppIntentTimelineProvider {
    func placeholder(in context: Context) -> ExerciseEntry { entry(.sample) }

    func snapshot(for configuration: SelectExerciseIntent, in context: Context) async -> ExerciseEntry {
        entry(.current(isPreview: context.isPreview), id: configuration.exercise?.id)
    }

    func timeline(for configuration: SelectExerciseIntent, in context: Context) async -> Timeline<ExerciseEntry> {
        Timeline(entries: [entry(.current(isPreview: false), id: configuration.exercise?.id)], policy: .never)
    }

    /// Until one is picked, the exercise that progresses the most.
    private func entry(_ snapshot: WidgetSnapshot, id: String? = nil) -> ExerciseEntry {
        ExerciseEntry(lift: id.map { id in snapshot.lifts.first { $0.id == id } } ?? snapshot.lifts.first, unit: snapshot.unit)
    }
}

private struct ExerciseWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: ExerciseEntry

    var body: some View {
        Group {
            if let lift = entry.lift, let last = lift.points.last {
                if family == .systemSmall {
                    VStack(alignment: .leading, spacing: 6) {
                        summary(lift, last)
                        if lift.points.count >= 2 {
                            Sparkline(points: lift.points).foregroundStyle(lift.tint).widgetAccentable()
                        } else {
                            Spacer(minLength: 0)
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: .leading)
                } else {
                    HStack(spacing: 16) {
                        VStack(alignment: .leading, spacing: 4) {
                            summary(lift, last)
                            Spacer(minLength: 0)
                            Text(last.finishedAt.formatted(.dateTime.day().month(.wide))).font(.caption).foregroundStyle(.secondary)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        if lift.points.count >= 2 { LiftChart(lift: lift, unit: entry.unit).frame(maxWidth: .infinity) }
                    }
                }
            } else {
                EmptyNote(systemImage: "chart.line.uptrend.xyaxis", text: .statsEmptyTitle)
            }
        }
        .widgetURL(WidgetLink.stats.url)
    }

    @ViewBuilder
    private func summary(_ lift: WidgetSnapshot.Lift, _ last: ExercisePoint) -> some View {
        Text(lift.name).font(.subheadline.weight(.semibold)).lineLimit(2).minimumScaleFactor(0.8)
        VStack(alignment: .leading, spacing: 0) {
            Text(last.shortLabel(entry.unit)).font(.numeral(.title3)).lineLimit(1).minimumScaleFactor(0.6)
            Text(lift.verdict).font(.caption.weight(.semibold)).foregroundStyle(lift.tint).lineLimit(2).minimumScaleFactor(0.8)
        }
    }
}

/// The loads over time, or the reps of a bodyweight exercise.
private struct LiftChart: View {
    let lift: WidgetSnapshot.Lift
    let unit: WeightUnit

    var body: some View {
        let isBodyweight = lift.points.allSatisfy { $0.loadKg == nil }
        Chart(lift.points) { point in
            let value = isBodyweight ? Double(point.reps) : unit.fromKg(point.loadKg ?? 0)
            LineMark(x: .value("", point.finishedAt), y: .value("", value))
                .lineStyle(StrokeStyle(lineWidth: 2.5, lineCap: .round, lineJoin: .round))
            PointMark(x: .value("", point.finishedAt), y: .value("", value)).symbolSize(20)
        }
        .foregroundStyle(lift.tint)
        .chartYScale(domain: .automatic(includesZero: false))
        .chartYAxis { AxisMarks(values: .automatic(desiredCount: 3)) }
        .chartXAxis { AxisMarks(values: .automatic(desiredCount: 2)) { AxisValueLabel(format: .dateTime.day().month(.abbreviated)) } }
        .widgetAccentable()
        .accessibilityHidden(true)
    }
}
