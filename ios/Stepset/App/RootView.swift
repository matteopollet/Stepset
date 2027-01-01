import SwiftUI

struct RootView: View {
    @Environment(WorkoutController.self) private var workout
    @Environment(Router.self) private var router

    var body: some View {
        @Bindable var router = router
        TabView(selection: $router.tab) {
            Tab(.navPrograms, systemImage: "dumbbell", value: AppTab.programs) { ProgramsView() }
            Tab(.navStats, systemImage: "chart.line.uptrend.xyaxis", value: AppTab.stats) { StatsView() }
            Tab(.navHistory, systemImage: "clock.arrow.circlepath", value: AppTab.history) { HistoryView() }
            Tab(.navSettings, systemImage: "gearshape", value: AppTab.settings) { SettingsView() }
        }
        .tabViewBottomAccessory(isEnabled: workout.state != nil) {
            if let state = workout.state { ResumeBar(state: state) }
        }
        .fullScreenCover(isPresented: $router.isSessionShown) { SessionView() }
        .sheet(item: $router.importRequest) { ImportView(request: $0) }
        .alert(.finishCurrentFirst, isPresented: $router.isBusyAlertShown) {}
        .alert(.importErrorFile, isPresented: $router.isFileErrorShown) {}
    }
}

/// The workout in progress, one tap away from every tab.
private struct ResumeBar: View {
    @Environment(Router.self) private var router
    let state: WorkoutState

    var body: some View {
        Button {
            router.isSessionShown = true
        } label: {
            HStack {
                Image(systemName: state.rest == nil ? "dumbbell.fill" : "timer").foregroundStyle(.tint)
                Text(state.sessionName).lineLimit(1)
                Spacer()
                TimelineView(.periodic(from: state.rest?.startedAt ?? state.startedAt, by: 1)) { context in
                    if let rest = state.rest {
                        Text(rest.clock(at: context.date))
                    } else {
                        Text(formatClock(Int(context.date.timeIntervalSince(state.startedAt))))
                    }
                }
                .font(.numeral(.body))
                Text(.actionResume).foregroundStyle(.tint).fontWeight(.semibold)
            }
            .padding(.horizontal)
            .contentShape(.rect)
        }
        .buttonStyle(.plain)
        .accessibilityIdentifier("resume")
    }
}

extension Rest {
    /// "1:29" while resting, "+0:12" once over.
    func clock(at now: Date) -> String {
        let remaining = endsAt.timeIntervalSince(now)
        // The clock ticks on whole seconds: the margin absorbs the ticks' own imprecision.
        return remaining > 0.05 ? formatClock(Int((remaining - 0.05).rounded(.up))) : "+" + formatClock(Int(0.05 - remaining))
    }
}
