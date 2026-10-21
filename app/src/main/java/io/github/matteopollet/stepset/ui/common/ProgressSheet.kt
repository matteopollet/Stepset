package io.github.matteopollet.stepset.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.data.db.ExerciseBest
import io.github.matteopollet.stepset.domain.WeightUnit
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Best working set per workout for one exercise, drawn as a line of loads over time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseProgressSheet(
    name: String,
    points: List<ExerciseBest>,
    unit: WeightUnit,
    onDismiss: () -> Unit,
    /** When set, offers "recalibrate" — forget this exercise's sets before a picked session. */
    onResetBefore: ((Long) -> Unit)? = null,
) {
    var resetting by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.history_progress, name), style = MaterialTheme.typography.headlineSmall)
            ProgressChart(points, Modifier.fillMaxWidth().height(180.dp).padding(vertical = 16.dp))
            val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            points.takeLast(6).reversed().forEach { point ->
                Text(
                    formatter.format(Instant.ofEpochMilli(point.finishedAtMs).atZone(ZoneId.systemDefault())) +
                        "  ·  " + loadWithUnit(point.bestLoadKg, unit) + " · " + point.bestReps + " " + stringResource(R.string.reps_short),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            if (onResetBefore != null && points.size >= 2) {
                TextButton(onClick = { resetting = true }, modifier = Modifier.padding(top = 4.dp)) {
                    Text(stringResource(R.string.stats_reset_action))
                }
            }
        }
    }

    if (resetting && onResetBefore != null) {
        ResetDialog(
            points = points,
            unit = unit,
            onPick = { onResetBefore(it); resetting = false },
            onDismiss = { resetting = false },
        )
    }
}

/** Pick the first session that still counts; sets from earlier workouts are forgotten. */
@Composable
private fun ResetDialog(points: List<ExerciseBest>, unit: WeightUnit, onPick: (Long) -> Unit, onDismiss: () -> Unit) {
    var cutoff by remember { mutableStateOf<Long?>(null) }
    val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    val zone = ZoneId.systemDefault()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.stats_reset_title)) },
        text = {
            Column {
                Text(stringResource(R.string.stats_reset_body), style = MaterialTheme.typography.bodyMedium)
                LazyColumn(Modifier.heightIn(max = 280.dp).padding(top = 8.dp)) {
                    // Index 0 would forget nothing; offer every later session as the new baseline.
                    items(points.drop(1)) { point ->
                        val at = point.finishedAtMs
                        ResetChoice(
                            selected = cutoff == at,
                            title = stringResource(
                                R.string.stats_reset_since,
                                formatter.format(Instant.ofEpochMilli(at).atZone(zone)),
                            ),
                            subtitle = loadWithUnit(point.bestLoadKg, unit) + " × " + point.bestReps,
                            onClick = { cutoff = at },
                        )
                    }
                    item {
                        ResetChoice(
                            selected = cutoff == Long.MAX_VALUE,
                            title = stringResource(R.string.stats_reset_all),
                            subtitle = null,
                            onClick = { cutoff = Long.MAX_VALUE },
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { cutoff?.let(onPick) }, enabled = cutoff != null) {
                Text(stringResource(R.string.stats_reset_confirm), color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun ResetChoice(selected: Boolean, title: String, subtitle: String?, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
    ) {
        RadioButton(selected = selected, onClick = onClick)
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun ProgressChart(points: List<ExerciseBest>, modifier: Modifier = Modifier) {
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val values = points.map { it.bestLoadKg ?: it.bestReps.toDouble() }
    Canvas(modifier) {
        repeat(3) { i ->
            val y = size.height * i / 2f
            drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
        if (values.isEmpty()) return@Canvas
        val min = values.min()
        val max = values.max()
        val range = (max - min).takeIf { it > 0 } ?: 1.0
        fun point(i: Int) = Offset(
            x = if (values.size == 1) size.width / 2 else size.width * i / (values.size - 1),
            y = (size.height * (1 - (values[i] - min) / range)).toFloat().coerceIn(6.dp.toPx(), size.height - 6.dp.toPx()),
        )
        for (i in 1 until values.size) {
            drawLine(line, point(i - 1), point(i), 3.dp.toPx(), StrokeCap.Round)
        }
        values.indices.forEach { i -> drawCircle(line, 5.dp.toPx(), point(i)) }
    }
}
