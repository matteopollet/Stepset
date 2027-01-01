import XCTest

/// Walks through the app the way a workout does, on throwaway data (see `DemoData`).
@MainActor
final class StepsetUITests: XCTestCase {
    private var app: XCUIApplication!

    override func setUp() async throws {
        continueAfterFailure = false
        app = XCUIApplication()
        // Whatever the language of the simulator, so labels can be matched.
        app.launchArguments = ["-demo", "-AppleLanguages", "(en)", "-AppleLocale", "en_US"]
    }

    func testWorkoutFromTheNextSessionToTheHistory() {
        app.launch()
        snapshot("programs")
        app.buttons["start-next"].tap()
        allowNotifications()
        XCTAssertTrue(app.staticTexts["exercise-name"].waitForExistence(timeout: 5))
        snapshot("target")

        app.buttons["primary"].tap()
        XCTAssertTrue(app.buttons["Skip"].waitForExistence(timeout: 3))
        snapshot("rest")
        app.segmentedControls.buttons.element(boundBy: 1).tap()
        app.buttons["+30 s"].tap()
        app.buttons["Skip"].tap()

        app.buttons["load"].tap()
        XCTAssertTrue(app.buttons["numpad-done"].waitForExistence(timeout: 3))
        snapshot("numpad")
        app.buttons["9"].tap()
        app.buttons["0"].tap()
        app.buttons["numpad-done"].tap()
        XCTAssertTrue(app.buttons["load"].label.contains("90"))

        app.buttons["overview"].tap()
        XCTAssertTrue(app.staticTexts["Workout overview"].waitForExistence(timeout: 3))
        snapshot("overview")
        app.buttons["Close"].firstMatch.tap()

        app.buttons["session-menu"].tap()
        app.buttons["Finish workout"].tap()
        XCTAssertTrue(app.staticTexts["Timeline"].waitForExistence(timeout: 5))
        snapshot("workout")

        let workout = app.staticTexts["Push · Push Pull Legs"].firstMatch
        // Back in the list, a tap opens a workout, the same one again included.
        for _ in 0..<2 {
            app.navigationBars.buttons.firstMatch.tap()
            XCTAssertTrue(app.navigationBars["History"].waitForExistence(timeout: 3))
            workout.tap()
            XCTAssertTrue(app.staticTexts["Timeline"].waitForExistence(timeout: 3))
        }

        // In selection mode, it selects.
        app.navigationBars.buttons.firstMatch.tap()
        app.buttons["Select"].tap()
        // The row is a button there, which hides its texts.
        app.buttons.matching(NSPredicate(format: "label CONTAINS 'Push · Push Pull Legs'")).firstMatch.tap()
        XCTAssertTrue(app.navigationBars["1 selected"].waitForExistence(timeout: 3))
        snapshot("selection")
        app.buttons["Done"].tap()
        XCTAssertTrue(workout.waitForExistence(timeout: 3))
        workout.tap()
        XCTAssertTrue(app.staticTexts["Timeline"].waitForExistence(timeout: 3))
    }

    func testFreeSessionBecomesAProgram() {
        app.launchArguments.append("-empty")
        app.launch()
        snapshot("empty")
        app.buttons["free-session"].tap()
        allowNotifications()
        let name = app.textFields["exercise-name-field"]
        // The first tap may land while the session is still sliding in.
        app.buttons["primary"].tap()
        if !name.waitForExistence(timeout: 2) { app.buttons["primary"].tap() }
        XCTAssertTrue(name.waitForExistence(timeout: 3))
        name.tap()
        name.typeText("Squat")
        app.buttons["confirm"].tap()
        XCTAssertTrue(app.staticTexts["Squat"].waitForExistence(timeout: 3))
        app.buttons["primary"].tap()

        // The workout goes on behind the tabs, one tap away.
        app.buttons["Programs"].firstMatch.tap()
        XCTAssertTrue(app.buttons["resume"].waitForExistence(timeout: 3))
        snapshot("resume")
        app.buttons["resume"].tap()

        app.buttons["session-menu"].tap()
        app.buttons["Finish workout"].tap()
        XCTAssertTrue(app.alerts.buttons["Save"].waitForExistence(timeout: 3))
        app.alerts.buttons["Save"].tap()
        XCTAssertTrue(app.staticTexts["Timeline"].waitForExistence(timeout: 5))
        app.tabBars.buttons["Programs"].tap()
        XCTAssertTrue(app.buttons["start-next"].waitForExistence(timeout: 3))
    }

    func testImportAndTabs() {
        app.launch()
        app.buttons["add-program"].tap()
        let field = app.descendants(matching: .any)["import-text"].firstMatch
        XCTAssertTrue(field.waitForExistence(timeout: 3))
        snapshot("import")
        field.tap()
        field.typeText(#"{"name":"Imported","sessions":[{"name":"A","exercises":[{"name":"Row","sets":3,"reps":"8-10"}]}]}"#)
        app.buttons["import-read"].tap()
        XCTAssertTrue(app.buttons["bottom-action"].waitForExistence(timeout: 3))
        snapshot("review")
        app.buttons["bottom-action"].tap()
        XCTAssertTrue(app.navigationBars["Imported"].waitForExistence(timeout: 3))
        snapshot("program")

        for tab in ["Stats", "History", "Settings"] {
            app.tabBars.buttons[tab].tap()
            XCTAssertTrue(app.navigationBars[tab].waitForExistence(timeout: 3))
            snapshot(tab.lowercased())
        }
    }

    func testRestInFrench() {
        app.launchArguments = ["-demo", "-AppleLanguages", "(fr)", "-AppleLocale", "fr_FR"]
        app.launch()
        app.buttons["start-next"].tap()
        allowNotifications()
        XCTAssertTrue(app.staticTexts["exercise-name"].waitForExistence(timeout: 5))
        app.buttons["primary"].tap()
        XCTAssertTrue(app.buttons["Passer"].waitForExistence(timeout: 3))

        // The Live Activity, in the Dynamic Island: its button completes the set without the app.
        XCUIDevice.shared.press(.home)
        let springboard = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        Thread.sleep(forTimeInterval: 2)
        snapshot("island", of: XCUIScreen.main)
        springboard.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0))
            .withOffset(CGVector(dx: 0, dy: 38)).press(forDuration: 1.2)
        let done = springboard.buttons["Série faite"]
        XCTAssertTrue(done.waitForExistence(timeout: 5))
        snapshot("expanded", of: XCUIScreen.main)
        done.tap()
        Thread.sleep(forTimeInterval: 2)
        app.activate()
        XCTAssertTrue(app.staticTexts["Série 2 sur 4"].waitForExistence(timeout: 5))

        // Rest is 150 s: down to a few seconds, then over.
        let shorter = app.buttons["−15 s"]
        XCTAssertTrue(shorter.waitForExistence(timeout: 3))
        for _ in 0..<9 { shorter.tap() }
        let almost = app.descendants(matching: .any).matching(NSPredicate(format: "label BEGINSWITH 'Prépare-toi'")).firstMatch
        XCTAssertTrue(almost.waitForExistence(timeout: 15))
        snapshot("almost")
        let over = app.descendants(matching: .any).matching(NSPredicate(format: "label BEGINSWITH 'Repos terminé'")).firstMatch
        XCTAssertTrue(over.waitForExistence(timeout: 15))
        snapshot("over")

        // A Live Activity left behind would make iOS relaunch the app, without its arguments,
        // as the next run installs it.
        app.buttons["session-menu"].tap()
        app.buttons["Terminer la séance"].tap()
        XCTAssertTrue(app.buttons["session-menu"].waitForNonExistence(timeout: 5))
        Thread.sleep(forTimeInterval: 1)
    }

    private func allowNotifications() {
        // The system alert speaks the simulator's language, not the app's; "Allow" comes last.
        let buttons = XCUIApplication(bundleIdentifier: "com.apple.springboard").alerts.buttons
        let allow = buttons.element(boundBy: 1)
        if allow.waitForExistence(timeout: 3) { allow.tap() }
    }

    private func snapshot(_ name: String, of provider: (any XCUIScreenshotProviding)? = nil) {
        // Lets animations settle.
        Thread.sleep(forTimeInterval: 0.8)
        let attachment = XCTAttachment(screenshot: (provider ?? app).screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}
