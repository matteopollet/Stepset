import SwiftUI

/// The rest instrument. Three states, each with its own shape and color: resting (calm circle),
/// almost done (cookie), over (burst). The numerals thin as rest elapses, so progress reads
/// from a bench without reading the number.
struct RestInstrument: View {
    let rest: Rest
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        TimelineView(.periodic(from: rest.startedAt, by: 1)) { context in
            // A tick can land a hair before its second: the margin keeps the phase in step.
            let phase = rest.phase(at: context.date.addingTimeInterval(0.05))
            ZStack {
                TimelineView(.animation(minimumInterval: 1 / 30, paused: reduceMotion)) { frame in
                    BlobShape(phase: phase)
                        .fill(phase.fill)
                        .rotationEffect(reduceMotion ? .zero : rotation(at: frame.date))
                }
                .animation(reduceMotion ? nil : .smooth(duration: 0.6), value: phase)
                VStack(spacing: 0) {
                    Text(phase.label).font(.headline)
                    Text(rest.clock(at: context.date))
                        .font(.numeral(110, weight: weight(at: context.date, phase: phase)))
                        .contentTransition(.numericText(countsDown: phase != .overtime))
                        .animation(.default, value: context.date)
                }
                .foregroundStyle(phase == .overtime ? .white : .primary)
                .lineLimit(1)
                .minimumScaleFactor(0.2)
                // Keeps the numerals inside the burst's valleys.
                .containerRelativeFrame(.horizontal) { width, _ in width * 0.5 }
                .padding(.vertical)
                .accessibilityElement(children: .combine)
                .accessibilityAddTraits(.updatesFrequently)
            }
        }
        .aspectRatio(1, contentMode: .fit)
    }

    private func weight(at now: Date, phase: RestPhase) -> Font.Weight {
        guard phase != .overtime else { return .heavy }
        let steps: [Font.Weight] = [.heavy, .bold, .semibold, .medium, .regular, .light]
        let elapsed = now.timeIntervalSince(rest.startedAt) / max(1, Double(rest.durationSeconds))
        return steps[min(max(Int(elapsed * Double(steps.count)), 0), steps.count - 1)]
    }

    /// One turn every 24 s while resting, every 6 s once over.
    private func rotation(at now: Date) -> Angle {
        let resting = min(now, rest.endsAt).timeIntervalSince(rest.startedAt)
        let over = max(0, now.timeIntervalSince(rest.endsAt))
        return .degrees((resting / 24 + over / 6) * 360)
    }
}

private extension RestPhase {
    var label: LocalizedStringResource {
        switch self {
        case .resting: .restResting
        case .almostDone: .restAlmost
        case .overtime: .restOver
        }
    }

    var fill: AnyShapeStyle {
        switch self {
        case .resting: AnyShapeStyle(.tint.opacity(0.22))
        case .almostDone: AnyShapeStyle(Color.orange.opacity(0.35))
        case .overtime: AnyShapeStyle(.tint)
        }
    }
}

/// A circle whose edge waves into a nine-sided cookie or a twelve-point burst. The two waves
/// blend, so any phase morphs into any other.
private struct BlobShape: Shape {
    private var cookie: CGFloat
    private var burst: CGFloat

    init(phase: RestPhase) {
        cookie = phase == .almostDone ? 1 : 0
        burst = phase == .overtime ? 1 : 0
    }

    var animatableData: AnimatablePair<CGFloat, CGFloat> {
        get { AnimatablePair(cookie, burst) }
        set { (cookie, burst) = (newValue.first, newValue.second) }
    }

    func path(in rect: CGRect) -> Path {
        let center = CGPoint(x: rect.midX, y: rect.midY)
        let radius = min(rect.width, rect.height) / 2
        let points = (0..<360).map { degree in
            let angle = CGFloat(degree) * .pi / 180
            let wave = cookie * 0.06 * (1 - cos(9 * angle)) + burst * 0.09 * (1 - cos(12 * angle))
            return CGPoint(x: center.x + radius * (1 - wave) * cos(angle), y: center.y + radius * (1 - wave) * sin(angle))
        }
        var path = Path()
        path.addLines(points)
        path.closeSubpath()
        return path
    }
}
