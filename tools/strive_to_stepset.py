#!/usr/bin/env python3
"""Convert a Strive backup (.db, SQLite) into a `stepset.history` JSON document.

Usage:
    python3 tools/strive_to_stepset.py "path/to/Strive-backup.db" > history.json

Exercise names are taken from Strive's `name_en` column and remapped through
ALIASES (keys are lowercase, whitespace-normalized Strive names). Names not in
the table are kept as-is — since Stepset matches history by normalized name,
edit ALIASES so each entry matches the exercise name used in your Stepset
programs. A report of the applied mapping goes to stderr.
"""

import argparse
import json
import re
import sqlite3
import sys
from datetime import datetime

# Strive name (normalized) -> Stepset exercise name.
ALIASES = {
    "lat pulldown (machine)": "Lat pulldown",
    "cable push down": "Cable push down",
    "overhead tricep extension (cable)": "Overhead tricep extension",
    "hammer curl": "Hammer dumbbell curl",
    "rear delt fly (machine)": "Reverse fly (Machine)",
}

# Strive set "type" -> Stepset set type; anything else becomes a working set.
SET_TYPES = {
    "warmup": "warmup",
    "warm-up": "warmup",
    "drop": "drop",
    "dropset": "drop",
    "drop set": "drop",
    "failure": "failure",
    "amrap": "failure",
}

LB_TO_KG = 0.45359237


def norm(name):
    return re.sub(r"\s+", " ", name.strip().lower())


def iso(ts_seconds):
    return datetime.fromtimestamp(ts_seconds).astimezone().isoformat(timespec="seconds")


def planned_sets(db, routine_exercise_id, exercise_id):
    """Prescribed sets for an exercise log, from the routine definition it came from."""
    if routine_exercise_id is None:
        return []
    rows = db.execute(
        """SELECT reps, reps_min, reps_max, weight, is_weight_unit_metric, type
           FROM routine_exercise_sets
           WHERE routine_exercise_id = ? AND exercise_id = ?
           ORDER BY "order\"""",
        (routine_exercise_id, exercise_id),
    ).fetchall()
    out = []
    for reps, rmin, rmax, weight, metric, stype in rows:
        target = None
        if rmin is not None and rmax is not None and rmax > rmin:
            target = f"{rmin}-{rmax}"
        elif reps is not None:
            target = str(reps)
        elif rmin is not None:
            target = f"{rmin}+"
        doc = {}
        if target is not None:
            doc["reps"] = target
        if weight is not None:
            doc["load"] = weight if metric else round(weight * LB_TO_KG, 2)
        mapped = SET_TYPES.get(norm(stype))
        if mapped:
            doc["type"] = mapped
        if doc:
            out.append(doc)
    return out


def main():
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("db", help="Path to the Strive backup .db file")
    parser.add_argument("--lang", default="en", help="Localized exercise name column (default: en)")
    parser.add_argument("-o", "--output", help="Write JSON here instead of stdout")
    args = parser.parse_args()

    name_col = f"name_{args.lang}"
    db = sqlite3.connect(f"file:{args.db}?mode=ro", uri=True)
    if name_col not in {row[1] for row in db.execute("PRAGMA table_info(exercises)")}:
        sys.exit(f"exercises table has no column {name_col!r}")

    mapping_report = {}
    workouts = []
    logs = db.execute(
        """SELECT rl.id, rl.name, r.name, rl.started_at, rl.ended_at
           FROM routine_logs rl LEFT JOIN routines r ON r.id = rl.routine_id
           ORDER BY rl.started_at DESC"""
    ).fetchall()

    dropped_sets = 0
    for log_id, log_name, routine_name, started_at, ended_at in logs:
        exercises = []
        ex_logs = db.execute(
            f"""SELECT el.id, el."order", el.routine_exercise_id, el.exercise_id, e.{name_col}
                FROM routine_exercise_logs el JOIN exercises e ON e.id = el.exercise_id
                WHERE el.routine_log_id = ? ORDER BY el."order\"""",
            (log_id,),
        ).fetchall()
        for ex_log_id, _order, routine_exercise_id, exercise_id, strive_name in ex_logs:
            sets = db.execute(
                """SELECT reps, weight, is_weight_unit_metric, type
                   FROM routine_exercise_set_logs
                   WHERE routine_exercise_log_id = ? ORDER BY "order\"""",
                (ex_log_id,),
            ).fetchall()
            performed = []
            for reps, weight, metric, stype in sets:
                if reps is None:
                    dropped_sets += 1
                    continue
                doc = {"reps": reps}
                if weight:
                    doc["load"] = weight if metric else round(weight * LB_TO_KG, 2)
                mapped = SET_TYPES.get(norm(stype))
                if mapped:
                    doc["type"] = mapped
                performed.append(doc)

            stepset_name = ALIASES.get(norm(strive_name), strive_name)
            mapping_report[strive_name] = stepset_name
            exercise = {"name": stepset_name, "performed": performed}
            planned = planned_sets(db, routine_exercise_id, exercise_id)
            if planned:
                exercise["planned"] = planned
            if not performed:
                exercise["skipped"] = True
            exercises.append(exercise)

        if not any(e["performed"] for e in exercises):
            continue
        workout = {
            "format": "stepset.workout",
            "version": 1,
            "name": log_name or "Workout",
            "unit": "kg",
            "started": iso(started_at),
            "exercises": exercises,
        }
        if routine_name:
            workout["program"] = routine_name
        if ended_at and ended_at > started_at:
            workout["duration"] = ended_at - started_at
        volume = sum(s["reps"] * s.get("load", 0.0) for e in exercises for s in e["performed"])
        workout["volume"] = round(volume, 2)
        workouts.append(workout)

    history = {"format": "stepset.history", "version": 1, "unit": "kg", "workouts": workouts}
    text = json.dumps(history, indent=2, ensure_ascii=False)
    if args.output:
        with open(args.output, "w") as f:
            f.write(text + "\n")
    else:
        print(text)

    set_count = sum(len(e["performed"]) for w in workouts for e in w["exercises"])
    print(f"\n{len(workouts)} workouts, {set_count} sets converted"
          + (f" ({dropped_sets} sets skipped: no reps)" if dropped_sets else ""), file=sys.stderr)
    print("\nExercise name mapping:", file=sys.stderr)
    for strive, stepset in sorted(mapping_report.items()):
        flag = "  " if norm(strive) in ALIASES else "* "
        print(f"  {flag}{strive!r} -> {stepset!r}", file=sys.stderr)
    print("  (* = kept as-is; add to ALIASES to rename)", file=sys.stderr)


if __name__ == "__main__":
    main()
