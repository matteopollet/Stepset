package io.github.matteopollet.stepset.domain

/*
 * Pure transitions of a [WorkoutState]. The plan is a proposal: every deviation a lifter
 * makes in the gym (different reps or load, fewer or extra sets, another order, a swapped
 * or added exercise, an undo) is a first-class transition here.
 */

fun startWorkout(
    programName: String?,
    session: SessionPlan,
    defaultRestSeconds: Int,
    nowMs: Long,
): WorkoutState {
    val exercises = session.exercises.mapIndexed { index, plan ->
        ExerciseRun(
            id = index + 1L,
            name = plan.name,
            planned = plan.sets,
            restSeconds = plan.restSeconds ?: defaultRestSeconds,
            notes = plan.notes,
            instructions = plan.instructions,
            loadStepKg = plan.loadStepKg,
            repCap = plan.repCap,
        )
    }
    val state = WorkoutState(
        programName = programName,
        sessionName = session.name,
        startedAtMs = nowMs,
        exercises = exercises,
        currentId = exercises.firstOrNull()?.id,
    )
    return session.exercises.indices.filter { session.exercises[it].alternateWithNext && it + 1 < exercises.size }
        .fold(state) { acc, i -> acc.pairExercises(exercises[i].id, exercises[i + 1].id) }
}

/** Logs the current draft of the current exercise and starts the rest timer; a superset moves to its partner. */
fun WorkoutState.completeSet(nowMs: Long): WorkoutState {
    val run = current ?: return this
    val draft = run.nextDraft
    val set = LoggedSet(
        id = nextId(),
        reps = draft.reps,
        loadKg = draft.loadKg,
        rir = draft.rir,
        type = draft.type,
        completedAtMs = nowMs,
    )
    val updated = run.copy(logged = run.logged + set, draft = null).let {
        if (it.remainingSets == 0) it.copy(status = ExerciseStatus.Done) else it
    }
    val next = replace(updated).copy(lastId = set.id)
    val partner = updated.pairedWith?.let(next::exercise)?.takeIf { it.status == ExerciseStatus.Pending }
    val newCurrent = when {
        partner != null -> partner.id
        updated.status == ExerciseStatus.Done -> next.upNext?.id
        else -> updated.id
    }
    val rest = if (newCurrent != null) Rest(updated.id, set.id, nowMs, updated.restSeconds) else null
    return next.copy(currentId = newCurrent, rest = rest)
}

/** Edits the values proposed for the next set of the current exercise. */
fun WorkoutState.updateDraft(
    reps: Int? = null,
    loadKg: Double? = null,
    clearLoad: Boolean = false,
    applyLoadToRemaining: Boolean = false,
): WorkoutState {
    val run = current ?: return this
    val draft = run.nextDraft
    val newLoad = if (clearLoad) null else loadKg ?: draft.loadKg
    val planned = if (applyLoadToRemaining) {
        run.planned.mapIndexed { i, plan -> if (i >= run.logged.size) plan.copy(loadKg = newLoad) else plan }
    } else {
        run.planned
    }
    return replace(run.copy(planned = planned, draft = draft.copy(reps = reps ?: draft.reps, loadKg = newLoad)))
}

/** Corrects a set that was already logged — during the rest, or later from the history. */
fun WorkoutState.editSet(
    exerciseId: Long,
    setId: Long,
    reps: Int? = null,
    loadKg: Double? = null,
    clearLoad: Boolean = false,
    rir: Int? = null,
): WorkoutState = updateRun(exerciseId) { run ->
    run.copy(
        logged = run.logged.map { set ->
            if (set.id == setId) {
                set.copy(
                    reps = reps ?: set.reps,
                    loadKg = if (clearLoad) null else loadKg ?: set.loadKg,
                    rir = rir ?: set.rir,
                )
            } else {
                set
            }
        },
    )
}

/** Adds a set that was lifted but never logged, from the history; it takes the time of the exercise's last set. */
fun WorkoutState.addLoggedSet(exerciseId: Long, reps: Int, loadKg: Double?): WorkoutState {
    val run = exercise(exerciseId) ?: return this
    val last = run.logged.lastOrNull()
    val set = LoggedSet(
        id = nextId(),
        reps = reps,
        loadKg = loadKg,
        type = last?.type ?: SetType.Normal,
        completedAtMs = last?.completedAtMs ?: startedAtMs,
    )
    val updated = run.copy(logged = run.logged + set, targetSets = maxOf(run.targetSets, run.logged.size + 1))
    return replace(updated).copy(lastId = set.id)
}

/** Removes a logged set. The exercise reopens if it no longer reaches its target. */
fun WorkoutState.deleteSet(exerciseId: Long, setId: Long): WorkoutState {
    val next = updateRun(exerciseId) { run ->
        val logged = run.logged.filterNot { it.id == setId }
        val status = if (logged.size < run.targetSets) ExerciseStatus.Pending else run.status
        run.copy(logged = logged, status = status, draft = null)
    }
    val rest = rest?.takeUnless { it.setId == setId }
    return next.copy(rest = rest, currentId = currentId ?: exerciseId)
}

fun WorkoutState.addSet(exerciseId: Long): WorkoutState {
    val next = updateRun(exerciseId) { it.copy(targetSets = it.targetSets + 1, status = ExerciseStatus.Pending) }
    return next.copy(currentId = currentId ?: exerciseId)
}

/** Ends an exercise now, whatever the plan said (e.g. three sets instead of four). */
fun WorkoutState.finishExercise(exerciseId: Long): WorkoutState {
    val next = updateRun(exerciseId) { run ->
        run.copy(
            targetSets = run.logged.size,
            status = if (run.logged.isEmpty()) ExerciseStatus.Skipped else ExerciseStatus.Done,
            draft = null,
        )
    }
    return if (currentId == exerciseId) next.copy(currentId = next.upNext?.id) else next
}

/** Makes any exercise the current one, reopening it if it was already finished. */
fun WorkoutState.selectExercise(exerciseId: Long): WorkoutState {
    val next = updateRun(exerciseId) { run ->
        if (run.status == ExerciseStatus.Pending) {
            run
        } else {
            run.copy(status = ExerciseStatus.Pending, targetSets = maxOf(run.targetSets, run.logged.size + 1))
        }
    }
    return next.copy(currentId = exerciseId)
}

/** Alternates two exercises set by set, ending any pairing either had. */
fun WorkoutState.pairExercises(first: Long, second: Long): WorkoutState =
    unpairExercise(first).unpairExercise(second)
        .updateRun(first) { it.copy(pairedWith = second) }
        .updateRun(second) { it.copy(pairedWith = first) }

fun WorkoutState.unpairExercise(exerciseId: Long): WorkoutState =
    copy(exercises = exercises.map { if (it.id == exerciseId || it.pairedWith == exerciseId) it.copy(pairedWith = null) else it })

/** Replaces an exercise by another one (machine taken…). Planned loads and cues no longer apply. */
fun WorkoutState.swapExercise(exerciseId: Long, newName: String): WorkoutState = updateRun(exerciseId) { run ->
    run.copy(
        name = newName.trim(),
        replacedName = run.replacedName ?: run.name,
        planned = run.planned.map { it.copy(loadKg = null) },
        instructions = null,
        loadStepKg = null,
        repCap = null,
        machine = null,
        draft = null,
    )
}

/**
 * Files an exercise under another [machine] (null: the usual one), with every set already
 * logged on it. Exercises not started yet follow when history knows them on that machine
 * too, since they are likely in the same gym; [knownHistoryNames] lists history names.
 */
fun WorkoutState.setMachine(exerciseId: Long, machine: String?, knownHistoryNames: Collection<String> = emptyList()): WorkoutState {
    val known = knownHistoryNames.mapTo(HashSet(), ::exerciseKey)
    val target = machine?.trim()?.takeIf { it.isNotEmpty() }
    return copy(
        exercises = exercises.map { run ->
            val follows = run.id != exerciseId && run.logged.isEmpty() && run.status == ExerciseStatus.Pending &&
                (target == null || exerciseKey(machineName(run.name, target)) in known)
            // The draft was seeded from the old machine's history: drop it so the new one's applies.
            if (run.id == exerciseId || follows) run.copy(machine = target, draft = null) else run
        },
    )
}

/** Adds an exercise that was not in the plan, right after the current one. */
fun WorkoutState.addExercise(name: String, sets: Int, reps: RepTarget?, restSeconds: Int): WorkoutState {
    val run = ExerciseRun(
        id = nextId(),
        name = name.trim(),
        planned = List(sets.coerceAtLeast(1)) { SetPlan(reps = reps) },
        restSeconds = restSeconds,
    )
    val anchor = exercises.indexOfFirst { it.id == currentId }
    val list = exercises.toMutableList().apply { add(anchor + 1, run) }
    return copy(exercises = list, lastId = run.id, currentId = currentId ?: run.id)
}

/**
 * Spends about [extraSeconds] of spare time on extra sets. The gain per set shrinks as sets
 * add up (Schoenfeld 2017, Pelland 2024 dose-response), so each set goes to the pending
 * exercise with the fewest sets, the program's order breaking ties; one that no longer fits
 * the time left yields to a cheaper one. No exercise goes past [MAX_EXTENDED_SETS].
 */
fun WorkoutState.extendSession(extraSeconds: Int): WorkoutState {
    var budget = extraSeconds
    var runs = exercises
    while (true) {
        val pick = runs.withIndex()
            .filter { (_, run) -> run.status == ExerciseStatus.Pending && run.targetSets < MAX_EXTENDED_SETS }
            .sortedBy { (_, run) -> run.targetSets }
            .firstOrNull { (_, run) -> run.restSeconds + SET_SECONDS <= budget } ?: break
        budget -= pick.value.restSeconds + SET_SECONDS
        runs = runs.toMutableList().apply { set(pick.index, pick.value.copy(targetSets = pick.value.targetSets + 1)) }
    }
    return copy(exercises = runs)
}

const val MAX_EXTENDED_SETS = 4
private const val SET_SECONDS = 40

fun WorkoutState.skipRest(): WorkoutState = copy(rest = null)

fun WorkoutState.adjustRest(deltaSeconds: Int): WorkoutState =
    copy(rest = rest?.let { it.copy(durationSeconds = (it.durationSeconds + deltaSeconds).coerceAtLeast(0)) })

/**
 * Freezes the workout. A session finished long after its last set was forgotten, not
 * trained: it ends [FORGOTTEN_AFTER_MS] after that set so durations and stats stay true.
 */
fun WorkoutState.finish(nowMs: Long): WorkoutState {
    val lastSet = loggedSets.maxOfOrNull { it.completedAtMs }
    val end = if (lastSet != null) minOf(nowMs, lastSet + FORGOTTEN_AFTER_MS) else nowMs
    return copy(finishedAtMs = end, rest = null)
}

const val FORGOTTEN_AFTER_MS = 15 * 60_000L

private fun WorkoutState.nextId(): Long = maxOf(lastId, exercises.maxOfOrNull { it.id } ?: 0) + 1

private fun WorkoutState.replace(run: ExerciseRun): WorkoutState =
    copy(exercises = exercises.map { if (it.id == run.id) run else it })

private inline fun WorkoutState.updateRun(id: Long, transform: (ExerciseRun) -> ExerciseRun): WorkoutState =
    exercise(id)?.let { replace(transform(it)) } ?: this
