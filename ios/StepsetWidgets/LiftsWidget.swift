import SwiftUI
import WidgetKit

/// What is moving, and what needs attention.
struct LiftsWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "lifts", provider: SnapshotProvider()) { LiftsWidgetView(entry: $0).widgetBackground() }
            .configurationDisplayName(.statsLifts)
            .description(.widgetLiftsBody)
            .supportedFamilies([.systemMedium, .systemLarge])
    }
}

private struct LiftsWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: SnapshotEntry

    /// Mostly what moves, but a third of the room is kept for what does not.
    private func picked(_ count: Int) -> [WidgetSnapshot.Lift] {
        let watch = entry.snapshot.lifts.filter(\.needsAttention)
        let movers = entry.snapshot.lifts.filter { !$0.needsAttention }
        let shownMovers = movers.prefix(count - min(watch.count, count / 3))
        return Array(shownMovers) + watch.prefix(count - shownMovers.count)
    }

    var body: some View {
        let capacity = family == .systemLarge ? 7 : 3
        let lifts = picked(capacity)
        Group {
            if lifts.isEmpty {
                EmptyNote(systemImage: "chart.line.uptrend.xyaxis", text: .statsEmptyTitle)
            } else {
                WidgetRows(title: family == .systemLarge ? .statsLifts : nil, items: lifts, capacity: capacity, row: row)
            }
        }
        .widgetURL(WidgetLink.stats.url)
    }

    private func row(_ lift: WidgetSnapshot.Lift) -> some View {
        HStack(spacing: 12) {
            VStack(alignment: .leading, spacing: 0) {
                Text(lift.name).font(.subheadline.weight(.semibold))
                HStack(spacing: 6) {
                    if let last = lift.points.last {
                        Text(last.shortLabel(entry.snapshot.unit)).foregroundStyle(.secondary).layoutPriority(1)
                    }
                    Text(lift.verdict).foregroundStyle(lift.tint)
                }
                .font(.caption)
            }
            .lineLimit(1)
            Spacer(minLength: 0)
            if lift.points.count >= 2 {
                Sparkline(points: lift.points.suffix(8)).frame(width: 56, height: 24).foregroundStyle(lift.tint).widgetAccentable()
            }
        }
        .accessibilityElement(children: .combine)
    }
}

extension WidgetSnapshot.Lift {
    var tint: Color { needsAttention ? .orange : .accent }
}
