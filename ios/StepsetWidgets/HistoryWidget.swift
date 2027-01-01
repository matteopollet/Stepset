import SwiftUI
import WidgetKit

/// The latest workouts, each opening its own page.
struct HistoryWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "history", provider: SnapshotProvider()) { HistoryWidgetView(entry: $0).widgetBackground() }
            .configurationDisplayName(.navHistory)
            .description(.widgetHistoryBody)
            .supportedFamilies([.systemMedium, .systemLarge])
    }
}

private struct HistoryWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: SnapshotEntry

    var body: some View {
        let workouts = entry.snapshot.workouts.prefix(family == .systemLarge ? 7 : 3)
        Group {
            if workouts.isEmpty {
                EmptyNote(systemImage: "clock.arrow.circlepath", text: .historyEmptyTitle)
            } else {
                WidgetRows(title: family == .systemLarge ? .navHistory : nil, items: Array(workouts), capacity: family == .systemLarge ? 7 : 3) {
                    workout in
                    Link(destination: WidgetLink.record(workout.id).url) { row(workout) }
                }
            }
        }
        .widgetURL(WidgetLink.history.url)
    }

    private func row(_ workout: WidgetSnapshot.Workout) -> some View {
        HStack(spacing: 12) {
            VStack(spacing: -2) {
                Text(workout.finishedAt.formatted(.dateTime.day())).font(.numeral(.headline)).foregroundStyle(.tint)
                Text(workout.finishedAt.formatted(.dateTime.month(.abbreviated))).font(.caption2).foregroundStyle(.secondary)
            }
            .frame(width: 36)
            .widgetAccentable()
            VStack(alignment: .leading, spacing: 0) {
                Text(workout.name).font(.subheadline.weight(.semibold))
                Text([
                    formatDuration(workout.duration),
                    formatVolume(workout.volumeKg, entry.snapshot.unit),
                    String(localized: .setsCount(workout.setCount)),
                ].dotted)
                .font(.caption)
                .foregroundStyle(.secondary)
            }
            Spacer(minLength: 0)
        }
        .lineLimit(1)
        .accessibilityElement(children: .combine)
    }
}

/// Rows sharing the height as if the widget were full, so a short list stays at the top.
struct WidgetRows<Item: Identifiable, Row: View>: View {
    let title: LocalizedStringResource?
    let items: [Item]
    let capacity: Int
    @ViewBuilder let row: (Item) -> Row

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            if let title { WidgetTitle(title).padding(.bottom, 4) }
            ForEach(0..<capacity, id: \.self) { index in
                Group {
                    if let item = items[safe: index] { row(item) } else { Color.clear }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
            }
        }
    }
}
