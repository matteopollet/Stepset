import ActivityKit
import Foundation
import OSLog

/// Keeps the Lock Screen in step with the workout. The countdown runs by itself there; the app
/// only sends a new content when the workout changes.
@MainActor
final class WorkoutLiveActivityController {
    private typealias WorkoutActivity = Activity<WorkoutActivityAttributes>

    private var pending: Task<Void, Never>?

    func sync(_ state: WorkoutState?) {
        let previous = pending
        let sessionName = state?.sessionName ?? ""
        let content = state.map { ActivityContent(state: $0.activityContent(unit: Preferences.currentUnit), staleDate: $0.rest?.endsAt) }
        pending = Task {
            await previous?.value
            await Self.push(content, sessionName: sessionName)
        }
    }

    func flush() async { await pending?.value }

    private nonisolated static func push(
        _ content: ActivityContent<WorkoutActivityAttributes.ContentState>?, sessionName: String
    ) async {
        let running = WorkoutActivity.activities.filter { $0.activityState == .active || $0.activityState == .stale }
        guard let content else {
            for activity in running { await activity.end(nil, dismissalPolicy: .immediate) }
            return
        }
        if let activity = running.first {
            await activity.update(content)
        } else if ActivityAuthorizationInfo().areActivitiesEnabled {
            do {
                _ = try WorkoutActivity.request(attributes: WorkoutActivityAttributes(sessionName: sessionName), content: content)
            } catch {
                // Refused in the background, for instance: the next change in the app retries.
                Logger.session.info("Live Activity not started: \(error)")
            }
        }
    }
}

extension WorkoutState {
    /// The set to do and the rest, as the Live Activity and the workout widget show them.
    func activityContent(unit: WeightUnit) -> WorkoutActivityAttributes.ContentState {
        .init(
            exerciseName: current?.name,
            step: current?.stepLabel ?? "",
            target: current?.targetLabel(unit: unit) ?? "",
            rest: rest.map { $0.startedAt...$0.endsAt },
            canCompleteSet: current?.needsReps == false
        )
    }
}
