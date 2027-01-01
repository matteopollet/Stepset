import SwiftData
import SwiftUI

@main
struct StepsetApp: App {
    private let container: ModelContainer
    @State private var workout: WorkoutController
    @State private var router: Router
    @Environment(\.scenePhase) private var scenePhase

    init() {
        Preferences.registerDefaults()
        let container = Self.makeContainer()
        let workout = WorkoutController(context: container.mainContext)
        let router = Router()
        let alerts = RestAlerts()
        let liveActivity = WorkoutLiveActivityController()
        workout.onChange = { state in
            alerts.sync(state)
            liveActivity.sync(state)
        }
        // The Live Activity and the widgets may launch the app in the background just to run this.
        WorkoutAction.handler = { action in
            switch action {
            case .completeSet: workout.completeSet()
            case .skipRest: workout.update { $0.skippingRest() }
            case .startNext: router.startNext(with: workout, context: container.mainContext)
            }
            WidgetUpdater.refresh(from: container.mainContext, workout: workout.state)
            await alerts.flush()
            await liveActivity.flush()
        }
        // Picks up a workout the app was killed in, and clears what a finished one left behind.
        workout.onChange?(workout.state)

        self.container = container
        _workout = State(initialValue: workout)
        _router = State(initialValue: router)
    }

    var body: some Scene {
        WindowGroup {
            RootView()
                .environment(workout)
                .environment(router)
                .onOpenURL { router.open($0, workout: workout, context: container.mainContext) }
        }
        .modelContainer(container)
        .onChange(of: scenePhase) {
            if scenePhase == .background { WidgetUpdater.refresh(from: container.mainContext, workout: workout.state) }
        }
    }

    private static func makeContainer() -> ModelContainer {
        let schema = Schema(ModelContext.appModels)
        #if DEBUG
        if CommandLine.arguments.contains("-demo") { return DemoData.container(schema: schema) }
        #endif
        do {
            return try ModelContainer(for: schema)
        } catch {
            // Without its store the app would silently lose workouts: stopping is the safe choice.
            fatalError("Could not open the data store: \(error)")
        }
    }
}
