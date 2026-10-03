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

@Serializable
enum class WeightUnit(val kgPerUnit: Double) {
    Kg(1.0),
    Lb(0.45359237);

    fun toKg(value: Double) = value * kgPerUnit
    fun fromKg(kg: Double) = kg / kgPerUnit
}
