package io.github.matteopollet.stepset.ui.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.ui.common.rememberExpandedSheetState
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.ui.common.formatLoad
import io.github.matteopollet.stepset.ui.common.parseLoad
import io.github.matteopollet.stepset.ui.common.unitLabel
import io.github.matteopollet.stepset.ui.theme.Numerals
import java.text.DecimalFormatSymbols

enum class NumpadField { Load, Reps }

/** What the numpad edits: the next set of the current exercise, or a set already logged. */
sealed interface NumpadTarget {
    data object Draft : NumpadTarget
    data class Logged(val exerciseId: Long, val setId: Long) : NumpadTarget
}

data class NumpadRequest(
    val target: NumpadTarget,
    val field: NumpadField,
    val reps: Int,
    val loadKg: Double?,
    val previousReps: Int?,
    val previousLoadKg: Double?,
    /** Log the set as soon as the values are confirmed (used when reps must be entered first). */
    val completeOnConfirm: Boolean = false,
)

/**
 * A gym-grade keypad: the first key replaces the value, ± steps by a plate increment,
 * "Previous" copies the last set, and a load can be applied to all remaining sets.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun NumpadSheet(
    request: NumpadRequest,
    unit: WeightUnit,
    onDismiss: () -> Unit,
    onConfirm: (reps: Int, loadKg: Double?, applyToRemaining: Boolean) -> Unit,
    onDelete: (() -> Unit)? = null,
) {
    var field by rememberSaveable { mutableStateOf(request.field) }
    var loadText by rememberSaveable { mutableStateOf(request.loadKg?.let { formatLoad(it, unit) } ?: "") }
    var repsText by rememberSaveable { mutableStateOf(request.reps.toString()) }
    var replaceNext by rememberSaveable { mutableStateOf(true) }
    var applyToRemaining by rememberSaveable { mutableStateOf(false) }
    val loadStep = if (unit == WeightUnit.Kg) 2.5 else 5.0
    // Typed loads use the same separator as every load shown by formatLoad.
    val decimal = DecimalFormatSymbols.getInstance().decimalSeparator

    fun select(newField: NumpadField) {
        field = newField
        replaceNext = true
    }

    fun type(key: Char) {
        val current = if (field == NumpadField.Load) loadText else repsText
        val base = if (replaceNext) "" else current
        replaceNext = false
        val next = when {
            key == decimal && (field == NumpadField.Reps || base.contains('.') || base.contains(',')) -> base
            key == decimal && base.isEmpty() -> "0$decimal"
            base.length >= 6 -> base
            else -> base + key
        }
        if (field == NumpadField.Load) loadText = next else repsText = next
    }

    fun backspace() {
        replaceNext = false
        if (field == NumpadField.Load) loadText = loadText.dropLast(1) else repsText = repsText.dropLast(1)
    }

    fun step(direction: Int) {
        replaceNext = true
        if (field == NumpadField.Load) {
            val value = (parseLoad(loadText) ?: 0.0) + direction * loadStep
            loadText = formatLoad(unit.toKg(value.coerceAtLeast(0.0)), unit)
        } else {
            repsText = ((repsText.toIntOrNull() ?: 0) + direction).coerceAtLeast(0).toString()
        }
    }

    fun copyPrevious() {
        request.previousReps?.let { repsText = it.toString() }
        loadText = request.previousLoadKg?.let { formatLoad(it, unit) } ?: ""
        replaceNext = true
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                ToggleButton(
                    checked = field == NumpadField.Load,
                    onCheckedChange = { select(NumpadField.Load) },
                    shapes = ButtonGroupDefaults.connectedLeadingButtonShapes(),
                    modifier = Modifier.weight(1f).height(88.dp),
                ) {
                    FieldValue(
                        label = stringResource(R.string.numpad_load),
                        value = loadText.ifEmpty { stringResource(R.string.bodyweight_short) },
                        suffix = if (loadText.isEmpty()) null else unitLabel(unit),
                    )
                }
                ToggleButton(
                    checked = field == NumpadField.Reps,
                    onCheckedChange = { select(NumpadField.Reps) },
                    shapes = ButtonGroupDefaults.connectedTrailingButtonShapes(),
                    modifier = Modifier.weight(1f).height(88.dp),
                ) {
                    FieldValue(label = stringResource(R.string.numpad_reps), value = repsText.ifEmpty { "0" }, suffix = null)
                }
            }

            val keyRows = listOf("123", "456", "789")
            keyRows.forEachIndexed { index, row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { key -> Key(onClick = { type(key) }) { Text(key.toString(), style = Numerals.Chip) } }
                    when (index) {
                        0 -> Key(onClick = { step(1) }, tonal = true) {
                            Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.numpad_increase))
                        }
                        1 -> Key(onClick = { step(-1) }, tonal = true) {
                            Icon(Icons.Rounded.Remove, contentDescription = stringResource(R.string.numpad_decrease))
                        }
                        else -> Key(onClick = ::copyPrevious, tonal = true, enabled = request.previousReps != null) {
                            Icon(Icons.Rounded.History, contentDescription = stringResource(R.string.numpad_previous))
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Key(onClick = { type(decimal) }, enabled = field == NumpadField.Load) { Text(decimal.toString(), style = Numerals.Chip) }
                Key(onClick = { type('0') }) { Text("0", style = Numerals.Chip) }
                Key(onClick = ::backspace) {
                    Icon(Icons.AutoMirrored.Rounded.Backspace, contentDescription = stringResource(R.string.numpad_backspace))
                }
                Key(onClick = { loadText = ""; field = NumpadField.Load; replaceNext = true }, tonal = true) {
                    Text(stringResource(R.string.bodyweight_short), style = MaterialTheme.typography.labelLarge)
                }
            }

            if (request.target == NumpadTarget.Draft) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(applyToRemaining, role = Role.Checkbox) { applyToRemaining = it }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = applyToRemaining, onCheckedChange = null)
                    Text(
                        stringResource(R.string.numpad_apply_remaining),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (onDelete != null) {
                    OutlinedButton(
                        onClick = onDelete,
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.height(64.dp),
                    ) {
                        Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.action_delete))
                    }
                }
                Button(
                    onClick = {
                        val reps = repsText.toIntOrNull() ?: request.reps
                        val load = parseLoad(loadText)?.let(unit::toKg)
                        onConfirm(reps, load, applyToRemaining)
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.weight(1f).height(64.dp),
                ) {
                    Text(stringResource(R.string.action_done), style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun FieldValue(label: String, value: String, suffix: String?) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelMedium)
        Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = Numerals.Chip.copy(fontSize = Numerals.Chip.fontSize * 1.4f), maxLines = 1)
            suffix?.let { Text(" $it", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(bottom = 4.dp)) }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RowScope.Key(
    onClick: () -> Unit,
    tonal: Boolean = false,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val modifier = Modifier.weight(1f).height(60.dp)
    if (tonal) {
        FilledTonalButton(onClick = onClick, enabled = enabled, shapes = ButtonDefaults.shapes(), modifier = modifier) { content() }
    } else {
        OutlinedButton(onClick = onClick, enabled = enabled, shapes = ButtonDefaults.shapes(), modifier = modifier) { content() }
    }
}
