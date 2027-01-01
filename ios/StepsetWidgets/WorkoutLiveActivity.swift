import ActivityKit
import SwiftUI
import WidgetKit

struct WorkoutLiveActivity: Widget {
    var body: some WidgetConfiguration {
        ActivityConfiguration(for: WorkoutActivityAttributes.self) { context in
            LockScreenView(sessionName: context.attributes.sessionName, state: context.state, restIsOver: context.isStale)
                .padding()
                .tint(.accent)
        } dynamicIsland: { context in
            let state = context.state
            return DynamicIsland {
                DynamicIslandExpandedRegion(.leading, priority: 1) {
                    Headline(state: state, restIsOver: context.isStale)
                        .dynamicIsland(verticalPlacement: .belowIfTooWide)
                        .padding(.leading, 4)
                }
                DynamicIslandExpandedRegion(.trailing) {
                    if let rest = state.rest {
                        RestClock(rest: rest).font(.title.weight(.semibold))
                    }
                }
                DynamicIslandExpandedRegion(.bottom) {
                    Actions(state: state).tint(.accent)
                }
            } compactLeading: {
                Image(systemName: state.rest == nil ? "dumbbell.fill" : "timer").foregroundStyle(.accent)
            } compactTrailing: {
                if let rest = state.rest {
                    RestClock(rest: rest)
                } else {
                    Text(state.target).font(.caption).lineLimit(1)
                }
            } minimal: {
                Image(systemName: state.rest == nil ? "dumbbell.fill" : "timer").foregroundStyle(.accent)
            }
        }
    }
}

private struct LockScreenView: View {
    let sessionName: String
    let state: WorkoutActivityAttributes.ContentState
    let restIsOver: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 12) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(sessionName).font(.caption).foregroundStyle(.secondary)
                    Headline(state: state, restIsOver: restIsOver)
                }
                Spacer()
                if let rest = state.rest {
                    RestClock(rest: rest).font(.system(size: 40, weight: .semibold, design: .rounded))
                }
            }
            Actions(state: state)
        }
    }
}

struct Headline: View {
    let state: WorkoutActivityAttributes.ContentState
    let restIsOver: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            if let name = state.exerciseName {
                Text(name).font(.headline).lineLimit(1)
                Text("\(state.step) · \(state.target)").font(.subheadline).foregroundStyle(.secondary).lineLimit(1)
                if state.rest != nil, restIsOver {
                    Text(.restOver).font(.subheadline.weight(.semibold)).foregroundStyle(.tint)
                }
            } else {
                Text(.notificationAllDone).font(.headline)
            }
        }
    }
}

/// Counts down to the end of rest then up from it, by itself, without the app running.
struct RestClock: View {
    let rest: ClosedRange<Date>

    var body: some View {
        // A timer text claims all the width it is offered: the hidden one sets the real size.
        Text(verbatim: "00:00").hidden()
            .overlay(alignment: .trailing) { Text(rest.upperBound, style: .timer) }
            .lineLimit(1)
            .monospacedDigit()
            .multilineTextAlignment(.trailing)
            .foregroundStyle(.accent)
    }
}

private struct Actions: View {
    let state: WorkoutActivityAttributes.ContentState

    var body: some View {
        if state.exerciseName != nil {
            HStack {
                if state.canCompleteSet {
                    Button(intent: CompleteSetIntent()) {
                        Label(.sessionSetDone, systemImage: "checkmark").frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.borderedProminent)
                }
                if state.rest != nil {
                    Button(intent: SkipRestIntent()) {
                        Text(.restSkip).frame(maxWidth: .infinity)
                    }
                    .buttonStyle(.bordered)
                }
            }
            .controlSize(.large)
        }
    }
}
