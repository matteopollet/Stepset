package io.github.matteopollet.stepset.format

import io.github.matteopollet.stepset.domain.LoggedSet
import io.github.matteopollet.stepset.domain.RepTarget
import io.github.matteopollet.stepset.domain.SetPlan
import io.github.matteopollet.stepset.domain.SetType
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.WorkoutState
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong

/**
 * A past workout as compact text to hand to an AI (or a coach) for analysis: the plan
 * next to what was actually done. English like the program format; loads use the
 * display unit, stated once next to the volume.
 */
object WorkoutExport {

    fun shareText(state: WorkoutState, unit: WeightUnit): String {
        val date = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
            .format(Instant.ofEpochMilli(state.startedAtMs).atZone(ZoneId.systemDefault()))
        val endMs = state.finishedAtMs ?: state.loggedSets.maxOfOrNull { it.completedAtMs } ?: state.startedAtMs
        val out = StringBuilder()

        out.append(state.sessionName)
        state.programName?.let { out.append(" · ").append(it) }
        out.append('\n')
        out.append(date).append(" · ")
            .append(durationLabel((endMs - state.startedAtMs) / 1000)).append(" · ")
            .append(state.loggedSets.size).append(" sets · ")
            .append(volumeLabel(state.volumeKg, unit)).append('\n')

        val performed = state.exercises.filter { it.logged.isNotEmpty() }
        val skipped = state.exercises.filter { it.logged.isEmpty() }
        performed.forEach { run ->
            out.append('\n')
            out.append(run.name)
            run.replacedName?.let { out.append(" (was: $it)") }
            val plan = planLabel(run.planned, unit)
            if (plan.isNotEmpty()) out.append(" — planned: ").append(plan)
            out.append(" — rest: ").append(run.restSeconds).append(" s").append('\n')
            run.logged.forEachIndexed { index, set ->
                out.append("${index + 1}. ").append(setLabel(set, unit))
                val flags = buildList {
                    set.rir?.let { add("RIR $it") }
                    typeLabel(set.type)?.let { add(it) }
                }
                if (flags.isNotEmpty()) out.append(" · ").append(flags.joinToString(" · "))
                out.append('\n')
            }
            run.notes?.let { out.append("notes: ").append(it).append('\n') }
        }
        if (skipped.isNotEmpty()) {
            out.append("\nSkipped: ").append(skipped.joinToString(", ") { it.name }).append('\n')
        }
        return out.toString().trimEnd()
    }

    /** "80 × 12" or "BW × 12"; the unit is stated once in the header. */
    private fun setLabel(set: LoggedSet, unit: WeightUnit): String =
        "${if (set.loadKg == null) "BW" else loadLabel(set.loadKg, unit)} × ${set.reps}"

    /** "4 × 8–10 · 80 kg · RIR 2 (+1 warm-up)". */
    private fun planLabel(sets: List<SetPlan>, unit: WeightUnit): String {
        val working = sets.filter { it.type != SetType.Warmup }.ifEmpty { sets }
        val first = working.firstOrNull() ?: return ""
        val parts = mutableListOf("${working.size} × ${repsLabel(first.reps)}")
        first.loadKg?.let { parts.add(loadLabel(it, unit)) }
        first.rir?.let { parts.add("RIR $it") }
        first.rpe?.let { parts.add("RPE ${it.toString().removeSuffix(".0")}") }
        val warmups = sets.size - working.size
        val summary = parts.joinToString(" · ")
        return if (warmups > 0) "$summary (+$warmups warm-up)" else summary
    }

    private fun repsLabel(target: RepTarget?): String = when {
        target == null -> "–"
        target.amrap && target.min > 0 -> "${target.min}+"
        target.amrap -> "AMRAP"
        target.isRange -> "${target.min}–${target.max}"
        else -> target.min.toString()
    }

    private fun typeLabel(type: SetType): String? = when (type) {
        SetType.Normal -> null
        SetType.Warmup -> "warm-up"
        SetType.Drop -> "drop"
        SetType.Failure -> "failure"
    }

    private fun loadLabel(kg: Double, unit: WeightUnit): String {
        val rounded = (unit.fromKg(kg) * 10).roundToLong() / 10.0
        return "${DecimalFormat("0.##", DecimalFormatSymbols.getInstance()).format(rounded)} ${unit.name.lowercase()}"
    }

    private fun volumeLabel(kg: Double, unit: WeightUnit): String =
        "${DecimalFormat("#,##0", DecimalFormatSymbols.getInstance()).format(unit.fromKg(kg))} ${unit.name.lowercase()}"

    /** "48 min" or "1 h 12". */
    private fun durationLabel(totalSeconds: Long): String {
        val minutes = (totalSeconds + 30) / 60
        return if (minutes >= 60) "${minutes / 60} h ${"%02d".format(minutes % 60)}" else "$minutes min"
    }
}
