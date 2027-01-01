import SwiftData
import SwiftUI
import UserNotifications

struct SettingsView: View {
    private static let restChoices = [45, 60, 90, 120, 150, 180, 240]

    @Environment(\.modelContext) private var context
    @Environment(\.openURL) private var openURL
    @Environment(\.scenePhase) private var scenePhase

    @AppStorage(Preferences.unit) private var unit = WeightUnit.kg
    @AppStorage(Preferences.defaultRest) private var defaultRest = 90
    @AppStorage(Preferences.keepScreenOn) private var keepScreenOn = true
    @AppStorage(Preferences.vibrate) private var vibrate = true
    @AppStorage(Preferences.sound) private var sound = true
    @AppStorage(Preferences.alarm) private var alarm = false

    @State private var notificationsDenied = false
    @State private var isAlarmDenied = false
    @State private var backup: JSONFile?
    @State private var isRestoring = false
    @State private var message: String?

    var body: some View {
        NavigationStack {
            Form {
                Section(.navPrograms) {
                    Picker(.settingsUnits, selection: $unit) {
                        ForEach(WeightUnit.allCases, id: \.self) { Text($0.label).tag($0) }
                    }
                    Picker(.settingsDefaultRest, selection: $defaultRest) {
                        ForEach(Self.restChoices, id: \.self) { Text(formatClock($0)).tag($0) }
                    }
                    toggle(.settingsKeepScreenOn, .settingsKeepScreenOnBody, $keepScreenOn)
                }
                Section {
                    toggle(.settingsSound, .settingsSoundBody, $sound)
                    toggle(.settingsVibrate, .settingsVibrateBody, $vibrate)
                    toggle(.settingsAlarm, .settingsAlarmBody, Binding(get: { alarm }, set: setAlarm))
                } footer: {
                    if notificationsDenied && !alarm {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(.settingsNotificationsDenied).foregroundStyle(.red)
                            Button(.actionOpenSettings, action: openSettings).font(.footnote)
                        }
                    }
                }
                Section(.settingsData) {
                    DetailButton(.settingsBackup, body: .settingsBackupBody, systemImage: "square.and.arrow.down") {
                        let context = context
                        backup = JSONFile(name: "stepset") { context.makeBackup().encode(unit: Preferences.currentUnit) }
                    }
                    DetailButton(.settingsRestore, body: .settingsRestoreBody, systemImage: "arrow.counterclockwise") {
                        isRestoring = true
                    }
                }
                Section {
                    DetailButton(.settingsLanguage, body: .settingsLanguageBody, systemImage: "globe", action: openSettings)
                } header: {
                    Text(.settingsAbout)
                } footer: {
                    Text(.settingsAboutBody)
                }
            }
            .navigationTitle(.navSettings)
        }
        .fileExporter(
            isPresented: $backup.isPresent, item: backup, contentTypes: [.json],
            defaultFilename: String(localized: .backupFileName(Date.now.formatted(.iso8601.year().month().day())))
        ) { result in
            if case .success = result { message = String(localized: .backupDone) } else { message = String(localized: .backupFailed) }
        }
        .fileImporter(isPresented: $isRestoring, allowedContentTypes: [.json, .plainText]) { result in
            message = restore(from: result)
        }
        .alert(message ?? "", isPresented: $message.isPresent) {}
        .alert(.settingsAlarmDenied, isPresented: $isAlarmDenied) {
            Button(.actionCancel, role: .cancel) {}
            Button(.actionOpenSettings, action: openSettings)
        }
        .task(id: scenePhase) {
            notificationsDenied = await UNUserNotificationCenter.current().notificationSettings().authorizationStatus == .denied
        }
    }

    private func toggle(_ title: LocalizedStringResource, _ detail: LocalizedStringResource, _ isOn: Binding<Bool>) -> some View {
        Toggle(isOn: isOn) {
            Text(title)
            Text(detail)
        }
    }

    /// The alarm only turns on once iOS allows it.
    private func setAlarm(_ isOn: Bool) {
        alarm = isOn
        guard isOn else { return }
        Task {
            guard await !RestAlerts.requestAlarms() else { return }
            alarm = false
            isAlarmDenied = true
        }
    }

    private func restore(from result: Result<URL, any Error>) -> String {
        guard let text = try? result.get().readUserFile(), let backup = Backup.decode(text) else {
            return String(localized: .restoreFailed)
        }
        let added = context.restore(backup)
        guard added.programs + added.workouts > 0 else { return String(localized: .restoreNothing) }
        return String(localized: .restoreDone(
            String(localized: .programsCount(added.programs)), String(localized: .sessionsCount(added.workouts))
        ))
    }

    private func openSettings() {
        if let url = URL(string: UIApplication.openSettingsURLString) { openURL(url) }
    }
}
