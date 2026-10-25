package io.github.matteopollet.stepset.ui.common

import io.github.matteopollet.stepset.ui.theme.Numerals
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Arrangement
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
    /** When set, offers to file the exercise under another machine (from a past workout). */
    onChangeMachine: (() -> Unit)? = null,
) {
    var resetting by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.history_progress, name), style = MaterialTheme.typography.headlineSmall)
            ProgressChart(points, unit, Modifier.fillMaxWidth().padding(vertical = 16.dp))
            val formatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
            points.takeLast(6).reversed().forEach { point ->
                Text(
                    formatter.format(Instant.ofEpochMilli(point.finishedAtMs).atZone(ZoneId.systemDefault())) +
                        "  ·  " + loadWithUnit(point.bestLoadKg, unit) + " × " + point.bestReps,
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(vertical = 4.dp),
                )
            }
            if (onResetBefore != null && points.size >= 2) {
                TextButton(onClick = { resetting = true }, modifier = Modifier.padding(top = 4.dp)) {
                    Text(stringResource(R.string.stats_reset_action))
                }
            }
            if (onChangeMachine != null) {
                TextButton(onClick = onChangeMachine) { Text(stringResource(R.string.machine_change)) }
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

/**
 * The best real set of each workout, as a line of loads (reps for bodyweight work). Tap or
 * slide to read a session: its date and set sit above the line, the latest by default, and
 * the axis names the lightest and heaviest loads and the first and last dates.
 */
@Composable
fun ProgressChart(points: List<ExerciseBest>, unit: WeightUnit, modifier: Modifier = Modifier) {
    if (points.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val byLoad = points.any { it.bestLoadKg != null }
    val values = points.map { if (byLoad) it.bestLoadKg ?: 0.0 else it.bestReps.toDouble() }
    var selected by rememberSaveable(points.size) { mutableIntStateOf(points.lastIndex) }
    val haptics = LocalHapticFeedback.current
    val dates = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
    val zone = ZoneId.systemDefault()
    fun date(point: ExerciseBest) = dates.format(Instant.ofEpochMilli(point.finishedAtMs).atZone(zone))
    val top = if (byLoad) loadWithUnit(values.max(), unit) else values.max().toInt().toString()
    val bottom = if (byLoad) loadWithUnit(values.min(), unit) else values.min().toInt().toString()
    val point = points[selected.coerceIn(points.indices)]

    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(date(point), style = MaterialTheme.typography.titleSmall, color = colors.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Text(loadWithUnit(point.bestLoadKg, unit) + " × " + point.bestReps, style = Numerals.Chip)
        }
        Row(Modifier.fillMaxWidth().height(160.dp).padding(top = 12.dp)) {
            Column(Modifier.fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                Text(top, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                Text(bottom, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            Canvas(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = 12.dp)
                    .scrub(points.size, points = true) { index ->
                        if (index != selected) {
                            selected = index
                            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                        }
                    }
                    .semantics { contentDescription = points.joinToString { date(it) + " " + setLabel(it.bestReps, it.bestLoadKg, unit) } },
            ) {
                val inset = 10.dp.toPx() // room for the read dot and its ring
                repeat(3) { i ->
                    val y = inset + (size.height - 2 * inset) * i / 2f
                    drawLine(colors.outlineVariant, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                }
                val min = values.min()
                val range = (values.max() - min).takeIf { it > 0 } ?: 1.0
                fun at(i: Int) = Offset(
                    x = if (values.size == 1) size.width / 2 else inset + (size.width - 2 * inset) * i / (values.size - 1),
                    y = (inset + (size.height - 2 * inset) * (1 - (values[i] - min) / range)).toFloat(),
                )
                val guide = at(selected.coerceIn(values.indices))
                drawLine(colors.outline, Offset(guide.x, 0f), Offset(guide.x, size.height), 1.dp.toPx())
                for (i in 1 until values.size) drawLine(colors.primary, at(i - 1), at(i), 3.dp.toPx(), StrokeCap.Round)
                values.indices.forEach { i -> drawCircle(colors.primary, 4.dp.toPx(), at(i)) }
                // The read session: a larger dot with a surface ring, so it lifts off the line.
                drawCircle(colors.surface, 9.dp.toPx(), guide)
                drawCircle(colors.primary, 7.dp.toPx(), guide)
            }
        }
        Row(Modifier.padding(start = 0.dp, top = 6.dp)) {
            Text(date(points.first()), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            if (points.size > 1) Text(date(points.last()), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}
