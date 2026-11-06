package io.github.matteopollet.stepset.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.domain.LoggedSet
import io.github.matteopollet.stepset.domain.ExerciseRun
import io.github.matteopollet.stepset.domain.ExercisePlan
import io.github.matteopollet.stepset.domain.RepTarget
import io.github.matteopollet.stepset.domain.SessionPlan
import io.github.matteopollet.stepset.domain.SetPlan
import io.github.matteopollet.stepset.domain.SetType
import io.github.matteopollet.stepset.domain.WeightUnit
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import kotlin.math.abs
import kotlin.math.roundToLong

/** Load value without unit, in the display unit: "80", "82.5", "176.4". */
fun formatLoad(kg: Double, unit: WeightUnit): String {
    val value = unit.fromKg(kg)
    val rounded = (value * 10).roundToLong() / 10.0
    return DecimalFormat("0.##", DecimalFormatSymbols.getInstance()).format(rounded)
}

/** Reads a load typed or shown by [formatLoad], whose decimal separator follows the locale. */
fun parseLoad(text: String): Double? = text.replace(',', '.').toDoubleOrNull()

@Composable
@ReadOnlyComposable
fun unitLabel(unit: WeightUnit): String = stringResource(if (unit == WeightUnit.Kg) R.string.unit_kg else R.string.unit_lb)

/** "80 kg", or the bodyweight label when there is no load. */
@Composable
@ReadOnlyComposable
fun loadWithUnit(kg: Double?, unit: WeightUnit): String =
    if (kg == null) stringResource(R.string.bodyweight_short) else "${formatLoad(kg, unit)} ${unitLabel(unit)}"

@Composable
@ReadOnlyComposable
fun repsLabel(target: RepTarget?): String = when {
    target == null -> "–"
    target.amrap && target.min > 0 -> "${target.min}+"
    target.amrap -> stringResource(R.string.amrap)
    target.isRange -> "${target.min}–${target.max}"
    else -> target.min.toString()
}

/** "80 × 12" for a performed set. */
fun setLabel(reps: Int, kg: Double?, unit: WeightUnit): String =
    if (kg == null) "$reps" else "${formatLoad(kg, unit)} × $reps"

@Composable
@ReadOnlyComposable
fun setTypeLabel(type: SetType): String? = when (type) {
    SetType.Normal -> null
    SetType.Warmup -> stringResource(R.string.set_type_warmup)
    SetType.Drop -> stringResource(R.string.set_type_drop)
    SetType.Failure -> stringResource(R.string.set_type_failure)
}

/** A new line naming the exercise this one alternates with in [session], or nothing. */
@Composable
@ReadOnlyComposable
fun alternationNote(session: SessionPlan, index: Int): String {
    val exercises = session.exercises
    val partner = when {
        exercises[index].alternateWithNext -> exercises.getOrNull(index + 1)
        index > 0 && exercises[index - 1].alternateWithNext -> exercises[index - 1]
        else -> null
    }
    return partner?.let { "\n" + stringResource(R.string.alternates_with, it.name) } ?: ""
}

/** Compact plan summary such as "4 × 8–10 · 80 kg · RIR 2". */
@Composable
@ReadOnlyComposable
fun planSummary(plan: ExercisePlan, unit: WeightUnit): String = planSummary(plan.sets, unit)

@Composable
@ReadOnlyComposable
fun planSummary(sets: List<SetPlan>, unit: WeightUnit): String {
    val working = sets.filter { it.type != SetType.Warmup }.ifEmpty { sets }
    val first = working.firstOrNull() ?: return ""
    val parts = buildList {
        add("${working.size} × ${repsLabel(first.reps)}")
        first.loadKg?.let { add(loadWithUnit(it, unit)) }
        first.rir?.let { add(stringResource(R.string.rir_value, it)) }
    }
    val warmups = sets.size - working.size
    val summary = parts.joinToString(" · ")
    return if (warmups > 0 && working.size != sets.size) {
        "$summary · ${pluralStringResource(R.plurals.sets_count, warmups, warmups)} ${stringResource(R.string.set_type_warmup).lowercase()}"
    } else {
        summary
    }
}

/** "1:05" or "12:40" or "1:02:03". */
fun formatClock(totalSeconds: Long): String {
    val s = abs(totalSeconds)
    val h = s / 3600
    val m = (s % 3600) / 60
    val sec = s % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** "1 h 12 min" or "48 min". */
fun formatDuration(totalSeconds: Long): String {
    val minutes = (totalSeconds + 30) / 60
    return if (minutes >= 60) "${minutes / 60} h ${"%02d".format(minutes % 60)}" else "$minutes min"
}

/** Volume in the display unit, grouped: "12 450 kg". */
@Composable
@ReadOnlyComposable
fun formatVolume(kg: Double, unit: WeightUnit): String =
    "${DecimalFormat("#,##0").format(unit.fromKg(kg))} ${unitLabel(unit)}"

/** "Set 2" or "Warm-up": logged sets are numbered among working sets, like the session header. */
@Composable
@ReadOnlyComposable
fun setName(run: ExerciseRun, set: LoggedSet): String =
    if (set.type == SetType.Warmup) {
        stringResource(R.string.set_type_warmup)
    } else {
        stringResource(R.string.set_number, run.logged.filter { it.type != SetType.Warmup }.indexOf(set) + 1)
    }
