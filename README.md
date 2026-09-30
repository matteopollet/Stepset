# Stepset

Run any strength program, one step at a time.

Stepset is a native Android app that takes a training program from anywhere — ChatGPT, Claude, Gemini, a coach, a note — and turns it into a workout you can execute in the gym with one hand and a glance. It is a program runner, not a social fitness app: import, review, train, keep your history, export.

## Why

- **Import instead of retyping.** Stepset publishes an open [program format](docs/format.md) and gives you a ready-to-copy prompt, so any AI answers in a shape the app reads directly. Paste it, share it to the app, or open a file.
- **The plan is a proposal.** Did 10 reps instead of 12? Stopped after three sets? Took the machine that was free? Every deviation is one tap: correct a set during rest, finish an exercise early, add a set, pick any exercise next, swap or add one, undo.
- **Keep progressing.** Stepset compares each exercise to last time and proposes the next step — one more rep inside the rep range, or a small load bump once you topped it — as the default target on the first set ([details](docs/progression.md)).
- **Built for the gym floor.** One full-screen step per set, a thumb-sized "Set done" button, a rest timer readable from the bench, and a lock-screen countdown with vibrations when the phone is in your pocket.
- **Yours, offline.** No account, no server. Everything stays on the device and works without network. Programs export back to the same open format.
- **At home on a Pixel.** Material 3 Expressive, dynamic color, dark theme, French and English, kg and lb.

## Building

Requirements: JDK 21 and the Android SDK (platform 37).

```sh
./gradlew assembleDebug          # build the app
./gradlew testDebugUnitTest      # unit tests (format codec, workout state machine)
./gradlew lintDebug              # Android lint
```

The debug APK lands in `app/build/outputs/apk/debug/`.

## Project layout

```
app/src/main/java/io/github/matteopollet/stepset/
  domain/     Program model and the workout state machine (pure Kotlin, fully tested)
  format/     The portable JSON format: forgiving decoder, canonical encoder
  data/       Room database, repositories, settings (DataStore)
  session/    Active workout controller and the foreground service (rest timer)
  ui/         Jetpack Compose screens and the Material 3 Expressive theme
docs/format.md   Program format specification
docs/progression.md  How next-set suggestions are computed
PRODUCT.md       Product intent and principles
DESIGN.md        Design system: tokens, components, rules
```

## Contributing

Issues and pull requests are welcome. Please keep the workout state machine pure and covered by tests, follow `DESIGN.md` for UI work, and add strings in both `values/` and `values-fr/`.

## License

[MIT](LICENSE). Google Sans Flex is bundled under the [SIL Open Font License](third_party/google-sans-flex/OFL.txt).
