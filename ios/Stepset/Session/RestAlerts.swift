import AlarmKit
import OSLog
import SwiftUI
import UserNotifications

/// Tells the lifter that rest is over: taps while the app is open, and a notification (or an
/// alarm, if chosen in the settings) that iOS delivers even when the app is not running.
@MainActor
final class RestAlerts: NSObject, UNUserNotificationCenterDelegate {
    private static let notificationID = "rest-over"
    /// Only one rest runs at a time, so its alarm can keep one identity.
    private static let alarmID = UUID(uuid: (0x57, 0xE9, 0x5E, 0x70, 0, 0, 0x40, 0, 0x80, 0, 0, 0, 0, 0, 0, 1))

    private var scheduled: Rest?
    private var haptics: Task<Void, Never>?
    private var delivery: Task<Void, Never>?

    override init() {
        super.init()
        UNUserNotificationCenter.current().delegate = self
    }

    /// Asked as the first workout starts, when its use is plain to see.
    static func requestNotifications() async {
        _ = try? await UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound])
    }

    static func requestAlarms() async -> Bool {
        do {
            return try await AlarmManager.shared.requestAuthorization() == .authorized
        } catch {
            Logger.session.error("Alarm authorization not obtained: \(error)")
            return false
        }
    }

    func sync(_ state: WorkoutState?) {
        let rest = state?.rest
        guard rest != scheduled else { return }
        scheduled = rest
        haptics?.cancel()
        haptics = rest.map(playHaptics)
        // Each delivery waits for the previous one, so quick changes never land out of order.
        let previous = delivery
        delivery = Task {
            await previous?.value
            await deliver(rest, exercise: state?.current?.name ?? "")
        }
    }

    /// Waits for what was scheduled to reach the system, before a background launch is suspended.
    func flush() async { await delivery?.value }

    private func playHaptics(for rest: Rest) -> Task<Void, Never> {
        Task {
            if await reaches(rest.endsAt.addingTimeInterval(-Rest.almostDone)) {
                UIImpactFeedbackGenerator(style: .medium).impactOccurred()
            }
            if await reaches(rest.endsAt) {
                UINotificationFeedbackGenerator().notificationOccurred(.success)
            }
        }
    }

    /// Waits for `date`. False when that moment is already past, was slept through in the
    /// background, or should not be felt.
    private func reaches(_ date: Date) async -> Bool {
        let delay = date.timeIntervalSinceNow
        guard delay > 0 else { return false }
        try? await Task.sleep(for: .seconds(delay))
        return !Task.isCancelled && Date.now.timeIntervalSince(date) < 2
            && UIApplication.shared.applicationState == .active && Preferences.isOn(Preferences.vibrate)
    }

    private func deliver(_ rest: Rest?, exercise: String) async {
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: [Self.notificationID])
        center.removeDeliveredNotifications(withIdentifiers: [Self.notificationID])
        try? AlarmManager.shared.cancel(id: Self.alarmID)

        guard let rest, rest.endsAt > .now else { return }
        if Preferences.isOn(Preferences.alarm), await scheduleAlarm(at: rest.endsAt, exercise: exercise) { return }

        let content = UNMutableNotificationContent()
        content.title = String(localized: .restOver)
        content.body = exercise
        content.sound = Preferences.isOn(Preferences.sound) ? .default : nil
        content.interruptionLevel = .timeSensitive
        let trigger = UNTimeIntervalNotificationTrigger(timeInterval: max(0.1, rest.endsAt.timeIntervalSinceNow), repeats: false)
        do {
            try await center.add(UNNotificationRequest(identifier: Self.notificationID, content: content, trigger: trigger))
        } catch {
            Logger.session.error("Rest notification not scheduled: \(error)")
        }
    }

    private func scheduleAlarm(at date: Date, exercise: String) async -> Bool {
        struct NoMetadata: AlarmMetadata {}
        let alert = AlarmPresentation.Alert(title: .notificationRestOver(exercise))
        let attributes = AlarmAttributes<NoMetadata>(presentation: AlarmPresentation(alert: alert), tintColor: .accentColor)
        do {
            _ = try await AlarmManager.shared.schedule(
                id: Self.alarmID, configuration: .alarm(schedule: .fixed(date), attributes: attributes)
            )
            return true
        } catch {
            Logger.session.error("Rest alarm not scheduled, falling back to a notification: \(error)")
            return false
        }
    }

    /// With the app open the screen already says it: only the sound is left to play.
    nonisolated func userNotificationCenter(
        _ center: UNUserNotificationCenter, willPresent notification: UNNotification
    ) async -> UNNotificationPresentationOptions {
        .sound
    }
}
