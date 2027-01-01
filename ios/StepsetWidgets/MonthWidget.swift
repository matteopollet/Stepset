import SwiftUI
import WidgetKit

/// The month so far: how many workouts, on which days, how long and how heavy.
struct MonthWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "month", provider: SnapshotProvider()) { MonthWidgetView(entry: $0).widgetBackground() }
            .configurationDisplayName(.widgetMonthName)
            .description(.widgetMonthBody)
            .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

private struct MonthWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: SnapshotEntry

    var body: some View {
        let month = MonthSummary(workouts: entry.snapshot.workouts, on: entry.date)
        let unit = entry.snapshot.unit
        Group {
            switch family {
            case .systemSmall:
                MonthFigures(month: month, unit: unit).frame(maxWidth: .infinity, alignment: .leading)
            case .systemMedium:
                HStack(spacing: 16) {
                    MonthFigures(month: month, unit: unit).frame(maxWidth: .infinity, alignment: .leading)
                    MonthGrid(month: month, font: .system(size: 11, weight: .medium), spacing: 2).frame(maxWidth: .infinity)
                }
            default:
                VStack(alignment: .leading, spacing: 12) {
                    HStack(alignment: .firstTextBaseline) {
                        VStack(alignment: .leading, spacing: 0) {
                            WidgetTitle(month.name)
                            Text(.sessionsCount(month.count)).font(.numeral(.title))
                        }
                        Spacer()
                        Text(.widgetLastMonth(month.previousCount)).font(.footnote).foregroundStyle(.secondary)
                    }
                    HStack(spacing: 24) {
                        figure(formatDuration(month.duration), .widgetTime)
                        figure(formatVolume(month.volumeKg, unit), .widgetVolume)
                    }
                    MonthGrid(month: month, font: .subheadline.weight(.medium), spacing: 4)
                }
            }
        }
        .widgetURL(WidgetLink.history.url)
    }

    private func figure(_ value: String, _ caption: LocalizedStringResource) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(value).font(.numeral(.headline))
            Text(caption).font(.caption).foregroundStyle(.secondary)
        }
        .lineLimit(1)
    }
}

private struct MonthFigures: View {
    let month: MonthSummary
    let unit: WeightUnit

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            WidgetTitle(month.name)
            Text(.sessionsCount(month.count)).font(.numeral(.title2)).minimumScaleFactor(0.7)
            Text(.widgetLastMonth(month.previousCount)).font(.caption).foregroundStyle(.secondary).minimumScaleFactor(0.8)
            Spacer(minLength: 0)
            row("stopwatch", formatDuration(month.duration))
            row("scalemass", formatVolume(month.volumeKg, unit))
        }
        .lineLimit(1)
    }

    private func row(_ systemImage: String, _ value: String) -> some View {
        HStack(spacing: 6) {
            Image(systemName: systemImage).foregroundStyle(.tint).frame(width: 18).widgetAccentable()
            Text(value).minimumScaleFactor(0.7)
        }
        .font(.numeral(.subheadline))
    }
}

/// The days of the month, filled when trained, ringed today.
private struct MonthGrid: View {
    let month: MonthSummary
    let font: Font
    let spacing: CGFloat

    var body: some View {
        VStack(spacing: spacing) {
            HStack(spacing: spacing) {
                ForEach(Array(month.weekdays.enumerated()), id: \.offset) { _, day in
                    Text(day).foregroundStyle(.secondary).frame(maxWidth: .infinity)
                }
            }
            .accessibilityHidden(true)
            ForEach(Array(month.weeks.enumerated()), id: \.offset) { _, week in
                HStack(spacing: spacing) {
                    ForEach(Array(week.enumerated()), id: \.offset) { _, day in cell(day) }
                }
            }
        }
        .font(font)
        .monospacedDigit()
        .minimumScaleFactor(0.7)
        .lineLimit(1)
    }

    @ViewBuilder
    private func cell(_ day: Int?) -> some View {
        let isTrained = day.map(month.trainedDays.contains) ?? false
        Text(day.map(String.init) ?? "")
            .foregroundStyle(isTrained ? AnyShapeStyle(.white) : AnyShapeStyle(.primary))
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background {
                if isTrained { Circle().fill(.tint).widgetAccentable() }
                if day == month.today { Circle().strokeBorder(.tint, lineWidth: 1.5) }
            }
            .accessibilityAddTraits(isTrained ? .isSelected : [])
    }
}
