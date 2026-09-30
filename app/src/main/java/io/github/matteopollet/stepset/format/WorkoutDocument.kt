package io.github.matteopollet.stepset.format

import kotlinx.serialization.Serializable

/**
 * Wire representation of a finished workout, version 1 — `stepset.workout`.
 *
 * Companion to `stepset.program`: `planned` and `performed` reuse the same Set shape
 * (`reps`, `load`, `rir`, `rpe`, `type`), so a program and the workouts it produced
 * share one vocabulary. Loads are in `unit`. `performed` holds what was actually done;
 * a skipped exercise has an empty `performed` and `skipped: true`.
 */
@Serializable
internal data class WorkoutDocument(
    val format: String = WORKOUT_FORMAT_ID,
    val version: Int = WORKOUT_FORMAT_VERSION,
    val name: String,
    val program: String? = null,
    val unit: String? = null,
    val started: String? = null,
    val duration: Int? = null,
    val volume: Double? = null,
    val exercises: List<WorkoutExerciseDocument>,
)

@Serializable
internal data class WorkoutExerciseDocument(
    val name: String,
    val replaced: String? = null,
    val skipped: Boolean? = null,
    val rest: Int? = null,
    val notes: String? = null,
    val instructions: String? = null,
    val planned: List<SetDocument>? = null,
    val performed: List<PerformedSetDocument> = emptyList(),
)

@Serializable
internal data class PerformedSetDocument(
    val reps: Int,
    val load: Double? = null,
    val rir: Int? = null,
    val type: String? = null,
    val at: String? = null,
)

internal const val WORKOUT_FORMAT_ID = "stepset.workout"
internal const val WORKOUT_FORMAT_VERSION = 1
