import Foundation

/// Keys and defaults of the user's settings, kept in `UserDefaults`. Views bind to them with
/// `@AppStorage`; everything else reads them here.
enum Preferences {
    static let unit = "unit"
    static let defaultRest = "defaultRestSeconds"
    static let keepScreenOn = "keepScreenOn"
    static let vibrate = "vibrate"
    static let sound = "sound"
    static let alarm = "alarm"
    /// The program whose sessions rotate on the home screen's next-up suggestion.
    static let routineProgram = "routineProgramID"

    static func registerDefaults() {
        UserDefaults.standard.register(defaults: [
            unit: WeightUnit.kg.rawValue, defaultRest: 90, keepScreenOn: true, vibrate: true, sound: true, alarm: false,
        ])
    }

    static var currentUnit: WeightUnit { UserDefaults.standard.string(forKey: unit).flatMap(WeightUnit.init) ?? .kg }
    static var pinnedRoutine: UUID? { UserDefaults.standard.string(forKey: routineProgram).flatMap(UUID.init) }
    static var defaultRestSeconds: Int { UserDefaults.standard.integer(forKey: defaultRest) }

    static func isOn(_ key: String) -> Bool { UserDefaults.standard.bool(forKey: key) }
}
