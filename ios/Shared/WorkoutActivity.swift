import ActivityKit
import AppIntents
import Foundation

/// The workout on the Lock Screen and in the Dynamic Island.
struct WorkoutActivityAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        /// Nil once every exercise is done.
        var exerciseName: String?
        /// "Set 2 of 4", already localized by the app.
        var step: String
        /// "82.5 kg × 12".
        var target: String
        var rest: ClosedRange<Date>?
        /// False when the reps can only come from the user, who then has to open the app.
        var canCompleteSet: Bool
    }

    var sessionName: String
}

/// What the buttons of the Live Activity and the widgets ask of the app. The system runs these intents in the app's
/// process, launching it in the background if needed; the app sets the handler at launch.
enum WorkoutAction: Sendable {
    case completeSet, skipRest, startNext

    @MainActor static var handler: (@MainActor (WorkoutAction) async -> Void)?
}

/// Not a `LiveActivityIntent`: that one announces a new Live Activity, and the system waits three seconds
/// for it before it refreshes the widget. Being able to go on in the foreground is what makes an
/// intent run in the app rather than in the widget extension.
struct CompleteSetIntent: AppIntent {
    static let title: LocalizedStringResource = "session_set_done"
    static let isDiscoverable = false
    static let supportedModes: IntentModes = [.background, .foreground(.dynamic)]

    func perform() async throws -> some IntentResult {
        await WorkoutAction.handler?(.completeSet)
        return .result()
    }
}

struct SkipRestIntent: AppIntent {
    static let title: LocalizedStringResource = "rest_skip"
    static let isDiscoverable = false
    static let supportedModes: IntentModes = [.background, .foreground(.dynamic)]

    func perform() async throws -> some IntentResult {
        await WorkoutAction.handler?(.skipRest)
        return .result()
    }
}

/// Starts the routine's next session, from the workout widget.
struct StartNextIntent: AppIntent {
    static let title: LocalizedStringResource = "action_start"
    static let isDiscoverable = false
    static let supportedModes: IntentModes = .foreground

    func perform() async throws -> some IntentResult {
        await WorkoutAction.handler?(.startNext)
        return .result()
    }
}
