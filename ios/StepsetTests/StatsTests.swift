import Foundation
import Testing
@testable import Stepset

struct TrendTests {
    private func trend(_ sets: (reps: Int, kg: Double?)...) -> ExerciseTrend {
        ExerciseTrend(key: "bench press", name: "Bench Press", points: sets.enumerated().map {
            ExercisePoint(finishedAt: at(Double($0.offset)), loadKg: $0.element.kg, reps: $0.element.reps)
        })
    }

    @Test func `fewer than three workouts is too new to judge`() {
        #expect(trend((8, 80)).trend == .new)
        #expect(trend((8, 80), (10, 80)).trend == .new)
    }

    @Test func `climbing the rep ladder reads as rising`() {
        let trend = trend((8, 80), (9, 80), (9, 80), (11, 80))
        #expect(trend.trend == .rising)
        #expect(trend.deltaReps == 2)
    }

    @Test func `same best set over and over is a plateau`() {
        let trend = trend((8, 80), (8, 80), (8, 80), (8, 80))
        #expect(trend.trend == .stalled)
        #expect(trend.sessionsSinceBest == 3)
    }

    @Test func `a lighter best set reads as slipping`() {
        let trend = trend((8, 100), (8, 100), (6, 80), (6, 80))
        #expect(trend.trend == .slipping)
        #expect(trend.behindLoadKg == -20)
    }

    @Test func `the rep reset after a load bump still reads as progress`() {
        // Double progression: 80×12 was the record, then the load bumped and reps restarted.
        let trend = trend((8, 80), (12, 80), (8, 82.5), (8, 82.5))
        #expect(trend.trend == .rising)
        #expect(trend.deltaLoadKg == 2.5)
    }

    @Test func `a load bump inside the recent window reads as rising`() {
        #expect(trend((8, 80), (8, 80), (8, 80), (8, 85)).trend == .rising)
    }

    @Test func `bodyweight work compares reps`() {
        #expect(trend((10, nil), (10, nil), (12, nil), (12, nil)).trend == .rising)
    }

    @Test func `a record on the last session resets the stall counter`() {
        #expect(trend((8, 80), (9, 80), (8, 80), (8, 80), (10, 80)).sessionsSinceBest == 0)
    }

    @Test func `the best of a session is one real set, heaviest first`() {
        func set(_ second: Double, _ kg: Double, _ reps: Int) -> DatedSet {
            DatedSet(exerciseKey: "bench", exerciseName: "Bench", reps: reps, loadKg: kg, finishedAt: at(second))
        }
        let bests = sessionBests([set(1, 80, 10), set(1, 75, 12), set(2, 80, 11)])
        #expect(bests.map(\.rank) == [.init(loadKg: 80, reps: 10), .init(loadKg: 80, reps: 11)])
    }

    @Test func `a session is a record, better than last time, or says nothing`() {
        func point(_ second: Double, _ kg: Double, _ reps: Int) -> ExercisePoint {
            ExercisePoint(finishedAt: at(second), loadKg: kg, reps: reps)
        }
        let earlier = [point(1, 80, 10), point(2, 77.5, 12)]
        #expect(outcome(of: point(3, 80, 11), earlier: earlier) == .record)
        #expect(outcome(of: point(3, 80, 10), earlier: [point(1, 82.5, 6), point(2, 77.5, 12)]) == .better(loadDeltaKg: 2.5, repsDelta: -2))
        #expect(outcome(of: point(3, 77.5, 12), earlier: earlier) == nil)
        #expect(outcome(of: point(3, 60, 5), earlier: []) == nil)
    }
}

struct RhythmTests {
    private let calendar: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Europe/Paris")!
        return calendar
    }()

    /// `days` before Saturday 3 October 2026, whose week starts on Monday 28 September.
    private func daysAgo(_ days: Int) -> Date {
        let today = calendar.date(from: DateComponents(year: 2026, month: 10, day: 3, hour: 18))!
        return calendar.date(byAdding: .day, value: -days, to: today)!
    }

    private func rhythm(_ days: [Int]) -> Rhythm {
        Rhythm(finished: days.map(daysAgo), today: daysAgo(0), calendar: calendar)
    }

    @Test func `sessions land in their calendar weeks`() {
        let weeks = rhythm([40, 5, 3, 0]).weeks
        #expect(weeks.count == 12)
        #expect(weeks[11] == 3)
        #expect(weeks[6] == 1)
        #expect(rhythm([]).weekStarts.last == calendar.date(from: DateComponents(year: 2026, month: 9, day: 28)))
    }

    @Test func `days since the last workout counts from today`() {
        #expect(rhythm([4, 9]).daysSinceLast == 4)
        // Dated after today: a clock change or an import.
        #expect(rhythm([-1]).daysSinceLast == 0)
    }

    @Test func `no workouts leaves everything at zero`() {
        let rhythm = rhythm([])
        #expect(rhythm.daysSinceLast == nil)
        #expect(rhythm.sessionsPerWeek == 0)
        #expect(!rhythm.offCadence)
    }

    @Test func `a gap far past the usual cadence is flagged`() {
        // Every ~2 days for weeks, then silent for 8 days.
        let rhythm = rhythm([24, 22, 20, 18, 16, 8])
        #expect(rhythm.typicalGapDays == 2)
        #expect(rhythm.offCadence)
    }

    @Test func `too few sessions to know a cadence stays quiet`() {
        #expect(!rhythm([30, 22]).cadenceKnown)
        #expect(!rhythm([30, 22]).offCadence)
        #expect(rhythm([6, 4, 2, 0]).cadenceKnown)
    }

    @Test func `training today can never be off cadence`() {
        #expect(!rhythm([8, 6, 4, 2, 0]).offCadence)
    }

    @Test func `sessions per week averages the shown weeks since training began`() {
        // Old sessions outside the window don't count.
        let long = (0..<100).map { 200 + $0 } + (0..<24).map { $0 * 3 }
        #expect(abs(rhythm(long).sessionsPerWeek - 2) < 1e-9)
        // A history younger than the window isn't diluted by its empty weeks.
        #expect(abs(rhythm((0..<6).map { $0 * 2 + 4 }).sessionsPerWeek - 2) < 1e-9)
    }
}
