package io.github.matteopollet.stepset.ui.session

import androidx.compose.foundation.layout.Arrangement
import io.github.matteopollet.stepset.domain.exerciseKey
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.FilterChip
import io.github.matteopollet.stepset.domain.MACHINE_SEPARATOR
import io.github.matteopollet.stepset.domain.machinesOf
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.domain.ExerciseRun
import io.github.matteopollet.stepset.domain.LoggedSet
import io.github.matteopollet.stepset.domain.RepTarget
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.ui.common.loadWithUnit
import io.github.matteopollet.stepset.ui.common.setName

/** Confirms deleting a logged set, naming it so the wrong one is never removed by accident. */
@Composable
fun DeleteSetDialog(run: ExerciseRun, set: LoggedSet, unit: WeightUnit, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_set_title)) },
        text = {
            Text(
                run.name + " · " + setName(run, set) +
                    " · " + loadWithUnit(set.loadKg, unit) + " × " + set.reps,
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Asks for the name of the exercise that replaces [currentName], or for another machine of the same one. */
@Composable
fun SwapExerciseDialog(
    currentName: String,
    suggestions: List<String>,
    onDismiss: () -> Unit,
    onOtherMachine: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.swap_title, currentName)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.exercise_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                NameSuggestions(suggestions.filterNot { exerciseKey(it) == exerciseKey(currentName) }, name) { name = it }
                // The same movement on another gym's machine is not a swap: its history stays its own.
                TextButton(onClick = onOtherMachine) { Text(stringResource(R.string.machine_other)) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.action_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Asks for an unplanned exercise: name, number of sets and target reps. */
@Composable
fun AddExerciseDialog(suggestions: List<String>, onDismiss: () -> Unit, onConfirm: (name: String, sets: Int, reps: RepTarget?) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var sets by rememberSaveable { mutableStateOf("3") }
    var reps by rememberSaveable { mutableStateOf("10") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_exercise_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.exercise_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                NameSuggestions(suggestions, name) { name = it }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField(sets, { sets = it }, stringResource(R.string.sets_label), Modifier.weight(1f))
                    NumberField(reps, { reps = it }, stringResource(R.string.reps_label), Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onConfirm(name, sets.toIntOrNull() ?: 3, reps.toIntOrNull()?.let(::RepTarget)) },
                enabled = name.isNotBlank(),
            ) { Text(stringResource(R.string.action_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/**
 * Picks the machine an exercise runs on. Loads only compare on one machine, so each keeps
 * its own history; naming it after the gym lets the other exercises of that gym follow.
 * Chips offer the usual machine, this exercise's known ones, then other gyms already named.
 */
@Composable
fun MachineDialog(exercise: String, current: String?, historyNames: List<String>, onDismiss: () -> Unit, onConfirm: (String?) -> Unit) {
    var machine by rememberSaveable { mutableStateOf(current.orEmpty()) }
    val gyms = historyNames.filter { MACHINE_SEPARATOR in it }.map { it.substringAfterLast(MACHINE_SEPARATOR) }
    val choices = (machinesOf(exercise, historyNames) + gyms).distinctBy(::exerciseKey).take(MAX_SUGGESTIONS)
    val focus = remember { FocusRequester() }
    // With no machine named yet there is nothing to pick: straight to typing.
    LaunchedEffect(Unit) { if (choices.isEmpty()) focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.machine_title, exercise)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.machine_body), style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = machine.isBlank(),
                        onClick = { machine = "" },
                        label = { Text(stringResource(R.string.machine_usual)) },
                    )
                    choices.forEach { choice ->
                        FilterChip(
                            selected = exerciseKey(machine) == exerciseKey(choice),
                            onClick = { machine = choice },
                            label = { Text(choice) },
                        )
                    }
                }
                OutlinedTextField(
                    value = machine,
                    onValueChange = { machine = it },
                    label = { Text(stringResource(R.string.machine_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(machine.trim().ifEmpty { null }) }) { Text(stringResource(R.string.action_confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun NumberField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier = Modifier, decimal: Boolean = false) {
    OutlinedTextField(
        value = value,
        onValueChange = { input -> onValueChange(input.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) }.replace(',', '.').take(6)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number, imeAction = ImeAction.Next),
        modifier = modifier,
    )
}

/**
 * Exercises already lifted that match what is typed, as chips: a tap fills the name, so
 * the history and the progression suggestions find it under the same spelling.
 */
@Composable
fun NameSuggestions(names: List<String>, typed: String, onPick: (String) -> Unit) {
    val query = exerciseKey(typed)
    val matches = names.filter { exerciseKey(it).contains(query) && exerciseKey(it) != query }.take(MAX_SUGGESTIONS)
    if (matches.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        matches.forEach { name -> SuggestionChip(onClick = { onPick(name) }, label = { Text(name) }) }
    }
}

private const val MAX_SUGGESTIONS = 6

/** Offers to keep a free session as a program, named, so it starts in one tap next time. */
@Composable
fun SaveFreeSessionDialog(initialName: String, onDismiss: () -> Unit, onSave: (String) -> Unit, onSkip: () -> Unit) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.save_free_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.save_free_body))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.program_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(name.trim()) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onSkip) { Text(stringResource(R.string.action_no_thanks)) } },
    )
}
