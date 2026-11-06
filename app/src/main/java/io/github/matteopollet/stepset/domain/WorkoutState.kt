package io.github.matteopollet.stepset.domain

import kotlinx.serialization.Serializable

/**
 * Everything that happened, and is about to happen, in one workout.
 *
 * The state is an immutable value persisted after every change, so a workout survives
 * process death. All transitions live in `WorkoutTransitions.kt` and are pure functions.
 */
@Serializable
data class WorkoutState(
    val programName: String?,
    val sessionName: String,
    val startedAtMs: Long,
    val exercises: List<ExerciseRun>,
    val currentId: Long?,
    val rest: Rest? = null,
    val finishedAtMs: Long? = null,
    val lastId: Long = exercises.maxOfOrNull { it.id } ?: 0,
) {
    val current: ExerciseRun? get() = exercises.firstOrNull { it.id == currentId }

    /** The exercise that follows the current one: its alternating partner, else the next pending one. */
    val upNext: ExerciseRun?
        get() = current?.pairedWith?.let(::exercise)?.takeIf { it.status == ExerciseStatus.Pending }
            ?: exercises.firstOrNull { it.status == ExerciseStatus.Pending && it.id != currentId }

    val isComplete: Boolean get() = current == null && upNext == null

    val loggedSets: List<LoggedSet> get() = exercises.flatMap { it.logged }

    val totalPlannedSets: Int get() = exercises.sumOf { maxOf(it.targetSets, it.logged.size) }

    val volumeKg: Double
        get() = loggedSets.filter { it.type != SetType.Warmup }.sumOf { it.reps * (it.loadKg ?: 0.0) }

    fun exercise(id: Long): ExerciseRun? = exercises.firstOrNull { it.id == id }
}

@Serializable
data class ExerciseRun(
    val id: Long,
    val name: String,
    val planned: List<SetPlan>,
    val targetSets: Int = planned.size,
    val logged: List<LoggedSet> = emptyList(),
    val restSeconds: Int,
    val notes: String? = null,
    val instructions: String? = null,
    val loadStepKg: Double? = null,
    val repCap: Int? = null,
    val replacedName: String? = null,
    /** The machine it ran on when not the usual one (another gym's pec deck): see [historyName]. */
    val machine: String? = null,
    val status: ExerciseStatus = ExerciseStatus.Pending,
    /** The exercise it alternates with set by set (a superset), sharing the rest between them. */
    val pairedWith: Long? = null,
    val draft: SetDraft? = null,
) {
    /** The name history, stats and suggestions file this run under: loads only compare on one machine. */
    val historyName: String get() = machineName(name, machine)

    val remainingSets: Int get() = (targetSets - logged.size).coerceAtLeast(0)

    /**
     * True when the load is unknown rather than bodyweight: a swapped exercise whose
     * load the user has not entered yet.
     */
    val needsLoad: Boolean get() = replacedName != null && nextDraft.loadKg == null && logged.none { it.loadKg != null }

    /** True when the rep count can only come from the user (AMRAP with no earlier set to copy). */
    val needsReps: Boolean get() = nextDraft.reps == 0 && nextPlan.reps?.amrap == true

    /** Plan for the next set; extra sets beyond the plan repeat the last planned set. */
    val nextPlan: SetPlan get() = planned.getOrNull(logged.size) ?: planned.lastOrNull() ?: SetPlan()

    /**
     * Values proposed for the next set. A load the user adjusted earlier carries over
     * as long as the plan keeps the same load, so lowering the weight once sticks.
     * Reps repeat the previous set — matching it under accumulating fatigue is the
     * realistic ask — or fall back to the plan target when nothing was logged yet.
     */
    val nextDraft: SetDraft
        get() = draft ?: run {
            val plan = nextPlan
            val lastLogged = logged.lastOrNull { it.type == plan.type } ?: logged.lastOrNull()
            val previousPlan = planned.getOrNull(logged.size - 1)
            val load = when {
                lastLogged != null && previousPlan?.loadKg == plan.loadKg -> lastLogged.loadKg
                else -> plan.loadKg ?: lastLogged?.loadKg
            }
            val reps = lastLogged?.reps
                ?: plan.reps?.let { if (it.amrap) it.min else it.max }
                ?: DEFAULT_REPS
            SetDraft(reps = reps, loadKg = load, rir = plan.rir, type = plan.type)
        }

    companion object {
        const val DEFAULT_REPS = 10
    }
}

/**
 * The history name of [exercise] on [machine]. Each machine is its own series in history,
 * so a different gym's machine never shows as a record or a drop on the usual one.
 */
fun machineName(exercise: String, machine: String?): String =
    if (machine.isNullOrBlank()) exercise else "$exercise$MACHINE_SEPARATOR${machine.trim()}"

/** Machines already used for [exercise], read back from the [historyNames] of past sets. */
fun machinesOf(exercise: String, historyNames: Collection<String>): List<String> {
    val prefix = exerciseKey(exercise) + MACHINE_SEPARATOR
    return historyNames.filter { exerciseKey(it).startsWith(prefix) }
        .map { it.substring(it.lastIndexOf(MACHINE_SEPARATOR) + MACHINE_SEPARATOR.length) }
        .distinctBy(::exerciseKey)
}

const val MACHINE_SEPARATOR = " · "

@Serializable
enum class ExerciseStatus { Pending, Done, Skipped }

@Serializable
data class SetDraft(
    val reps: Int,
    val loadKg: Double?,
    val rir: Int? = null,
    val type: SetType = SetType.Normal,
)

@Serializable
data class LoggedSet(
    val id: Long,
    val reps: Int,
    val loadKg: Double?,
    val rir: Int? = null,
    val type: SetType = SetType.Normal,
    val completedAtMs: Long,
)

@Serializable
data class Rest(
    val exerciseId: Long,
    val setId: Long,
    val startedAtMs: Long,
    val durationSeconds: Int,
) {
    val endsAtMs: Long get() = startedAtMs + durationSeconds * 1000L

    fun phase(nowMs: Long): RestPhase {
        val remaining = endsAtMs - nowMs
        return when {
            remaining <= 0 -> RestPhase.Overtime
            remaining <= ALMOST_DONE_MS -> RestPhase.AlmostDone
            else -> RestPhase.Resting
        }
    }

    companion object {
        const val ALMOST_DONE_MS = 10_000L
    }
}

enum class RestPhase { Resting, AlmostDone, Overtime }
