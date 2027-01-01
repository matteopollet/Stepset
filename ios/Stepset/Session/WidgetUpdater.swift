import Foundation
import OSLog
import SwiftData
import WidgetKit

@MainActor
enum WidgetUpdater {
    /// Widgets are out of sight while the app is open: once as it leaves the screen is enough.
    static func refresh(from context: ModelContext, workout: WorkoutState?) {
        do {
            try context.widgetSnapshot(workout: workout).save()
            WidgetCenter.shared.reloadAllTimelines()
        } catch {
            Logger.data.error("Widgets not updated: \(error)")
        }
    }
}

extension ModelContext {
    private static let recentWorkouts = 8
    private static let recentPoints = 12

    func widgetSnapshot(workout: WorkoutState?, now: Date = .now, calendar: Calendar = .current) -> WidgetSnapshot {
        let unit = Preferences.currentUnit
        let history = finishedWorkouts
        let thisMonth = calendar.dateInterval(of: .month, for: now)?.start ?? now
        let lastMonth = calendar.date(byAdding: .month, value: -1, to: thisMonth) ?? thisMonth
        let board = TrendBoard(sets: workingSets)
        let next = nextSession(programs: programs, history: history, pinned: Preferences.pinnedRoutine)

        return WidgetSnapshot(
            unit: unit,
            active: workout.map {
                .init(
                    sessionName: $0.sessionName, content: $0.activityContent(unit: unit),
                    doneSets: $0.loggedSets.count, plannedSets: $0.totalPlannedSets
                )
            },
            next: next.map {
                .init(programName: $0.program.name, sessionName: $0.session.name, exercises: $0.session.exercises.map(\.name))
            },
            workouts: history.enumerated()
                .filter { $0.offset < Self.recentWorkouts || ($0.element.finishedAt ?? .distantPast) >= lastMonth }
                .map { _, record in
                    .init(
                        id: record.id, name: record.sessionName, finishedAt: record.finishedAt ?? record.startedAt,
                        duration: record.duration, volumeKg: record.volumeKg, setCount: record.setCount
                    )
                },
            finishedDates: history.compactMap(\.finishedAt),
            lifts: (board.movers + board.watch).map {
                .init(
                    id: $0.key, name: $0.name, verdict: $0.verdict(unit), needsAttention: $0.needsAttention,
                    points: $0.points.suffix(Self.recentPoints)
                )
            }
        )
    }
}
