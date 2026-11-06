package io.github.matteopollet.stepset.domain

import kotlinx.serialization.Serializable

/**
 * A training plan as the user wrote it (or had an AI write it). Plans are proposals:
 * what actually happens during a workout lives in [WorkoutState], never here.
 * Loads are always stored in kilograms; display units are a preference.
 */
@Serializable
data class Program(
    val name: String,
    val sessions: List<SessionPlan>,
)

@Serializable
data class SessionPlan(
    val name: String,
    val exercises: List<ExercisePlan>,
)

@Serializable
data class ExercisePlan(
    val name: String,
    val sets: List<SetPlan>,
    val restSeconds: Int? = null,
    val notes: String? = null,
    val instructions: String? = null,
    /** Load increment for progression suggestions, in kg; `0` disables load bumps. */
    val loadStepKg: Double? = null,
    /** Reps to reach on every set before the load bumps; defaults to the rep range top. */
    val repCap: Int? = null,
    /** Alternates set by set with the exercise right after it (a superset). */
    val alternateWithNext: Boolean = false,
)

@Serializable
data class SetPlan(
    val reps: RepTarget? = null,
    val loadKg: Double? = null,
    val rir: Int? = null,
    val rpe: Double? = null,
    val type: SetType = SetType.Normal,
)

/** A rep goal: a fixed count (`min == max`), a range such as 8–10, or as many as possible. */
@Serializable
data class RepTarget(val min: Int, val max: Int = min, val amrap: Boolean = false) {
    init {
        require(min in 0..max) { "Invalid rep range $min-$max" }
    }

    val isRange: Boolean get() = min != max

    companion object {
        fun amrap(min: Int = 0) = RepTarget(min, min, amrap = true)
    }
}

@Serializable
enum class SetType { Normal, Warmup, Drop, Failure }

/** Normalizes an exercise name so "Bench Press " and "bench press" share their history. */
fun exerciseKey(name: String): String = name.trim().lowercase().replace(Regex("\\s+"), " ")

/** A session name free inside [existing]: "Push", "Push (2)", "Push (3)", … */
fun freeSessionName(base: String, existing: Collection<String>): String {
    var name = base
    var n = 1
    while (name in existing) name = "$base (${++n})"
    return name
}

fun List<SessionPlan>.withAddedSession(name: String): List<SessionPlan> =
    this + SessionPlan(freeSessionName(name.trim(), map { it.name }), emptyList())

fun List<SessionPlan>.withRenamedSession(index: Int, name: String): List<SessionPlan> =
    mapIndexed { i, session ->
        if (i != index) {
            session
        } else {
            session.copy(name = freeSessionName(name.trim(), mapIndexedNotNull { j, s -> s.name.takeIf { j != i } }))
        }
    }

fun List<SessionPlan>.withCopiedSession(index: Int): List<SessionPlan> =
    getOrNull(index)?.let { source ->
        toMutableList().apply { add(index + 1, source.copy(name = freeSessionName(source.name, map { it.name }))) }
    } ?: this

fun List<SessionPlan>.withoutSession(index: Int): List<SessionPlan> =
    filterIndexed { i, _ -> i != index }

/**
 * The session to run next in the rotation: the one that follows the most recent entry of
 * [recentSessionNames] (newest first) naming a session here, cycling back to the start.
 * Sessions without exercises are skipped — they cannot be started. With no match at
 * all, the first runnable session wins.
 */
fun nextSessionIndex(sessions: List<SessionPlan>, recentSessionNames: List<String>): Int? {
    val runnable = sessions.indices.filter { sessions[it].exercises.isNotEmpty() }
    if (runnable.isEmpty()) return null
    val lastIndex = recentSessionNames.firstNotNullOfOrNull { name ->
        sessions.indexOfFirst { it.name == name }.takeIf { it >= 0 }
    } ?: -1
    return runnable.firstOrNull { it > lastIndex } ?: runnable.first()
}

/** A finished workout as far as routine picking cares: the program it came from. */
data class RecentProgram(val id: Long?, val name: String?)

/**
 * The program whose next session the home screen proposes: the one the user pinned,
 * else the one they trained last, else the only one they have. No setup required.
 * Restored or imported workouts carry only the program's name, so the name matches too.
 */
fun pickRoutine(pinned: Long?, programs: Map<Long, String>, recent: List<RecentProgram>): Long? {
    val byName = programs.entries.associate { (id, name) -> name.trim().lowercase() to id }
    return pinned?.takeIf { it in programs }
        ?: recent.firstNotNullOfOrNull { workout ->
            workout.id?.takeIf { it in programs } ?: workout.name?.let { byName[it.trim().lowercase()] }
        }
        ?: programs.keys.singleOrNull()
}

@Serializable
enum class WeightUnit(val kgPerUnit: Double) {
    Kg(1.0),
    Lb(0.45359237);

    fun toKg(value: Double) = value * kgPerUnit
    fun fromKg(kg: Double) = kg / kgPerUnit
}
