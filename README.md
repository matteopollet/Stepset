# Stepset

Run any strength program, one step at a time.

Stepset is a native Android app that turns any training program — from ChatGPT, Claude, Gemini, a coach, or written by hand — into a workout you can run in the gym with one hand and a glance. Offline-first, no account, open formats.

<p align="center">
  <img src="docs/screenshots/programs.png" width="23%" alt="Programs screen" />
  <img src="docs/screenshots/session.png" width="23%" alt="Active set screen" />
  <img src="docs/screenshots/rest.png" width="23%" alt="Rest timer screen" />
  <img src="docs/screenshots/stats.png" width="23%" alt="Stats screen" />
</p>

## Install

Download the latest APK from [Releases](https://github.com/matteopollet/Stepset/releases/latest) (Android 10+).

## Why

- **Import, write, or just start.** Use the open [program format](docs/format.md) and built-in AI prompt, build a program by hand, or start a free session and save it afterwards.
- **The plan is a proposal.** Correct reps during rest, swap or reorder exercises, pair two into a superset, keep separate history per gym machine, add sets, or undo — everything is one tap.
- **Keep progressing.** Double progression proposes the next rep or load bump on the first working set ([details](docs/progression.md)), and the Stats tab tracks weekly rhythm and lift trends.
- **Built for the gym floor.** One full-screen step per set, a thumb-sized "Set done" button, and a rest countdown with vibrations, chime, and lock-screen timer.
- **Yours, offline.** No account, no server. Export programs and history to JSON, or back up and restore everything in a single file.
- **At home on a Pixel.** Material 3 Expressive, dynamic color, dark theme, English and French, kg and lb.

## Building

Requirements: JDK 21 and the Android SDK (platform 37).

```sh
./gradlew assembleDebug          # debug APK in app/build/outputs/apk/debug/
./gradlew assembleRelease        # release APK (signed if keystore.properties or env vars are set)
./gradlew testDebugUnitTest      # unit tests
./gradlew lintDebug              # Android lint
```

Pushing a tag matching `v*` (for example `v0.1.0`) runs tests, lint, builds a signed release APK, and publishes a GitHub Release automatically.

## Project layout

```
app/src/main/java/io/github/matteopollet/stepset/
  domain/      Program model, progression, stats, and workout state machine (pure Kotlin)
  format/      Portable JSON codecs for programs, workouts, history, and backups
  data/        Room database, repositories, backup service, settings (DataStore)
  session/     Active workout controller and foreground rest-timer service
  ui/          Jetpack Compose screens and Material 3 Expressive theme
docs/          Format specification, progression rules, screenshots
tools/         Strive backup to Stepset history converter
PRODUCT.md     Product intent and principles
DESIGN.md      Design system: tokens, components, rules
```

## Contributing

Issues and pull requests are welcome. Keep the workout state machine pure and covered by tests, follow `DESIGN.md` for UI work, and add strings in both `values/` and `values-fr/`.

## License

[MIT](LICENSE). Google Sans Flex is bundled under the [SIL Open Font License](third_party/google-sans-flex/OFL.txt).
