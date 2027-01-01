import Foundation

/// One calendar month of workouts, laid out in weeks.
struct MonthSummary: Equatable {
    let name: String
    let count: Int
    let previousCount: Int
    let duration: TimeInterval
    let volumeKg: Double
    let today: Int
    let trainedDays: Set<Int>
    /// Rows of seven days, nil outside the month.
    let weeks: [[Int?]]
    /// One letter each, from the calendar's first day of the week.
    let weekdays: [String]

    init(workouts: [WidgetSnapshot.Workout], on date: Date, calendar: Calendar = .current) {
        let month = calendar.dateInterval(of: .month, for: date) ?? DateInterval(start: date, duration: 0)
        let previousStart = calendar.date(byAdding: .month, value: -1, to: month.start) ?? month.start
        // Half-open: an interval's own `contains` counts midnight of the next month in.
        let current = workouts.filter { (month.start..<month.end).contains($0.finishedAt) }

        name = date.formatted(Date.FormatStyle(calendar: calendar).month(.wide)).localizedCapitalized
        count = current.count
        previousCount = workouts.count { (previousStart..<month.start).contains($0.finishedAt) }
        duration = current.reduce(0) { $0 + $1.duration }
        volumeKg = current.reduce(0) { $0 + $1.volumeKg }
        today = calendar.component(.day, from: date)
        trainedDays = Set(current.map { calendar.component(.day, from: $0.finishedAt) })

        let dayCount = calendar.range(of: .day, in: .month, for: date)?.count ?? 0
        let leading = (calendar.component(.weekday, from: month.start) - calendar.firstWeekday + 7) % 7
        var cells: [Int?] = Array(repeating: nil, count: leading) + (0..<dayCount).map { $0 + 1 }
        cells += Array(repeating: nil, count: (7 - cells.count % 7) % 7)
        weeks = stride(from: 0, to: cells.count, by: 7).map { Array(cells[$0..<$0 + 7]) }
        let symbols = calendar.veryShortStandaloneWeekdaySymbols
        weekdays = (0..<7).map { symbols[(calendar.firstWeekday - 1 + $0) % 7] }
    }
}
