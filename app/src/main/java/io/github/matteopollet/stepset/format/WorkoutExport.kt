package io.github.matteopollet.stepset.format

import io.github.matteopollet.stepset.domain.SetType
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.WorkoutState
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong

/**
 * A finished workout as a `stepset.workout` JSON document: the plan next to what was
 * actually done. Shared as text so the user can hand it to any AI for analysis, and
 * written in the same vocabulary as `stepset.program` (see `docs/format.md`).
 */
object WorkoutExport {

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        explicitNulls = false
        encodeDefaults = true
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    fun exportJson(state: WorkoutState, unit: WeightUnit): String =
        json.encodeToString(WorkoutDocument.serializer(), state.toDocument(unit))

    /** The whole history as one `stepset.history` document, newest workout first. */
    fun exportHistoryJson(states: List<WorkoutState>, unit: WeightUnit): String =
        json.encodeToString(
            HistoryDocument.serializer(),
            HistoryDocument(
                unit = unit.name.lowercase(),
                workouts = states.map { it.toDocument(unit) },
            ),
        )

    private fun WorkoutState.toDocument(unit: WeightUnit): WorkoutDocument {
        val endMs = finishedAtMs ?: loggedSets.maxOfOrNull { it.completedAtMs } ?: startedAtMs
        return WorkoutDocument(
            name = sessionName,
            program = programName,
            unit = unit.name.lowercase(),
            started = at(startedAtMs),
            duration = ((endMs - startedAtMs) / 1000).toInt(),
            volume = unit.fromKg(volumeKg).roundTo2(),
            exercises = exercises.map { run ->
                WorkoutExerciseDocument(
                    // The machine travels in the name, so a re-import lands in the same history.
                    name = run.historyName,
                    replaced = run.replacedName,
                    skipped = true.takeIf { run.logged.isEmpty() },
                    rest = run.restSeconds,
                    notes = run.notes,
                    instructions = run.instructions,
                    loadStep = run.loadStepKg?.let { unit.fromKg(it).roundTo2() },
                    repCap = run.repCap,
                    planned = run.planned.takeIf { it.isNotEmpty() }?.map { ProgramCodec.encodeSet(it, unit) },
                    performed = run.logged.map { set ->
                        PerformedSetDocument(
                            reps = set.reps,
                            load = set.loadKg?.let { unit.fromKg(it).roundTo2() },
                            rir = set.rir,
                            type = set.type.takeIf { it != SetType.Normal }?.name?.lowercase(),
                            at = at(set.completedAtMs),
                        )
                    },
                )
            },
        )
    }

    private fun at(ms: Long): String = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX")
        .format(Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()))

    private fun Double.roundTo2() = (this * 100).roundToLong() / 100.0
}
