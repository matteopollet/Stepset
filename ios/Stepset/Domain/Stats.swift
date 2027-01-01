import Foundation

/// The best working set of one exercise in one finished workout.
struct ExercisePoint: Codable, Hashable, Sendable, Identifiable {
    var finishedAt: Date
    var loadKg: Double?
    var reps: Int

    var id: Date { finishedAt }

    /// Load first, then reps: a heavier top set always outranks, so the rep reset of a load
    /// bump (80×12 → 82.5×8) still reads as progress. Bodyweight sets rank on reps alone.
    var rank: Rank { Rank(loadKg: loadKg ?? 0, reps: reps) }

    /// Chart value preserving the rank order, so a sparkline dips exactly when the verdict does.
    var chartScore: Double { (loadKg ?? 0) * 10_000 + Double(reps) }

    struct Rank: Comparable, Hashable, Sendable {
        var loadKg: Double
        var reps: Int
        static func < (a: Rank, b: Rank) -> Bool { (a.loadKg, a.reps) < (b.loadKg, b.reps) }
    }
}

/// A working set with the date its workout finished: the raw material of the stats.
struct DatedSet: Hashable, Sendable {
    var exerciseKey: String
    var exerciseName: String
    var reps: Int
    var loadKg: Double?
    var finishedAt: Date
}

/// Best working set per session, oldest first: the heaviest set, reps breaking ties.
func sessionBests(_ sets: [DatedSet]) -> [ExercisePoint] {
    Dictionary(grouping: sets, by: \.finishedAt).values
        .compactMap { session in
            session.map { ExercisePoint(finishedAt: $0.finishedAt, loadKg: $0.loadKg, reps: $0.reps) }.max { $0.rank < $1.rank }
        }
        .sorted { $0.finishedAt < $1.finishedAt }
}

// MARK: - Outcome of one workout

/// How one exercise went in a workout, against every earlier workout of it.
enum Outcome: Hashable, Sendable {
    case record
    /// Better than last time without beating the all-time best.
    case better(loadDeltaKg: Double, repsDelta: Int)
}

/// Nil when there is nothing earlier to compare with, or the session did not beat the last one.
func outcome(of current: ExercisePoint, earlier: [ExercisePoint]) -> Outcome? {
    guard let last = earlier.last, let best = earlier.map(\.rank).max() else { return nil }
    if current.rank > best { return .record }
    guard current.rank > last.rank else { return nil }
    return .better(loadDeltaKg: (current.loadKg ?? 0) - (last.loadKg ?? 0), repsDelta: current.reps - last.reps)
}

// MARK: - Trends

enum Trend: Sendable { case rising, stalled, slipping, new }

/// One exercise's progression, oldest points first. Three workouts are needed before a verdict:
/// the recent half's top set is compared with the older half's; equal means it has gone flat.
struct ExerciseTrend: Identifiable, Sendable {
    let key: String
    let name: String
    let points: [ExercisePoint]

    var id: String { key }

    private var olderBest: ExercisePoint? { points.prefix(points.count / 2).max { $0.rank < $1.rank } }
    private var recentBest: ExercisePoint? { points.dropFirst(points.count / 2).max { $0.rank < $1.rank } }

    var trend: Trend {
        guard points.count >= 3, let before = olderBest?.rank, let now = recentBest?.rank else { return .new }
        if now > before { return .rising }
        return now < before ? .slipping : .stalled
    }

    /// Workouts since the last all-time best; 0 when the last session was a record.
    var sessionsSinceBest: Int {
        guard let best = points.map(\.rank).max(), let index = points.firstIndex(where: { $0.rank == best }) else { return 0 }
        return points.count - 1 - index
    }

    var lastBest: ExercisePoint? { points.last }
    private var allTimeBest: ExercisePoint? { points.max { $0.rank < $1.rank } }

    var deltaLoadKg: Double { (recentBest?.loadKg ?? 0) - (olderBest?.loadKg ?? 0) }
    var deltaReps: Int { (recentBest?.reps ?? 0) - (olderBest?.reps ?? 0) }

    /// Gap between the latest session and the all-time best; negative when behind.
    var behindLoadKg: Double { (lastBest?.loadKg ?? 0) - (allTimeBest?.loadKg ?? 0) }
    var behindReps: Int { (lastBest?.reps ?? 0) - (allTimeBest?.reps ?? 0) }
}

/// Every exercise's trend, split between those that move and those that need attention.
struct TrendBoard {
    /// Rising, plus ones too new to judge.
    let movers: [ExerciseTrend]
    /// Flat or slipping.
    let watch: [ExerciseTrend]

    /// `sets` must be oldest first.
    init(sets: [DatedSet]) {
        let trends = Dictionary(grouping: sets, by: \.exerciseKey).map { key, sets in
            ExerciseTrend(key: key, name: sets.last?.exerciseName ?? key, points: sessionBests(sets))
        }
        movers = trends.filter { $0.trend == .rising || $0.trend == .new }.sorted { a, b in
            if a.trend != b.trend { return a.trend == .rising }
            if a.deltaLoadKg != b.deltaLoadKg { return a.deltaLoadKg > b.deltaLoadKg }
            if a.deltaReps != b.deltaReps { return a.deltaReps > b.deltaReps }
            return (a.lastBest?.finishedAt ?? .distantPast, a.key) > (b.lastBest?.finishedAt ?? .distantPast, b.key)
        }
        watch = trends.filter { $0.trend == .stalled || $0.trend == .slipping }.sorted { a, b in
            if a.trend != b.trend { return a.trend == .slipping }
            return (b.sessionsSinceBest, a.key) < (a.sessionsSinceBest, b.key)
        }
    }
}

// MARK: - Rhythm

/// How often the user trains, derived only from when workouts finished.
struct Rhythm: Hashable, Sendable {
    static let weekCount = 12

    /// Session counts per week, oldest first; the last entry is the current week.
    var weeks: [Int]
    /// Monday of each week in `weeks`.
    var weekStarts: [Date]
    /// Days since the last finished workout; nil when there is none yet.
    var daysSinceLast: Int?
    var sessionsPerWeek: Double
    /// Typical gap between sessions, in days; 0 when too few sessions to tell.
    var typicalGapDays: Double
    /// True when the current gap clearly exceeds the user's own cadence.
    var offCadence: Bool
    /// False while there are too few sessions to know the user's cadence at all.
    var cadenceKnown: Bool

    /// Buckets finished workouts into the last calendar weeks (Monday start) and judges the
    /// current gap against the user's own median gap, not a fixed schedule.
    init(finished: [Date], today: Date = .now, calendar base: Calendar = .current) {
        var calendar = base
        calendar.firstWeekday = 2
        let today = calendar.startOfDay(for: today)
        let thisWeek = calendar.dateInterval(of: .weekOfYear, for: today)?.start ?? today
        let starts = (0..<Self.weekCount).map { calendar.date(byAdding: .weekOfYear, value: $0 - Self.weekCount + 1, to: thisWeek) ?? thisWeek }
        func days(from: Date, to: Date) -> Int { calendar.dateComponents([.day], from: from, to: to).day ?? 0 }
        func weekIndex(_ day: Date) -> Int { Int((Double(days(from: starts[0], to: day)) / 7).rounded(.down)) }

        var counts = Array(repeating: 0, count: Self.weekCount)
        let allDays = finished.map { calendar.startOfDay(for: $0) }
        for day in allDays where counts.indices.contains(weekIndex(day)) { counts[weekIndex(day)] += 1 }

        let distinct = Set(allDays).sorted()
        // Average only over the weeks since training began: a 2-week-old history isn't diluted by 12.
        let firstIndex = distinct.first.map { min(max(weekIndex($0), 0), Self.weekCount - 1) } ?? 0
        let gaps = zip(distinct, distinct.dropFirst()).map { days(from: $0, to: $1) }.sorted()
        let middle = gaps.count / 2
        let typical: Double = if gaps.isEmpty { 0 } else if gaps.count.isMultiple(of: 2) {
            Double(gaps[middle - 1] + gaps[middle]) / 2
        } else { Double(gaps[middle]) }

        weeks = counts
        weekStarts = starts
        // A workout dated after today (clock change, import) counts as today.
        daysSinceLast = distinct.last.map { max(0, days(from: $0, to: today)) }
        sessionsPerWeek = Double(counts.reduce(0, +)) / Double(Self.weekCount - firstIndex)
        typicalGapDays = typical
        // At least three gaps before calling a drift, and the gap must clearly beat the usual one.
        cadenceKnown = gaps.count >= 3
        offCadence = cadenceKnown && Double(daysSinceLast ?? 0) > max(typical * 2, typical + 2)
    }
}
