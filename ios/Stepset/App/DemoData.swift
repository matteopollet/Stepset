#if DEBUG
import Foundation
import SwiftData

/// Launched with `-demo`, the app runs on a throwaway store: used by the UI tests and previews.
/// `-empty` leaves it empty.
@MainActor
enum DemoData {
    static func container(schema: Schema = Schema(ModelContext.appModels)) -> ModelContainer {
        // An in-memory store has no reason to fail; if it does, a debug run should stop.
        let container = try! ModelContainer(for: schema, configurations: ModelConfiguration(isStoredInMemoryOnly: true))
        if !CommandLine.arguments.contains("-empty") { fill(container.mainContext) }
        return container
    }

    /// Eleven weeks of Push Pull Legs, three times a week, getting stronger every other week.
    private static func fill(_ context: ModelContext) {
        let french = Locale.current.language.languageCode == .french
        let record = context.saveProgram(ExamplePrograms.pushPullLegs(french: french))
        let program = record.program
        let calendar = Calendar.current
        var states: [WorkoutState] = []
        for index in 0..<33 {
            let session = program.sessions[index % 3]
            let daysAgo = (32 - index) * 7 / 3 + 2
            guard let day = calendar.date(byAdding: .day, value: -daysAgo, to: .now),
                  let start = calendar.date(bySettingHour: 18, minute: 30, second: index, of: day) else { continue }
            var state = WorkoutState.start(programName: program.name, session: session, defaultRestSeconds: 90, now: start)
            var now = start
            while let run = state.current {
                now += Double(run.restSeconds) + 40
                let step = run.loadStepKg ?? 0
                let load = run.nextPlan.loadKg.map { max(step, $0 - step * Double((32 - index) / 6)) }
                state = state.updatingDraft(reps: run.nextPlan.reps?.max ?? 10, loadKg: load).completingSet(at: now)
            }
            states.append(state.finishing(at: now))
        }
        _ = context.importWorkouts(states)
    }
}
#endif
