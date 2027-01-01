import Charts
import SwiftUI

/// The recent best sets as a bare line; it dips exactly when the verdict does.
struct Sparkline: View {
    let points: [ExercisePoint]

    var body: some View {
        Chart(Array(points.enumerated()), id: \.offset) { index, point in
            LineMark(x: .value("", index), y: .value("", point.chartScore))
                .lineStyle(StrokeStyle(lineWidth: 2.5, lineCap: .round, lineJoin: .round))
        }
        .chartYScale(domain: .automatic(includesZero: false))
        .chartXAxis(.hidden)
        .chartYAxis(.hidden)
        .accessibilityHidden(true)
    }
}
