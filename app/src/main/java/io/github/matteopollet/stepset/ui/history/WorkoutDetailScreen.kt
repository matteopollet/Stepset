package io.github.matteopollet.stepset.ui.history

import android.content.Intent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.data.db.ExerciseBest
import io.github.matteopollet.stepset.domain.ExerciseRun
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.WorkoutState
import io.github.matteopollet.stepset.format.WorkoutExport
import io.github.matteopollet.stepset.ui.common.SectionHeader
import io.github.matteopollet.stepset.ui.common.StepsetScaffold
import io.github.matteopollet.stepset.ui.common.formatDuration
import io.github.matteopollet.stepset.ui.common.formatVolume
import io.github.matteopollet.stepset.ui.common.loadWithUnit
import io.github.matteopollet.stepset.ui.common.rememberExpandedSheetState
import io.github.matteopollet.stepset.ui.common.setLabel
import io.github.matteopollet.stepset.ui.common.stepsetViewModel
import io.github.matteopollet.stepset.ui.theme.Numerals
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun WorkoutDetailScreen(workoutId: Long, onBack: () -> Unit) {
    val viewModel = stepsetViewModel(key = "workout-$workoutId") { WorkoutDetailViewModel(workoutId, it.workouts, it.settings) }
    val workout by viewModel.workout.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    var progressFor by remember { mutableStateOf<String?>(null) }

    val state = workout ?: return
    val performed = state.exercises.filter { it.logged.isNotEmpty() }
    val date = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)
        .format(Instant.ofEpochMilli(state.startedAtMs).atZone(ZoneId.systemDefault()))
    val durationSeconds = ((state.finishedAtMs ?: state.startedAtMs) - state.startedAtMs) / 1000

    StepsetScaffold(
        title = state.sessionName,
        subtitle = date,
        onBack = onBack,
        actions = {
            val shareTitle = stringResource(R.string.share_workout)
            IconButton(onClick = {
                val send = Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, state.sessionName)
                    .putExtra(Intent.EXTRA_TEXT, WorkoutExport.exportJson(state, unit))
                context.startActivity(Intent.createChooser(send, shareTitle))
            }) {
                Icon(Icons.Rounded.Share, contentDescription = shareTitle)
            }
            IconButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Rounded.Delete, contentDescription = stringResource(R.string.delete_workout))
            }
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item {
                Text(
                    listOf(
                        formatDuration(durationSeconds),
                        formatVolume(state.volumeKg, unit),
                        pluralStringResource(R.plurals.sets_count, state.loggedSets.size, state.loggedSets.size),
                    ).joinToString("  ·  "),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
            item {
                SectionHeader(stringResource(R.string.history_timeline))
                Timeline(state, Modifier.fillMaxWidth().padding(horizontal = 8.dp))
                Text(
                    stringResource(R.string.history_timeline_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
            item { SectionHeader(pluralStringResource(R.plurals.exercises_count, performed.size, performed.size)) }
            itemsIndexed(performed, key = { _, run -> run.id }) { index, run ->
                ListItem(
                    onClick = { progressFor = run.name },
                    supportingContent = {
                        Text(run.logged.joinToString("   ") { setLabel(it.reps, it.loadKg, unit) }, style = Numerals.Row)
                    },
                    shapes = ListItemDefaults.segmentedShapes(index, performed.size),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) { Text(run.name) }
            }
        }
    }

    progressFor?.let { name ->
        ProgressSheet(name, viewModel, unit, onDismiss = { progressFor = null })
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_workout_title)) },
            text = { Text(stringResource(R.string.delete_workout_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { viewModel.delete(); onBack() }
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/**
 * The workout on a time axis: each exercise is a block as long as it actually took, from
 * the end of the previous exercise to its last set; each set is a tick; gaps are rest.
 */
@Composable
private fun Timeline(state: WorkoutState, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val start = state.startedAtMs
    val end = (state.finishedAtMs ?: state.loggedSets.maxOfOrNull { it.completedAtMs } ?: start).coerceAtLeast(start + 1)
    val runs: List<ExerciseRun> = state.exercises.filter { it.logged.isNotEmpty() }.sortedBy { it.logged.first().completedAtMs }
    val palette = listOf(colors.primary, colors.tertiary, colors.secondary)
    Canvas(modifier.height(56.dp).semantics { contentDescription = runs.joinToString { it.name } }) {
        val span = (end - start).toFloat()
        fun x(t: Long) = (t - start) / span * size.width
        drawRoundRect(colors.surfaceContainerHighest, size = size, cornerRadius = CornerRadius(16.dp.toPx()))
        var previousEnd = start
        runs.forEachIndexed { i, run ->
            val blockStart = maxOf(previousEnd, run.logged.first().completedAtMs - 60_000)
            val blockEnd = run.logged.last().completedAtMs
            val color = palette[i % palette.size]
            drawRoundRect(
                color.copy(alpha = 0.28f),
                topLeft = Offset(x(blockStart), 6.dp.toPx()),
                size = Size((x(blockEnd) - x(blockStart)).coerceAtLeast(4.dp.toPx()), size.height - 12.dp.toPx()),
                cornerRadius = CornerRadius(10.dp.toPx()),
            )
            run.logged.forEach { set ->
                val cx = x(set.completedAtMs)
                drawLine(color, Offset(cx, 12.dp.toPx()), Offset(cx, size.height - 12.dp.toPx()), 4.dp.toPx(), StrokeCap.Round)
            }
            previousEnd = blockEnd
        }
    }
}

/** Best working set per workout for one exercise, drawn as a line of loads over time. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProgressSheet(name: String, viewModel: WorkoutDetailViewModel, unit: WeightUnit, onDismiss: () -> Unit) {
    val flow = remember(name) { viewModel.progress(name) }
    val points by flow.collectAsStateWithLifecycle(emptyList())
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
        }
    }
}

@Composable
private fun ProgressChart(points: List<ExerciseBest>, modifier: Modifier = Modifier) {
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
