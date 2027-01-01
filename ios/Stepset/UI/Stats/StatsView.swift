import Charts
import SwiftData
import SwiftUI

struct StatsView: View {
    @Query(filter: #Predicate<WorkoutRecord> { $0.finishedAt != nil }) private var workouts: [WorkoutRecord]
    @Query(filter: #Predicate<PerformedSet> { !$0.isWarmup }, sort: \.finishedAt) private var sets: [PerformedSet]

    /// Kept rather than computed in `body`: it reads the whole history.
    @State private var board = TrendBoard(sets: [])
    @State private var opened: ExerciseTrend?

    var body: some View {
        NavigationStack {
            List {
                if !workouts.isEmpty {
                    Section(.statsRhythm) { RhythmView(rhythm: Rhythm(finished: workouts.compactMap(\.finishedAt))) }
                }
                if !board.movers.isEmpty {
                    Section(.statsLifts) { rows(board.movers) }
                }
                if !board.watch.isEmpty {
                    Section(.statsWatch) { rows(board.watch) }
                }
            }
            .overlay {
                if workouts.isEmpty {
                    ContentUnavailableView(
                        .statsEmptyTitle, systemImage: "chart.line.uptrend.xyaxis", description: Text(.statsEmptyBody)
                    )
                }
            }
            .navigationTitle(.navStats)
        }
        .sheet(item: $opened) { ProgressSheet(name: $0.name) }
        .onChange(of: sets, initial: true) { board = TrendBoard(sets: sets.map(\.dated)) }
    }

    private func rows(_ trends: [ExerciseTrend]) -> some View {
        ForEach(trends) { trend in
            Button { opened = trend } label: { TrendRow(trend: trend) }.buttonStyle(.plain)
        }
    }
}

/// Weeks fill up or they don't: twelve weeks, days since the last workout, and the verdict
/// against the user's own cadence. Orange when the pace has slipped.
private struct RhythmView: View {
    let rhythm: Rhythm
    @State private var selection: String?

    private var accent: Color { rhythm.offCadence ? .orange : .accentColor }
    private var selected: Int { selection.flatMap(Int.init) ?? rhythm.weeks.count - 1 }

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            HStack(alignment: .firstTextBaseline) {
                Text(label(of: selected)).font(.headline)
                Spacer()
                Text(.sessionsCount(rhythm.weeks[selected])).foregroundStyle(.secondary)
            }
            chart
            HStack(alignment: .top) {
                figure(
                    rhythm.daysSinceLast == 0 ? String(localized: .statsToday) : String(localized: .daysCount(rhythm.daysSinceLast ?? 0)),
                    rhythm.daysSinceLast == 0 ? .statsLastSession : .statsSinceLast
                )
                Spacer()
                figure(rhythm.sessionsPerWeek.formatted(.number.precision(.fractionLength(0...1))), .statsPerWeek)
            }
            // No verdict before the cadence is known: "on pace" after a three-week gap would lie.
            if rhythm.cadenceKnown {
                VStack(alignment: .leading, spacing: 2) {
                    Label(
                        rhythm.offCadence ? .statsOffPace : .statsOnPace,
                        systemImage: rhythm.offCadence ? "exclamationmark.circle.fill" : "checkmark.circle.fill"
                    )
                    .font(.subheadline.weight(.semibold))
                    .foregroundStyle(accent)
                    if rhythm.offCadence {
                        Text(.statsUsualGap(max(1, Int(rhythm.typicalGapDays.rounded())))).font(.footnote).foregroundStyle(.secondary)
                    }
                }
            }
        }
        .padding(.vertical, 6)
    }

    private var chart: some View {
        // Weeks are categories, so each keeps a full-width target to tap or slide over.
        Chart(rhythm.weeks.indices, id: \.self) { index in
            BarMark(x: .value("", "\(index)"), y: .value("", max(Double(rhythm.weeks[index]), 0.12)))
                .foregroundStyle(rhythm.weeks[index] == 0 ? AnyShapeStyle(.fill) : AnyShapeStyle(accent.opacity(index == selected ? 1 : 0.45)))
                .cornerRadius(6)
                .accessibilityLabel(label(of: index))
                .accessibilityValue(Text(.sessionsCount(rhythm.weeks[index])))
        }
        .chartXSelection(value: $selection)
        .chartXAxis(.hidden)
        .chartYAxis(.hidden)
        .frame(height: 90)
        .sensoryFeedback(.selection, trigger: selected)
    }

    private func label(of index: Int) -> String {
        index == rhythm.weeks.count - 1
            ? String(localized: .statsThisWeek)
            : String(localized: .statsWeekOf(rhythm.weekStarts[index].formatted(.dateTime.day().month())))
    }

    private func figure(_ value: String, _ caption: LocalizedStringResource) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(value).font(.numeral(.title))
            Text(caption).font(.footnote).foregroundStyle(.secondary)
        }
    }
}

private struct TrendRow: View {
    @AppStorage(Preferences.unit) private var unit = WeightUnit.kg
    let trend: ExerciseTrend

    private var isRising: Bool { trend.trend == .rising }
    private var needsAttention: Bool { trend.needsAttention }

    var body: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text(trend.name).font(.headline)
                if let last = trend.lastBest {
                    Text(last.shortLabel(unit))
                        .font(.numeral(.subheadline))
                        .foregroundStyle(.secondary)
                }
                Text(trend.verdict(unit))
                    .font(.footnote)
                    .foregroundStyle(isRising ? AnyShapeStyle(.tint) : needsAttention ? AnyShapeStyle(.orange) : AnyShapeStyle(.secondary))
            }
            Spacer()
            if trend.points.count >= 2 {
                Sparkline(points: trend.points.suffix(8)).frame(width: 64, height: 32).foregroundStyle(needsAttention ? Color.orange : .accentColor)
            }
        }
        .contentShape(.rect)
        .accessibilityElement(children: .combine)
    }
}
