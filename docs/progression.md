# Progression suggestions

When an exercise starts during a workout, Stepset proposes a target for its first working
set based on the most recent finished workout that included the same exercise. The logic
lives in `domain/Progression.kt` (`suggestNext`) and is pure: plan rep target + previous
working sets + display unit → suggested `(reps, loadKg)`.

## The rule: double progression

The standard approach for hypertrophy — climb reps inside the plan's range, and only when
the top is reached everywhere, raise the load:

| Situation | Suggestion |
|---|---|
| Planned range (e.g. 10–12), some sets below the top | Same load, `lastFirstSet.reps + 1`, capped at `max` |
| All working sets reached the top of the range | `+2.5 kg` / `+5 lb`, reps restart at `min` |
| Fixed target (e.g. 10) reached on all sets | `+2.5 kg` / `+5 lb`, same reps |
| AMRAP | `last + 1` rep, same load |
| No planned rep target | `last + 1` rep, same load |
| Bodyweight, top of range reached | `max + 1` reps (load can't move) |
| No history for the exercise | No suggestion |

- "Last time" means the previous **finished** workout; warm-up sets are excluded, and the
  first working set is the reference.
- The load step is the smallest common plate increment: 2.5 kg, or 5 lb rounded to whole
  pounds when the app is in pounds.
- The suggestion is computed against *what was done*, not what was planned.

## How it surfaces in the workout

- The suggestion is written into the set **draft** when the exercise starts
  (`SessionViewModel`), so the big stage numerals show the pushed target and "Set done"
  logs it directly. The draft stays editable — it is a proposal, not a lock.
- Only the first working set is seeded: later sets of the same exercise carry over what
  was just logged, so a mid-exercise correction is never overridden.
- Not seeded when the next set is a warm-up, when the plan is AMRAP (reps must be asked
  for anyway), or when the exercise was swapped and its load is still unknown.
- When the shown draft differs from the suggestion (AMRAP, user edit), a `Target · …`
  caption keeps the goal visible; `Last time · …` remains as the reference line.

## Deliberately out of scope

- No RIR/RPE-driven autoregulation yet (e.g. holding load when sets went to failure).
- No per-set history matching: the suggestion derives from the first working set only.
- No deload or fatigue modeling across weeks.
