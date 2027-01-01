import SwiftData
import SwiftUI

enum AppTab: Hashable { case programs, stats, history, settings }

/// Where the app is, so a finished workout or an opened file can move it from anywhere.
@MainActor @Observable
final class Router {
    /// What the "Add a program" sheet opens on.
    enum ImportRequest: Identifiable {
        case new
        case text(String)
        case edit(ProgramRecord)

        var id: String {
            switch self {
            case .new: "new"
            case .text(let text): text
            case .edit(let program): program.id.uuidString
            }
        }
    }

    var tab = AppTab.programs
    var programsPath: [ProgramRecord] = []
    var historyPath: [WorkoutRecord] = []
    var importRequest: ImportRequest?
    var isSessionShown = false
    var isBusyAlertShown = false
    var isFileErrorShown = false

    func start(_ session: SessionPlan, of program: ProgramRecord?, with controller: WorkoutController) {
        guard controller.state == nil else {
            isBusyAlertShown = true
            return
        }
        guard controller.start(session, program: program) else { return }
        isSessionShown = true
        // The workout does not wait for the answer.
        Task { await RestAlerts.requestNotifications() }
    }

    /// Starts the routine's next session, or goes back to the workout already running.
    func startNext(with controller: WorkoutController, context: ModelContext) {
        importRequest = nil
        guard controller.state == nil else {
            isSessionShown = true
            return
        }
        tab = .programs
        let next = nextSession(programs: context.programs, history: context.finishedWorkouts, pinned: Preferences.pinnedRoutine)
        if let next { start(next.session, of: next.program, with: controller) }
    }

    func showProgram(_ program: ProgramRecord) {
        importRequest = nil
        tab = .programs
        programsPath = [program]
    }

    /// Leaves the session for its record in the history, if it was kept.
    func closeSession(showing workout: WorkoutRecord?) {
        isSessionShown = false
        guard let workout else { return }
        tab = .history
        historyPath = [workout]
    }

    /// A tap on a widget, or a file from another app.
    func open(_ url: URL, workout: WorkoutController, context: ModelContext) {
        if let link = WidgetLink(url) {
            follow(link, workout: workout, context: context)
            return
        }
        do {
            importRequest = .text(try url.readUserFile())
        } catch {
            isFileErrorShown = true
        }
    }

    private func follow(_ link: WidgetLink, workout: WorkoutController, context: ModelContext) {
        importRequest = nil
        isSessionShown = link == .workout && workout.state != nil
        switch link {
        case .workout, .programs:
            tab = .programs
        case .stats:
            tab = .stats
        case .history:
            tab = .history
            historyPath = []
        case .record(let id):
            tab = .history
            // Deleted since the widget was drawn: the list is the next best place.
            historyPath = context.finishedWorkouts.filter { $0.id == id }
        }
    }
}
