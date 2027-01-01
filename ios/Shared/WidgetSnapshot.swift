import Foundation

/// What the Home Screen widgets show. The app writes it to the container it shares with the
/// widgets whenever it leaves the screen, so they never open the database themselves.
struct WidgetSnapshot: Codable, Equatable {
    struct Active: Codable, Equatable {
        var sessionName: String
        var content: WorkoutActivityAttributes.ContentState
        var doneSets: Int
        var plannedSets: Int
    }

    struct Next: Codable, Equatable {
        var programName: String
        var sessionName: String
        var exercises: [String]
    }

    struct Workout: Codable, Equatable, Identifiable {
        var id: UUID
        var name: String
        var finishedAt: Date
        var duration: TimeInterval
        var volumeKg: Double
        var setCount: Int
    }

    struct Lift: Codable, Equatable, Identifiable {
        var id: String
        var name: String
        /// "+7.5 kg", already localized by the app, like every other label here.
        var verdict: String
        var needsAttention: Bool
        /// The best sets of the last workouts, oldest first.
        var points: [ExercisePoint]
    }

    var unit = WeightUnit.kg
    var active: Active?
    var next: Next?
    /// Newest first: the last two months, and the last few workouts whatever their age.
    var workouts: [Workout] = []
    /// When every workout finished, for the rhythm.
    var finishedDates: [Date] = []
    /// Moving ones first, then those that need attention.
    var lifts: [Lift] = []
}

extension WidgetSnapshot {
    private static let url: URL? = {
        guard let group = Bundle.main.object(forInfoDictionaryKey: "StepsetAppGroup") as? String else { return nil }
        return FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group)?.appending(path: "widgets.json")
    }()

    /// Nil until the app has written one.
    static func load() -> WidgetSnapshot? {
        guard let url, let data = try? Data(contentsOf: url) else { return nil }
        return try? JSONDecoder().decode(WidgetSnapshot.self, from: data)
    }

    func save() throws {
        guard let url = Self.url else { throw CocoaError(.fileNoSuchFile) }
        try JSONEncoder().encode(self).write(to: url, options: .atomic)
    }
}

/// Where a tap on a widget leads.
enum WidgetLink: Equatable {
    case workout, programs, stats, history
    case record(UUID)

    private static let scheme = "stepset"

    var url: URL {
        let path = switch self {
        case .workout: "workout"
        case .programs: "programs"
        case .stats: "stats"
        case .history: "history"
        case .record(let id): "history/\(id.uuidString)"
        }
        return URL(string: "\(Self.scheme)://\(path)")!
    }

    init?(_ url: URL) {
        guard url.scheme == Self.scheme else { return nil }
        switch url.host() {
        case "workout": self = .workout
        case "programs": self = .programs
        case "stats": self = .stats
        case "history": self = UUID(uuidString: url.lastPathComponent).map(WidgetLink.record) ?? .history
        default: return nil
        }
    }
}
