import Foundation
import SwiftData
import Testing
@testable import Stepset

@MainActor
struct WidgetTests {
    private let container: ModelContainer
    private var context: ModelContext { container.mainContext }
    private let calendar: Calendar = {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = .gmt
        calendar.firstWeekday = 2
        return calendar
    }()

    init() throws {
        container = try ModelContainer(
            for: Schema(ModelContext.appModels), configurations: ModelConfiguration(isStoredInMemoryOnly: true)
        )
    }

    private func date(_ year: Int, _ month: Int, _ day: Int, hour: Int = 12) -> Date {
        calendar.date(from: DateComponents(year: year, month: month, day: day, hour: hour))!
    }

    private func workout(finishedAt: Date) -> WidgetSnapshot.Workout {
        .init(id: UUID(), name: "Push", finishedAt: finishedAt, duration: 600, volumeKg: 1_000, setCount: 3)
    }

    @Test func `a month counts its own workouts only`() {
        let month = MonthSummary(
            workouts: [
                date(2026, 12, 30), date(2026, 12, 1, hour: 0), date(2026, 12, 1), // this month
                date(2026, 11, 30, hour: 23), date(2026, 11, 2), // last month
                date(2026, 10, 31), date(2027, 1, 1, hour: 0),
            ].map(workout),
            on: date(2026, 12, 30), calendar: calendar
        )
        #expect(month.count == 3)
        #expect(month.previousCount == 2)
        #expect(month.trainedDays == [1, 30])
        #expect(month.duration == 1_800)
        #expect(month.volumeKg == 3_000)
        #expect(month.today == 30)
    }

    @Test func `a month is laid out from the first day of the week`() {
        // December 2026 starts on a Tuesday and has 31 days.
        let month = MonthSummary(workouts: [], on: date(2026, 12, 30), calendar: calendar)
        #expect(month.weeks.count == 5)
        #expect(month.weeks.allSatisfy { $0.count == 7 })
        #expect(month.weeks.first == [nil, 1, 2, 3, 4, 5, 6])
        #expect(month.weeks.last == [28, 29, 30, 31, nil, nil, nil])
        #expect(month.weekdays.first == "M")

        // A 28-day February starting on a Monday fills exactly four weeks.
        #expect(MonthSummary(workouts: [], on: date(2027, 2, 10), calendar: calendar).weeks.count == 4)
    }

    @Test func `the widgets get the next session, then the running one`() throws {
        let program = context.saveProgram(Program(name: "PPL", sessions: [push, SessionPlan(name: "Pull", exercises: push.exercises)]))
        #expect(context.widgetSnapshot(workout: nil).next?.sessionName == "Push")

        let controller = WorkoutController(context: context)
        #expect(controller.start(push, program: program, now: at(0)))
        controller.completeSet(at: at(10))
        let running = context.widgetSnapshot(workout: controller.state)
        #expect(running.active?.doneSets == 1)
        #expect(running.active?.plannedSets == 10)
        #expect(running.active?.content.exerciseName == "Bench press")
        #expect(running.active?.content.rest == at(10)...at(130))

        controller.finish(at: at(600))
        let after = context.widgetSnapshot(workout: controller.state)
        #expect(after.active == nil)
        #expect(after.next?.sessionName == "Pull")
        #expect(after.workouts.map(\.name) == ["Push"])
        #expect(after.finishedDates == [at(600)])
        #expect(after.lifts.map(\.name) == ["Bench press"])

        // It travels to the widgets as JSON.
        #expect(try JSONDecoder().decode(WidgetSnapshot.self, from: JSONEncoder().encode(after)) == after)
    }

    @Test func `old workouts are kept only while they are among the latest`() {
        let states = (0..<12).map { index in
            WorkoutState.start(programName: nil, session: push, defaultRestSeconds: 90, now: at(Double(index) * 86_400))
                .completingSet(at: at(Double(index) * 86_400 + 60))
                .finishing(at: at(Double(index) * 86_400 + 120))
        }
        #expect(context.importWorkouts(states) == 12)
        let snapshot = context.widgetSnapshot(workout: nil, now: date(2026, 12, 30), calendar: calendar)
        #expect(snapshot.workouts.count == 8)
        #expect(snapshot.workouts.first?.finishedAt == at(11 * 86_400 + 120))
        #expect(snapshot.finishedDates.count == 12)
    }

    @Test func `widget links survive the trip`() throws {
        for link in [WidgetLink.workout, .programs, .stats, .history, .record(UUID())] { #expect(WidgetLink(link.url) == link) }
        #expect(WidgetLink(URL(filePath: "/tmp/program.json")) == nil)
    }

    @Test func `a link to a deleted workout falls back to the history`() {
        let controller = WorkoutController(context: context)
        let router = Router()
        router.open(WidgetLink.record(UUID()).url, workout: controller, context: context)
        #expect(router.tab == .history)
        #expect(router.historyPath.isEmpty)
        #expect(!router.isFileErrorShown)
    }
}
