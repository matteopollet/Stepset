package io.github.matteopollet.stepset.format

import io.github.matteopollet.stepset.domain.ExercisePlan
import io.github.matteopollet.stepset.domain.Program
import io.github.matteopollet.stepset.domain.RepTarget
import io.github.matteopollet.stepset.domain.SessionPlan
import io.github.matteopollet.stepset.domain.SetPlan
import io.github.matteopollet.stepset.domain.SetType
import io.github.matteopollet.stepset.domain.WeightUnit
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.intOrNull
import kotlin.math.roundToLong

sealed interface DecodeResult {
    data class Success(val program: Program) : DecodeResult
    data class Failure(val error: DecodeError) : DecodeResult
}

sealed interface DecodeError {
    /** No JSON object could be found in the input. */
    data object NotJson : DecodeError

    /** The JSON is well formed but does not match the format. */
    data class Invalid(val detail: String) : DecodeError

    /** The document declares a newer version than this app understands. */
    data class UnsupportedVersion(val version: Int) : DecodeError

    data object Empty : DecodeError
}

/** Reads and writes the Stepset portable program format (see `docs/format.md`). */
object ProgramCodec {

    @OptIn(ExperimentalSerializationApi::class)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        allowTrailingComma = true
        allowComments = true
        coerceInputValues = true
        explicitNulls = false
        encodeDefaults = true
        prettyPrint = true
        prettyPrintIndent = "  "
    }

    fun decode(input: String): DecodeResult {
        val text = extractJsonObject(input) ?: return DecodeResult.Failure(DecodeError.NotJson)
        val document = try {
            json.decodeFromString<ProgramDocument>(text)
        } catch (e: SerializationException) {
            return DecodeResult.Failure(DecodeError.Invalid(e.message.orEmpty().lineSequence().first()))
        } catch (e: IllegalArgumentException) {
            return DecodeResult.Failure(DecodeError.Invalid(e.message.orEmpty()))
        }
        if (document.version > FORMAT_VERSION) {
            return DecodeResult.Failure(DecodeError.UnsupportedVersion(document.version))
        }
        return try {
            val program = document.toDomain()
            if (program.sessions.none { it.exercises.isNotEmpty() }) {
                DecodeResult.Failure(DecodeError.Empty)
            } else {
                DecodeResult.Success(program)
            }
        } catch (e: IllegalArgumentException) {
            DecodeResult.Failure(DecodeError.Invalid(e.message.orEmpty()))
        }
    }

    fun encode(program: Program, unit: WeightUnit = WeightUnit.Kg): String =
        json.encodeToString(ProgramDocument.serializer(), program.toDocument(unit))

    /** Finds the outermost JSON object, tolerating Markdown fences and prose around it. */
    internal fun extractJsonObject(input: String): String? {
        val start = input.indexOf('{')
        val end = input.lastIndexOf('}')
        return if (start in 0..<end) input.substring(start, end + 1) else null
    }

    // region Decoding

    private fun ProgramDocument.toDomain(): Program {
        val weightUnit = parseUnit(unit)
        return Program(
            name = name.trim().ifEmpty { "Program" },
            sessions = sessions.map { session ->
                SessionPlan(
                    name = session.name.trim(),
                    exercises = session.exercises.map { it.toDomain(weightUnit) },
                )
            },
        )
    }

    private fun ExerciseDocument.toDomain(unit: WeightUnit): ExercisePlan {
        val defaults = SetPlan(
            reps = parseReps(reps),
            loadKg = load?.let(unit::toKg),
            rir = rir,
            rpe = rpe,
        )
        val setPlans = when (val raw = sets) {
            null, JsonNull -> listOf(defaults)
            is JsonPrimitive -> {
                val count = raw.intOrNull ?: raw.content.trim().toIntOrNull()
                    ?: throw IllegalArgumentException("\"sets\" of \"$name\" must be a number or a list")
                require(count in 1..50) { "\"$name\" has $count sets" }
                List(count) { defaults }
            }
            is JsonArray -> raw.filterIsInstance<JsonObject>().map { element ->
                val set = json.decodeFromJsonElement<SetDocument>(element)
                SetPlan(
                    reps = parseReps(set.reps) ?: defaults.reps,
                    loadKg = set.load?.let(unit::toKg) ?: defaults.loadKg,
                    rir = set.rir ?: defaults.rir,
                    rpe = set.rpe ?: defaults.rpe,
                    type = parseSetType(set.type),
                )
            }.ifEmpty { listOf(defaults) }
            is JsonObject -> throw IllegalArgumentException("\"sets\" of \"$name\" must be a number or a list")
        }
        return ExercisePlan(
            name = name.trim(),
            sets = setPlans,
            restSeconds = parseRest(rest),
            notes = notes?.trim()?.ifEmpty { null },
            instructions = parseInstructions(instructions),
            loadStepKg = loadStep?.let { unit.toKg(it).coerceAtLeast(0.0) },
            repCap = (repCap as? JsonPrimitive)?.let { it.intOrNull ?: it.content.trim().toIntOrNull() },
            alternateWithNext = alternateWithNext == true,
        )
    }

    /** Instructions come as a string or as a list of steps; a list joins into lines. */
    private fun parseInstructions(element: JsonElement?): String? {
        val text = when (element) {
            null, JsonNull -> return null
            is JsonPrimitive -> element.contentOrNull ?: return null
            is JsonArray -> element.mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.trim() }
                .filter(String::isNotEmpty)
                .joinToString("\n")
            is JsonObject -> return null
        }
        return text.trim().ifEmpty { null }
    }

    private val rangeRegex = Regex("""^(\d+)\s*(?:-|–|to|à)\s*(\d+)$""")
    private val plusRegex = Regex("""^(\d+)\s*\+$""")

    internal fun parseReps(element: JsonElement?): RepTarget? {
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        primitive.intOrNull?.let { return RepTarget(it) }
        val text = primitive.content.trim().lowercase()
        if (text.isEmpty()) return null
        if (text == "amrap" || text == "max") return RepTarget.amrap()
        rangeRegex.matchEntire(text)?.let { match ->
            val (a, b) = match.destructured.toList().map(String::toInt)
            return RepTarget(minOf(a, b), maxOf(a, b))
        }
        plusRegex.matchEntire(text)?.let { return RepTarget.amrap(it.groupValues[1].toInt()) }
        return text.toIntOrNull()?.let(::RepTarget)
            ?: throw IllegalArgumentException("Unreadable reps \"${primitive.content}\"")
    }

    private val clockRegex = Regex("""^(\d+):(\d{1,2})$""")
    private val durationRegex = Regex("""^(?:(\d+)\s*(?:min|mn|m)\s*)?(?:(\d+)\s*(?:s|sec|secs|seconds)?)?$""")

    internal fun parseRest(element: JsonElement?): Int? {
        val primitive = element as? JsonPrimitive ?: return null
        if (primitive is JsonNull) return null
        primitive.intOrNull?.let { return it }
        val text = primitive.content.trim().lowercase()
        if (text.isEmpty()) return null
        clockRegex.matchEntire(text)?.let { return it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt() }
        val match = durationRegex.matchEntire(text) ?: return null
        val minutes = match.groupValues[1].toIntOrNull() ?: 0
        val seconds = match.groupValues[2].toIntOrNull() ?: 0
        return (minutes * 60 + seconds).takeIf { it > 0 }
    }

    internal fun parseUnit(unit: String?): WeightUnit = when (unit?.trim()?.lowercase()) {
        "lb", "lbs", "pound", "pounds" -> WeightUnit.Lb
        else -> WeightUnit.Kg
    }

    internal fun parseSetType(type: String?): SetType = when (type?.trim()?.lowercase()) {
        "warmup", "warm-up", "warm up", "echauffement", "échauffement" -> SetType.Warmup
        "drop", "dropset", "drop set" -> SetType.Drop
        "failure", "echec", "échec" -> SetType.Failure
        else -> SetType.Normal
    }

    // endregion

    // region Encoding

    private fun Program.toDocument(unit: WeightUnit) = ProgramDocument(
        name = name,
        unit = unit.name.lowercase(),
        sessions = sessions.map { session ->
            SessionDocument(session.name, session.exercises.map { it.toDocument(unit) })
        },
    )

    private fun ExercisePlan.toDocument(unit: WeightUnit): ExerciseDocument {
        val first = sets.first()
        val uniform = sets.all { it == first } && first.type == SetType.Normal
        val rest = restSeconds?.let(::JsonPrimitive)
        return if (uniform) {
            ExerciseDocument(
                name = name,
                sets = JsonPrimitive(sets.size),
                reps = first.reps?.toJson(),
                load = first.loadKg?.let { unit.fromKg(it).roundTo2() },
                rir = first.rir,
                rpe = first.rpe,
                rest = rest,
                notes = notes,
                instructions = instructions?.let(::JsonPrimitive),
                loadStep = loadStepKg?.let { unit.fromKg(it).roundTo2() },
                repCap = repCap?.let(::JsonPrimitive),
                alternateWithNext = alternateWithNext.takeIf { it },
            )
        } else {
            ExerciseDocument(
                name = name,
                sets = JsonArray(sets.map { json.encodeToJsonElement(SetDocument.serializer(), it.toDocument(unit)) }),
                rest = rest,
                notes = notes,
                instructions = instructions?.let(::JsonPrimitive),
                loadStep = loadStepKg?.let { unit.fromKg(it).roundTo2() },
                repCap = repCap?.let(::JsonPrimitive),
                alternateWithNext = alternateWithNext.takeIf { it },
            )
        }
    }

    /** One planned set in the shared wire shape — also used by the workout export. */
    internal fun encodeSet(plan: SetPlan, unit: WeightUnit): SetDocument = plan.toDocument(unit)

    private fun SetPlan.toDocument(unit: WeightUnit) = SetDocument(
        reps = reps?.toJson(),
        load = loadKg?.let { unit.fromKg(it).roundTo2() },
        rir = rir,
        rpe = rpe,
        type = type.takeIf { it != SetType.Normal }?.name?.lowercase(),
    )

    private fun RepTarget.toJson(): JsonPrimitive = when {
        amrap && min > 0 -> JsonPrimitive("$min+")
        amrap -> JsonPrimitive("AMRAP")
        isRange -> JsonPrimitive("$min-$max")
        else -> JsonPrimitive(min)
    }

    private fun Double.roundTo2() = (this * 100).roundToLong() / 100.0

    // endregion
}
