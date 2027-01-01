import SwiftUI
import WidgetKit

/// Whether the weeks fill up, judged against the user's own cadence. Orange when it slips.
struct RhythmWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "rhythm", provider: SnapshotProvider()) { RhythmWidgetView(entry: $0).widgetBackground() }
            .configurationDisplayName(.statsRhythm)
            .description(.widgetRhythmBody)
            .supportedFamilies([.systemSmall, .systemMedium, .accessoryCircular])
    }
}

private struct RhythmWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: SnapshotEntry

    var body: some View {
        let rhythm = Rhythm(finished: entry.snapshot.finishedDates, today: entry.date)
        Group {
            if family == .accessoryCircular {
                circle(rhythm)
            } else if let days = rhythm.daysSinceLast {
                VStack(alignment: .leading, spacing: 0) {
                    HStack(alignment: .top) {
                        figure(
                            days == 0 ? String(localized: .statsToday) : String(localized: .daysCount(days)),
                            days == 0 ? .statsLastSession : .statsSinceLast
                        )
                        if family == .systemMedium {
                            Spacer()
                            figure(rhythm.sessionsPerWeek.formatted(.number.precision(.fractionLength(0...1))), .statsPerWeek)
                        }
                    }
                    Spacer(minLength: 8)
                    WeekBars(weeks: rhythm.weeks.suffix(family == .systemSmall ? 8 : Rhythm.weekCount))
                    if rhythm.cadenceKnown {
                        Spacer(minLength: 8)
                        HStack(spacing: 4) {
                            Image(systemName: rhythm.offCadence ? "exclamationmark.circle.fill" : "checkmark.circle.fill")
                            Text(rhythm.offCadence ? .statsOffPace : .statsOnPace).lineLimit(1).minimumScaleFactor(0.7)
                        }
                        .font(.caption.weight(.semibold))
                        .foregroundStyle(.tint)
                    }
                }
                .tint(rhythm.offCadence ? .orange : .accent)
            } else {
                EmptyNote(systemImage: "chart.bar.fill", text: .statsEmptyTitle)
            }
        }
        .widgetURL(WidgetLink.stats.url)
    }

    /// Workouts this week.
    private func circle(_ rhythm: Rhythm) -> some View {
        ZStack {
            AccessoryWidgetBackground()
            VStack(spacing: -2) {
                Image(systemName: "dumbbell.fill").font(.caption2)
                Text("\(rhythm.weeks.last ?? 0)").font(.numeral(.title2)).widgetAccentable()
            }
        }
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(.statsThisWeek))
        .accessibilityValue(Text(.sessionsCount(rhythm.weeks.last ?? 0)))
    }

    private func figure(_ value: String, _ caption: LocalizedStringResource) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(value).font(.numeral(.title2)).lineLimit(1).minimumScaleFactor(0.7)
            Text(caption).font(.caption).foregroundStyle(.secondary).fixedSize(horizontal: false, vertical: true)
        }
    }
}

/// One bar a week, the current one last and stronger.
private struct WeekBars: View {
    let weeks: ArraySlice<Int>

    var body: some View {
        let top = Double(max(weeks.max() ?? 1, 1))
        GeometryReader { area in
            HStack(alignment: .bottom, spacing: 4) {
                ForEach(weeks.indices, id: \.self) { index in
                    let count = weeks[index]
                    RoundedRectangle(cornerRadius: 4)
                        .fill(count == 0 ? AnyShapeStyle(.fill) : AnyShapeStyle(.tint.opacity(index == weeks.endIndex - 1 ? 1 : 0.45)))
                        .frame(height: max(4, area.size.height * Double(count) / top))
                }
            }
            .frame(maxHeight: .infinity, alignment: .bottom)
        }
        .widgetAccentable()
        .accessibilityHidden(true)
    }
}
