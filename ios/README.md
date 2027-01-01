# Stepset for iOS

The SwiftUI version of Stepset. It shares no code with the Android app, but follows the same
workout logic and reads and writes the same program and backup JSON.

Requires Xcode 27 and iOS 26.1 or later. No third-party dependencies.

## Run

Open `Stepset.xcodeproj` and run the `Stepset` scheme. On a real iPhone, first pick your team under
Signing & Capabilities for both `Stepset` and `StepsetWidgets`. If the bundle identifier is taken,
change it in both targets: the widget's must start with the app's. The App Group through which the
app feeds its widgets has to be yours too: set `APP_GROUP_IDENTIFIER` in the project's build settings.

Debug builds accept two launch arguments: `-demo` runs on throwaway sample data, `-demo -empty` on
an empty store.

## Test

```sh
xcodebuild test -project Stepset.xcodeproj -scheme Stepset \
  -destination 'platform=iOS Simulator,name=iPhone 18 Pro'
```

The simulator refuses AlarmKit without asking: the rest alarm can only be tried on a real iPhone.

## Layout

- `Stepset/Domain`: workout logic, pure functions covered by `StepsetTests`
- `Stepset/Format`: program and backup JSON
- `Stepset/Data`: SwiftData models, queries and preferences
- `Stepset/Session`: the running workout, rest alerts and Live Activity
- `Stepset/UI`: screens, which only call the domain's transitions
- `Shared`: code and strings (English and French) used by both the app and the widget
- `StepsetWidgets`: Home Screen and Lock Screen widgets, and the Live Activity. The app writes them a
  `WidgetSnapshot` whenever it leaves the screen; they never open the database
