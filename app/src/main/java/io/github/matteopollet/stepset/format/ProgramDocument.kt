package io.github.matteopollet.stepset.format

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Wire representation of the Stepset portable program format, version 1.
 *
 * The format is deliberately forgiving on input so that programs written by
 * people or AI assistants import cleanly:
 * - `sets` is either a count (sharing the exercise-level `reps`/`load`/`rir`) or a list of set objects;
 * - `reps` is a number, a range string ("8-10") or "AMRAP";
 * - `rest` is seconds or a duration string ("90s", "2min", "1:30").
 *
 * Output from [ProgramCodec.encode] is always the canonical, explicit form.
 */
@Serializable
internal data class ProgramDocument(
    val format: String = FORMAT_ID,
    val version: Int = FORMAT_VERSION,
    val name: String,
    val unit: String? = null,
    val sessions: List<SessionDocument>,
)

@Serializable
internal data class SessionDocument(
    val name: String,
    val exercises: List<ExerciseDocument>,
)

@Serializable
internal data class ExerciseDocument(
    val name: String,
    val sets: JsonElement? = null,
    val reps: JsonElement? = null,
    val load: Double? = null,
    val rir: Int? = null,
    val rpe: Double? = null,
    val rest: JsonElement? = null,
    val notes: String? = null,
    val instructions: JsonElement? = null,
    val loadStep: Double? = null,
    val repCap: JsonElement? = null,
    val alternateWithNext: Boolean? = null,
)

@Serializable
internal data class SetDocument(
    val reps: JsonElement? = null,
    val load: Double? = null,
    val rir: Int? = null,
    val rpe: Double? = null,
    val type: String? = null,
)

internal const val FORMAT_ID = "stepset.program"
internal const val FORMAT_VERSION = 1
