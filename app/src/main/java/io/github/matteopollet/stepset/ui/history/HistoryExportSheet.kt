package io.github.matteopollet.stepset.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material.icons.rounded.FormatListNumbered
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.ui.common.rememberExpandedSheetState
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** How much history to export: everything, a count, since a date, or a hand-picked selection. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryExportSheet(
    workoutCount: Int,
    onAll: () -> Unit,
    onLast: (Int) -> Unit,
    onSince: (Long) -> Unit,
    onPick: () -> Unit,
    onDismiss: () -> Unit,
) {
    var pickingCount by remember { mutableStateOf(false) }
    var pickingDate by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp)) {
            Text(
                stringResource(R.string.share_history),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
            )
            val itemColors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
            val options = listOf(
                Option(
                    Icons.Rounded.SelectAll,
                    stringResource(R.string.export_all),
                    pluralStringResource(R.plurals.sessions_count, workoutCount, workoutCount),
                    onAll,
                ),
                Option(Icons.Rounded.FormatListNumbered, stringResource(R.string.export_last), null) { pickingCount = true },
                Option(Icons.Rounded.DateRange, stringResource(R.string.export_since), null) { pickingDate = true },
                Option(Icons.Rounded.Checklist, stringResource(R.string.export_pick), null, onPick),
            )
            Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                options.forEachIndexed { index, option ->
                    ListItem(
                        onClick = option.onClick,
                        leadingContent = { Icon(option.icon, contentDescription = null) },
                        supportingContent = option.subtitle?.let { { Text(it) } },
                        shapes = ListItemDefaults.segmentedShapes(index, options.size),
                        colors = itemColors,
                    ) { Text(option.title) }
                }
            }
        }
        if (pickingCount) {
            LastSessionsDialog(onConfirm = { pickingCount = false; onLast(it) }, onDismiss = { pickingCount = false })
        }
        if (pickingDate) {
            SinceDateDialog(onConfirm = { pickingDate = false; onSince(it) }, onDismiss = { pickingDate = false })
        }
    }
}

@Composable
private fun LastSessionsDialog(onConfirm: (Int) -> Unit, onDismiss: () -> Unit) {
    var count by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.export_last_title)) },
        text = {
            OutlinedTextField(
                value = count,
                onValueChange = { input -> count = input.filter(Char::isDigit) },
                label = { Text(stringResource(R.string.export_count_label)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(
                enabled = count.toIntOrNull()?.let { it > 0 } == true,
                onClick = { count.toIntOrNull()?.let(onConfirm) },
            ) { Text(stringResource(R.string.action_export)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
    LaunchedEffect(Unit) { focus.requestFocus() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SinceDateDialog(onConfirm: (Long) -> Unit, onDismiss: () -> Unit) {
    val picker = rememberDatePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                enabled = picker.selectedDateMillis != null,
                onClick = {
                    val fromMs = Instant.ofEpochMilli(picker.selectedDateMillis!!).atZone(ZoneOffset.UTC).toLocalDate()
                        .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
                    onConfirm(fromMs)
                },
            ) { Text(stringResource(R.string.action_export)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    ) {
        DatePicker(picker)
    }
}

private data class Option(val icon: ImageVector, val title: String, val subtitle: String?, val onClick: () -> Unit)
