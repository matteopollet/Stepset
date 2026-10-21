package io.github.matteopollet.stepset.format

import io.github.matteopollet.stepset.domain.Program
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.WorkoutState
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Everything a backup holds: the programs and the finished workouts. */
data class BackupContent(val programs: List<Program>, val workouts: List<WorkoutState>)

/**
 * One file with every program and the whole history. It wraps the two public formats
 * as they are — each program a `stepset.program` document, the history a
 * `stepset.history` one — so a backup stays readable and its parts importable alone.
 */
object Backup {
    const val FORMAT_ID = "stepset.backup"
    private const val VERSION = 1

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    fun encode(programs: List<Program>, workouts: List<WorkoutState>, unit: WeightUnit): String = json.encodeToString(
        JsonObject.serializer(),
        JsonObject(
            mapOf(
                "format" to JsonPrimitive(FORMAT_ID),
                "version" to JsonPrimitive(VERSION),
                "programs" to JsonArray(programs.map { Json.parseToJsonElement(ProgramCodec.encode(it, unit)) }),
                "history" to Json.parseToJsonElement(WorkoutExport.exportHistoryJson(workouts, unit)),
            ),
        ),
    )

    /** Null when [input] is not a Stepset backup. A part that fails to decode is skipped, not fatal. */
    fun decode(input: String): BackupContent? {
        val root = try {
            Json.parseToJsonElement(input).jsonObject
        } catch (e: SerializationException) {
            return null
        } catch (e: IllegalArgumentException) {
            return null
        }
        if (root["format"]?.jsonPrimitive?.content != FORMAT_ID) return null
        val programs = root["programs"]?.jsonArray.orEmpty().mapNotNull { element ->
            (ProgramCodec.decode(element.toString()) as? DecodeResult.Success)?.program
        }
        val workouts = root["history"]?.let { (WorkoutImport.decode(it.toString()) as? HistoryResult.Success)?.workouts }.orEmpty()
        return BackupContent(programs, workouts)
    }
}
