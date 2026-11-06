# Stepset program format, version 1

A small, portable JSON format for strength-training programs. Stepset imports it, exports it, and hands it to AI assistants so that any program can be converted once and run anywhere.

## Example

```json
{
  "format": "stepset.program",
  "version": 1,
  "name": "Upper / Lower",
  "unit": "kg",
  "sessions": [
    {
      "name": "Upper",
      "exercises": [
        {
          "name": "Bench press",
          "sets": [
            { "reps": 10, "load": 40, "type": "warmup" },
            { "reps": "6-8", "load": 80, "rir": 2 },
            { "reps": "6-8", "load": 80, "rir": 2 },
            { "reps": "6-8", "load": 80, "rir": 2 }
          ],
          "rest": 150
        },
        { "name": "Pull-up", "sets": 3, "reps": "AMRAP", "rest": 120 }
      ]
    },
    {
      "name": "Lower",
      "exercises": [
        {
          "name": "Squat",
          "sets": 4,
          "reps": 5,
          "load": 100,
          "rir": 2,
          "rest": 180,
          "notes": "Pause at the bottom",
          "instructions": "Big breath, brace your core\nBreak hips and knees together\nHips below knees at the bottom"
        }
      ]
    }
  ]
}
```

## Fields

### Program

| Field | Type | Required | Notes |
|---|---|---|---|
| `format` | string | no | Always `"stepset.program"`. |
| `version` | integer | no | `1`. Readers reject versions they do not know. |
| `name` | string | yes | |
| `unit` | string | no | `"kg"` (default) or `"lb"`. Applies to every `load`. |
| `sessions` | array of Session | yes | E.g. Push / Pull / Legs. |

### Session

| Field | Type | Required |
|---|---|---|
| `name` | string | yes |
| `exercises` | array of Exercise | yes |

### Exercise

| Field | Type | Required | Notes |
|---|---|---|---|
| `name` | string | yes | Exercises with the same name share their history. |
| `sets` | integer or array of Set | no | A count of identical sets using the exercise-level `reps`, `load`, `rir` and `rpe`, or one object per set when sets differ. Defaults to one set. |
| `reps` | Reps | no | Default for every set. |
| `load` | number | no | Default for every set. Omit for bodyweight. |
| `rir` | integer | no | Reps in reserve. |
| `rpe` | number | no | Rate of perceived exertion. |
| `rest` | Rest | no | Rest after each set. |
| `notes` | string | no | |
| `instructions` | string or array of strings | no | How to perform the exercise: a few short cues, one per line. An array joins into lines. |
| `loadStep` | number | no | Load increment for progression suggestions, in `unit`. Pick it per exercise — big lifts around `2.5` kg, small isolations `1`–`1.25` kg, `0` to keep progressing through reps only (e.g. bodyweight). Defaults to `2.5` kg / `5` lb. |
| `repCap` | integer | no | Reps to reach on every working set before the suggested load increases. Defaults to the top of the `reps` range; set it higher to keep an exercise progressing through reps longer (e.g. `15`–`20` on isolation work). |
| `alternateWithNext` | boolean | no | `true` alternates this exercise set by set with the next one (a superset), resting after each set. Ignored on the last exercise. |

### Set

`reps`, `load`, `rir` and `rpe` as above (missing values fall back to the exercise-level ones), plus `type`: `"normal"` (default), `"warmup"`, `"drop"` or `"failure"`.

### Reps

A number (`12`), a range (`"8-10"`, `"8–10"`, `"8 to 10"`), at least a number (`"10+"`), or `"AMRAP"`.

### Rest

Seconds (`90`) or a duration string: `"90s"`, `"2min"`, `"2 min 30"`, `"1:30"`.

## Reading rules

Readers should be forgiving, because programs are often written by people or AI assistants:

- JSON may be wrapped in prose or Markdown code fences; the outermost object is used.
- Comments and trailing commas are accepted; unknown fields are ignored.
- Loads are converted to kilograms internally; writers always emit a `unit`.

## Writing rules

Writers emit the canonical form: `format`, `version` and `unit` present, identical sets collapsed into a count, and differing sets listed explicitly. Encoding then decoding a program yields the same program.

## Workout export: `stepset.workout`

Finished workouts share as a JSON document in the same vocabulary, so a workout can be handed to an AI for analysis and compared against its program.

```json
{
  "format": "stepset.workout",
  "version": 1,
  "name": "Upper",
  "program": "Upper / Lower",
  "unit": "kg",
  "started": "2026-09-28T18:32:00+02:00",
  "duration": 2820,
  "volume": 5240,
  "exercises": [
    {
      "name": "Bench press",
      "rest": 150,
      "planned": [
        { "reps": 10, "load": 40, "type": "warmup" },
        { "reps": "6-8", "load": 80, "rir": 2 },
        { "reps": "6-8", "load": 80, "rir": 2 },
        { "reps": "6-8", "load": 80, "rir": 2 }
      ],
      "performed": [
        { "reps": 10, "load": 40, "type": "warmup", "at": "2026-09-28T18:33:41+02:00" },
        { "reps": 8, "load": 80, "rir": 2, "at": "2026-09-28T18:36:12+02:00" },
        { "reps": 8, "load": 80, "rir": 2, "at": "2026-09-28T18:39:05+02:00" },
        { "reps": 6, "load": 80, "rir": 0, "at": "2026-09-28T18:42:50+02:00" }
      ]
    },
    {
      "name": "Pull-up",
      "skipped": true,
      "planned": [{ "reps": "AMRAP" }, { "reps": "AMRAP" }, { "reps": "AMRAP" }],
      "performed": []
    }
  ]
}
```

| Field | Type | Notes |
|---|---|---|
| `name` | string | Session name. |
| `program` | string | Program it came from, if any. |
| `unit` | string | `"kg"` or `"lb"`. Applies to every `load` and to `volume`. |
| `started` | string | ISO 8601 local date-time with offset. |
| `duration` | integer | Seconds from start to finish. |
| `volume` | number | Total tonnage in `unit`, warm-ups excluded. |

### Workout exercise

| Field | Type | Notes |
|---|---|---|
| `name` | string | |
| `replaced` | string | Name of the exercise it was swapped from, if any. |
| `skipped` | boolean | Present and `true` when nothing was logged. |
| `rest` | integer | Planned rest between sets, seconds. |
| `notes` | string | |
| `instructions` | string | How-to cues from the program, one per line. Absent when the exercise was swapped (`replaced`). |
| `loadStep` | number | Progression step from the program, in `unit`. |
| `repCap` | integer | Rep ceiling from the program. |
| `planned` | array of Set | Same Set shape as `stepset.program` (`reps` may be a range or `"AMRAP"`). |
| `performed` | array of Performed set | What was actually done, in order. |

### Performed set

`reps` (integer, actual count), `load` (number in `unit`, omitted for bodyweight), `rir`, `type` as in `stepset.program`, plus `at`: ISO 8601 completion time — the gaps between sets are the real rests.

## History export: `stepset.history`

Sharing from the history screen wraps every finished workout in one document so an AI sees the full progression, not just the last session.

```json
{
  "format": "stepset.history",
  "version": 1,
  "unit": "kg",
  "workouts": [
    { "format": "stepset.workout", "version": 1, "name": "Push", "...": "..." },
    { "format": "stepset.workout", "version": 1, "name": "Pull", "...": "..." }
  ]
}
```

| Field | Type | Notes |
|---|---|---|
| `unit` | string | `"kg"` or `"lb"`. Every nested workout uses the same unit. |
| `workouts` | array | Full `stepset.workout` documents, newest first — each entry is a valid standalone share. |
