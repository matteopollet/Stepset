package io.github.matteopollet.stepset.domain

/**
 * What actually got lifted, as a diff against the session's plan. When the runs hold the
 * same exercises in the same order there is nothing to sync back to the routine.
 */
data class SessionDiff(
    val added: List<String>,
    val removed: List<String>,
    val reordered: Boolean,
)

/**
 * Runs that were actually lifted, in the order their first set was completed, followed by
 * the ones never touched. Leaving early is running out of time, not a change of plan: only
 * an explicit skip or a swap takes an exercise out of the routine.
 */
private val WorkoutState.performedRuns: List<ExerciseRun>
    get() = exercises
        .filter { it.logged.isNotEmpty() }
        .sortedBy { run -> run.logged.minOf { it.completedAtMs } } +
        exercises.filter { it.logged.isEmpty() && it.status == ExerciseStatus.Pending }

/** How the performed exercises differ from [plan]; untouched ones keep their place. */
fun WorkoutState.deviationFrom(plan: SessionPlan): SessionDiff? {
    val performed = performedRuns
    val performedKeys = performed.map { exerciseKey(it.name) }
    val planKeys = plan.exercises.map { exerciseKey(it.name) }
    if (performedKeys == planKeys) return null
    return SessionDiff(
        added = performed.filter { exerciseKey(it.name) !in planKeys }.map { it.name },
        removed = plan.exercises.filter { exerciseKey(it.name) !in performedKeys }.map { it.name },
        reordered = performedKeys.toSet() == planKeys.toSet(),
    )
}

/**
 * The session plan matching what was lifted: performed exercises in order, as many sets as
 * each run targeted, and the run's own progression settings. An exercise that stayed under
 * its planned name inherits the plan's rest override (or lack of it); a swapped or added
 * one keeps the values it ran with.
 */
fun WorkoutState.performedSession(plan: SessionPlan): SessionPlan {
    val planByKey = plan.exercises.associateBy { exerciseKey(it.name) }
    val runs = performedRuns
    return SessionPlan(
        name = sessionName,
        exercises = runs.mapIndexed { index, run ->
            val source = if (run.replacedName == null) planByKey[exerciseKey(run.name)] else null
            ExercisePlan(
                name = run.name,
                sets = List(run.targetSets.coerceAtLeast(1)) { index ->
                    run.planned.getOrNull(index) ?: run.planned.lastOrNull() ?: SetPlan()
                },
                restSeconds = if (source != null) source.restSeconds else run.restSeconds,
                notes = run.notes,
                instructions = run.instructions,
                loadStepKg = run.loadStepKg,
                repCap = run.repCap,
                alternateWithNext = run.pairedWith != null && run.pairedWith == runs.getOrNull(index + 1)?.id,
            )
        },
    )
}
