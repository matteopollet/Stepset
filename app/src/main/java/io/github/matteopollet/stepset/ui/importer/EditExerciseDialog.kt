package io.github.matteopollet.stepset.ui.importer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.domain.ExercisePlan
import io.github.matteopollet.stepset.domain.SetPlan
import io.github.matteopollet.stepset.domain.SetType
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.format.ProgramCodec
import io.github.matteopollet.stepset.ui.common.formatLoad
import io.github.matteopollet.stepset.ui.common.parseLoad
import io.github.matteopollet.stepset.ui.common.unitLabel
import io.github.matteopollet.stepset.ui.session.NameSuggestions
import io.github.matteopollet.stepset.ui.session.NumberField
import kotlinx.serialization.json.JsonPrimitive

/**
 * Fixes one imported exercise. Edits apply to the working sets; warm-up sets and
 * per-set differences such as drop sets are kept.
 */
@Composable
fun EditExerciseDialog(
    exercise: ExercisePlan,
    unit: WeightUnit,
    suggestions: List<String> = emptyList(),
    isNew: Boolean = false,
    /** True when an exercise follows this one in its session, so the two can alternate. */
    canAlternate: Boolean = false,
    onDismiss: () -> Unit,
    onSave: (ExercisePlan) -> Unit,
    onRemove: () -> Unit,
) {
    val working = exercise.sets.filter { it.type != SetType.Warmup }
    val first = working.firstOrNull() ?: SetPlan()
    var name by rememberSaveable { mutableStateOf(exercise.name) }
    var sets by rememberSaveable { mutableStateOf(working.size.toString()) }
    var reps by rememberSaveable {
        mutableStateOf(first.reps?.let { if (it.amrap) "AMRAP" else if (it.isRange) "${it.min}-${it.max}" else "${it.min}" } ?: "")
    }
    var repCap by rememberSaveable { mutableStateOf(exercise.repCap?.toString() ?: "") }
    var load by rememberSaveable { mutableStateOf(first.loadKg?.let { formatLoad(it, unit) } ?: "") }
    var loadStep by rememberSaveable { mutableStateOf(exercise.loadStepKg?.let { formatLoad(it, unit) } ?: "") }
    var rest by rememberSaveable { mutableStateOf(exercise.restSeconds?.toString() ?: "") }
    var alternate by rememberSaveable { mutableStateOf(exercise.alternateWithNext) }
    var instructions by rememberSaveable { mutableStateOf(exercise.instructions ?: "") }
    val repsValid = reps.isBlank() || runCatching { ProgramCodec.parseReps(JsonPrimitive(reps)) }.isSuccess

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isNew) R.string.add_exercise_title else R.string.edit_exercise)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.exercise_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                NameSuggestions(suggestions, name) { name = it }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField(sets, { sets = it }, stringResource(R.string.sets_label), Modifier.weight(1f))
                    OutlinedTextField(
                        value = reps,
                        onValueChange = { reps = it.take(8) },
                        label = { Text(stringResource(R.string.reps_label)) },
                        isError = !repsValid,
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField(load, { load = it }, stringResource(R.string.load_label, unitLabel(unit)), Modifier.weight(1f), decimal = true)
                    NumberField(rest, { rest = it }, stringResource(R.string.rest_label), Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField(loadStep, { loadStep = it }, stringResource(R.string.load_step_label, unitLabel(unit)), Modifier.weight(1f), decimal = true)
                    NumberField(repCap, { repCap = it }, stringResource(R.string.rep_cap_label), Modifier.weight(1f))
                }
                OutlinedTextField(
                    value = instructions,
                    onValueChange = { instructions = it },
                    label = { Text(stringResource(R.string.instructions_label)) },
                    minLines = 2,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (canAlternate) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().toggleable(alternate, role = Role.Switch) { alternate = it },
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.alternate_with_next), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(R.string.overview_pair_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(checked = alternate, onCheckedChange = null)
                    }
                }
                if (!isNew) {
                    TextButton(onClick = onRemove) {
                        Text(stringResource(R.string.remove_exercise), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && repsValid,
                onClick = {
                    val count = (sets.toIntOrNull() ?: working.size).coerceIn(1, 50)
                    val target = if (reps.isBlank()) null else ProgramCodec.parseReps(JsonPrimitive(reps))
                    val loadKg = parseLoad(load)?.let(unit::toKg)
                    val updatedWorking = List(count) { i ->
                        (working.getOrNull(i) ?: working.lastOrNull() ?: SetPlan()).copy(reps = target, loadKg = loadKg)
                    }
                    onSave(
                        exercise.copy(
                            name = name.trim(),
                            sets = exercise.sets.filter { it.type == SetType.Warmup } + updatedWorking,
                            restSeconds = rest.toIntOrNull(),
                            instructions = instructions.trim().ifEmpty { null },
                            loadStepKg = parseLoad(loadStep)?.let { unit.toKg(it).coerceAtLeast(0.0) },
                            repCap = repCap.toIntOrNull(),
                            alternateWithNext = alternate,
                        ),
                    )
                },
            ) { Text(stringResource(R.string.action_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
