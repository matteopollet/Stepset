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
