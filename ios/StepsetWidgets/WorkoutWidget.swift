import AppIntents
import SwiftUI
import WidgetKit

/// The workout in progress, with the Live Activity's buttons; between workouts, the next session.
struct WorkoutWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: "workout", provider: SnapshotProvider()) { WorkoutWidgetView(entry: $0).widgetBackground() }
            .configurationDisplayName(.widgetWorkoutName)
            .description(.widgetWorkoutBody)
            .supportedFamilies([.systemSmall, .systemMedium, .accessoryRectangular])
    }
}

private struct WorkoutWidgetView: View {
    @Environment(\.widgetFamily) private var family
    let entry: SnapshotEntry

    var body: some View {
        Group {
            if let active = entry.snapshot.active {
                let isRestOver = active.content.rest.map { $0.upperBound <= entry.date } ?? false
                switch family {
                case .accessoryRectangular: ActiveRectangle(active: active)
                case .systemSmall: ActiveSmall(active: active, isRestOver: isRestOver)
                default: ActiveMedium(active: active, isRestOver: isRestOver)
                }
            } else if let next = entry.snapshot.next {
                switch family {
                case .accessoryRectangular: NextRectangle(next: next)
                case .systemSmall: NextSmall(next: next)
                default: NextMedium(next: next)
                }
            } else if family == .accessoryRectangular {
                Label("Stepset", systemImage: "dumbbell.fill").font(.headline)
            } else {
                EmptyNote(systemImage: "dumbbell.fill", text: .widgetNoProgram)
            }
        }
        .widgetURL((entry.snapshot.active == nil ? WidgetLink.programs : .workout).url)
    }
}

// MARK: - In progress

private struct ActiveSmall: View {
    let active: WidgetSnapshot.Active
    let isRestOver: Bool

    var body: some View {
        let content = active.content
        VStack(alignment: .leading, spacing: 0) {
            WidgetTitle(content.exerciseName == nil ? active.sessionName : content.step)
            Text(content.exerciseName ?? String(localized: .notificationAllDone))
                .font(.headline)
                .lineLimit(content.rest == nil ? 2 : 1)
                .minimumScaleFactor(0.8)
            Text(content.target).font(.subheadline).foregroundStyle(.secondary).lineLimit(1).minimumScaleFactor(0.8)
            Spacer(minLength: 0)
            if let rest = content.rest {
                HStack(alignment: .firstTextBaseline) {
                    Text(isRestOver ? .restOver : .restResting).font(.caption).foregroundStyle(.secondary).lineLimit(2)
                    Spacer(minLength: 4)
                    RestClock(rest: rest).font(.numeral(.title2))
                }
                Spacer(minLength: 0)
            }
            WorkoutButtons(content: content, isCompact: true)
        }
    }
}

private struct ActiveMedium: View {
    let active: WidgetSnapshot.Active
    let isRestOver: Bool

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(alignment: .top) {
                VStack(alignment: .leading, spacing: 1) {
                    WidgetTitle(active.sessionName)
                    Headline(state: active.content, restIsOver: false)
                }
                Spacer(minLength: 8)
                if let rest = active.content.rest {
                    VStack(alignment: .trailing, spacing: 0) {
                        Text(isRestOver ? .restOver : .restResting).font(.caption).foregroundStyle(.secondary)
                        RestClock(rest: rest).font(.numeral(32))
                    }
                }
            }
            Spacer(minLength: 6)
            ProgressView(value: Double(active.doneSets), total: Double(max(active.plannedSets, active.doneSets, 1)))
                .widgetAccentable()
            Spacer(minLength: 6)
            WorkoutButtons(content: active.content, isCompact: false)
        }
    }
}

private struct WorkoutButtons: View {
    let content: WorkoutActivityAttributes.ContentState
    let isCompact: Bool

    var body: some View {
        HStack(spacing: 8) {
            if content.exerciseName != nil, content.canCompleteSet {
                Button(intent: CompleteSetIntent()) {
                    label(.sessionSetDone, "checkmark", showsTitle: !isCompact || content.rest == nil)
                }
                .buttonStyle(.borderedProminent)
            }
            if content.rest != nil {
                Button(intent: SkipRestIntent()) { label(.restSkip, "forward.end.fill", showsTitle: !isCompact) }
                    .buttonStyle(.bordered)
            }
        }
        .buttonBorderShape(.capsule)
    }

    private func label(_ title: LocalizedStringResource, _ systemImage: String, showsTitle: Bool) -> some View {
        HStack(spacing: 6) {
            Image(systemName: systemImage)
            if showsTitle { Text(title).lineLimit(1).minimumScaleFactor(0.8) }
        }
        .font(.subheadline.weight(.semibold))
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(Text(title))
    }
}

private struct ActiveRectangle: View {
    let active: WidgetSnapshot.Active

    var body: some View {
        let content = active.content
        VStack(alignment: .leading, spacing: 0) {
            Text(content.exerciseName ?? String(localized: .notificationAllDone)).font(.headline).widgetAccentable()
            if content.exerciseName != nil { Text(content.target) }
            if let rest = content.rest {
                HStack(spacing: 4) {
                    Image(systemName: "timer")
                    Text(rest.upperBound, style: .timer).monospacedDigit()
                }
            } else {
                Text(content.step).foregroundStyle(.secondary)
            }
        }
        .lineLimit(1)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

// MARK: - Next session

private struct NextSmall: View {
    let next: WidgetSnapshot.Next

    var body: some View {
        VStack(alignment: .leading, spacing: 2) {
            NextHeadline(next: next)
            Spacer(minLength: 0)
            StartButton()
        }
    }
}

private struct NextMedium: View {
    private static let shown = 4
    let next: WidgetSnapshot.Next

    var body: some View {
        // The last line says how many are left, unless a single one is: it may as well be named.
        let names = next.exercises.count > Self.shown ? next.exercises.prefix(Self.shown - 1) : next.exercises[...]
        HStack(spacing: 16) {
            VStack(alignment: .leading, spacing: 2) {
                NextHeadline(next: next)
                Spacer(minLength: 0)
                StartButton()
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            VStack(alignment: .leading, spacing: 8) {
                ForEach(Array(names.enumerated()), id: \.offset) { Text($0.element) }
                if names.count < next.exercises.count {
                    Text(.widgetMoreExercises(next.exercises.count - names.count)).foregroundStyle(.secondary)
                }
            }
            .font(.footnote)
            .lineLimit(1)
            .minimumScaleFactor(0.85)
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }
}

private struct NextHeadline: View {
    let next: WidgetSnapshot.Next

    var body: some View {
        WidgetTitle(.nextSessionLabel)
        Text(next.sessionName).font(.title2.weight(.bold)).lineLimit(2).minimumScaleFactor(0.7)
        Text(next.programName).font(.caption).foregroundStyle(.secondary).lineLimit(1)
    }
}

private struct StartButton: View {
    var body: some View {
        Button(intent: StartNextIntent()) {
            HStack(spacing: 6) {
                Image(systemName: "play.fill")
                Text(.actionStart).lineLimit(1)
            }
            .font(.subheadline.weight(.semibold))
            .frame(maxWidth: .infinity)
        }
        .buttonStyle(.borderedProminent)
        .buttonBorderShape(.capsule)
    }
}

private struct NextRectangle: View {
    let next: WidgetSnapshot.Next

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(.nextSessionLabel).foregroundStyle(.secondary)
            Text(next.sessionName).font(.headline).widgetAccentable()
            Text(.exercisesCount(next.exercises.count))
        }
        .lineLimit(1)
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}
