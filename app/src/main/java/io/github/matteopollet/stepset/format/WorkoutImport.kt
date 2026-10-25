package io.github.matteopollet.stepset.format

import io.github.matteopollet.stepset.domain.MACHINE_SEPARATOR
import io.github.matteopollet.stepset.domain.ExerciseRun
import io.github.matteopollet.stepset.domain.ExerciseStatus
import io.github.matteopollet.stepset.domain.LoggedSet
import io.github.matteopollet.stepset.domain.SetPlan
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.WorkoutState
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException

/**
 * Reads `stepset.workout` and `stepset.history` documents back into [WorkoutState]s —
 * the inverse of [WorkoutExport], so a shared or migrated history can be re-imported.
 * Everything needed by stats and progression lives in the performed sets; a workout
 * with none is dropped.
 */
sealed interface HistoryResult {
    data class Success(val workouts: List<WorkoutState>) : HistoryResult
    data class Failure(val error: DecodeError) : HistoryResult
}

object WorkoutImport {

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        allowTrailingComma = true
        allowComments = true
        coerceInputValues = true
        explicitNulls = false
    }

    fun decode(input: String): HistoryResult {
        val text = ProgramCodec.extractJsonObject(input) ?: return HistoryResult.Failure(DecodeError.NotJson)
        val workouts = try {
            val probe = json.decodeFromString<FormatProbe>(text)
            when (probe.format) {
                WORKOUT_FORMAT_ID -> listOf(json.decodeFromString<WorkoutDocument>(text))
                HISTORY_FORMAT_ID -> json.decodeFromString<HistoryDocument>(text).workouts
                else -> return HistoryResult.Failure(DecodeError.Invalid("Not a workout document"))
            }
        } catch (e: SerializationException) {
            return HistoryResult.Failure(DecodeError.Invalid(e.message.orEmpty().lineSequence().first()))
        } catch (e: IllegalArgumentException) {
            return HistoryResult.Failure(DecodeError.Invalid(e.message.orEmpty()))
        }
        val states = workouts.mapNotNull { it.toState() }
        return if (states.isEmpty()) {
            HistoryResult.Failure(DecodeError.Empty)
        } else {
            HistoryResult.Success(states)
        }
    }

    @Serializable
    private data class FormatProbe(val format: String = "")

    private fun WorkoutDocument.toState(): WorkoutState? {
        val startedMs = parseInstant(started) ?: return null
        val unit = ProgramCodec.parseUnit(this.unit)
        var nextId = 0L
        val runs = exercises.map { exercise ->
            val logged = exercise.performed.map { set ->
                LoggedSet(
                    id = ++nextId,
                    reps = set.reps,
                    loadKg = set.load?.let(unit::toKg),
                    rir = set.rir,
                    type = ProgramCodec.parseSetType(set.type),
                    completedAtMs = parseInstant(set.at) ?: startedMs,
                )
            }
            ExerciseRun(
                id = ++nextId,
                // An export carries the machine in the name: split it back so it can be changed again.
                name = exercise.name.substringBeforeLast(MACHINE_SEPARATOR).trim(),
                machine = exercise.name.substringAfterLast(MACHINE_SEPARATOR, "").trim().ifEmpty { null },
                planned = exercise.planned?.map { it.toPlan(unit) } ?: emptyList(),
                targetSets = exercise.planned?.size ?: logged.size,
                logged = logged,
                restSeconds = exercise.rest ?: 0,
                notes = exercise.notes,
                instructions = exercise.instructions,
                loadStepKg = exercise.loadStep?.let { unit.toKg(it).coerceAtLeast(0.0) },
                repCap = exercise.repCap,
                replacedName = exercise.replaced,
                status = if (exercise.skipped == true || logged.isEmpty()) {
                    ExerciseStatus.Skipped
                } else {
                    ExerciseStatus.Done
                },
            )
        }
        if (runs.none { it.logged.isNotEmpty() }) return null
        return WorkoutState(
            programName = program,
            sessionName = name.trim().ifEmpty { "Workout" },
            startedAtMs = startedMs,
            exercises = runs,
            currentId = null,
            finishedAtMs = startedMs + (duration ?: 0) * 1000L,
            lastId = nextId,
        )
    }

    private fun SetDocument.toPlan(unit: WeightUnit) = SetPlan(
        reps = ProgramCodec.parseReps(reps),
        loadKg = load?.let(unit::toKg),
        rir = rir,
        rpe = rpe,
        type = ProgramCodec.parseSetType(type),
    )

    /** ISO-8601 with offset, as written by the export — null tolerated. */
    private fun parseInstant(text: String?): Long? =
        text?.let {
            try {
                OffsetDateTime.parse(it.trim()).toInstant().toEpochMilli()
            } catch (e: DateTimeParseException) {
                null
            }
        }
}
