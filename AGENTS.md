# Working on Stepset

## Environment

- JDK 21: `export JAVA_HOME=/opt/homebrew/opt/openjdk@21`
- Android SDK: `~/Library/Android/sdk` (set in the untracked `local.properties` as `sdk.dir`)
- Emulator: `~/Library/Android/sdk/emulator/emulator -avd Pixel_9_API_37`

## Verify

```sh
./gradlew testDebugUnitTest lintDebug assembleDebug
~/Library/Android/sdk/platform-tools/adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Lint must report 0 errors. The remaining warnings are dependency versions newer than the pinned ones; versions are only bumped once they are at least 7 days old.

## Conventions

- Workout logic lives in `domain/WorkoutTransitions.kt` as pure functions with unit tests; UI only calls transitions.
- Every user-facing string exists in `values/strings.xml` and `values-fr/strings.xml`.
- UI follows `DESIGN.md` (Material 3 Expressive, dynamic color, the four numeral sizes).
- Commits: small and regular, plain messages, no tool or agent attribution.
