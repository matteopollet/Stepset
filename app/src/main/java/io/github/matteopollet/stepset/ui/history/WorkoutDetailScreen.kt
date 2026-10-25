package io.github.matteopollet.stepset.ui.history

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.matteopollet.stepset.R
import androidx.compose.material.icons.rounded.EmojiEvents
import io.github.matteopollet.stepset.ui.common.loadWithUnit
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.Outcome
import io.github.matteopollet.stepset.domain.ExerciseRun
import io.github.matteopollet.stepset.domain.LoggedSet
import io.github.matteopollet.stepset.domain.WorkoutState
import io.github.matteopollet.stepset.format.WorkoutExport
import io.github.matteopollet.stepset.ui.common.ExerciseProgressSheet
import io.github.matteopollet.stepset.ui.common.SectionHeader
import io.github.matteopollet.stepset.ui.common.StepsetScaffold
import io.github.matteopollet.stepset.ui.common.formatDuration
import io.github.matteopollet.stepset.ui.common.formatVolume
import io.github.matteopollet.stepset.ui.common.setLabel
import io.github.matteopollet.stepset.ui.common.stepsetViewModel
import io.github.matteopollet.stepset.ui.session.DeleteSetDialog
import io.github.matteopollet.stepset.ui.session.MachineDialog
import io.github.matteopollet.stepset.ui.session.NumpadField
import io.github.matteopollet.stepset.ui.session.NumpadRequest
import io.github.matteopollet.stepset.ui.session.NumpadSheet
import io.github.matteopollet.stepset.ui.session.NumpadTarget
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
    val outcomes by viewModel.outcomes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var confirmDelete by remember { mutableStateOf(false) }
    var progressFor by remember { mutableStateOf<ExerciseRun?>(null) }
    var machineFor by remember { mutableStateOf<ExerciseRun?>(null) }
    val historyNames by viewModel.historyNames.collectAsStateWithLifecycle()
    // A null set means a new set appended to the exercise.
    var editingSet by remember { mutableStateOf<Pair<ExerciseRun, LoggedSet?>?>(null) }
    var deletingSet by remember { mutableStateOf<Pair<ExerciseRun, LoggedSet>?>(null) }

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
                // The end of the session is its peak: say what moved before the details.
                val records = outcomes.values.count { it == Outcome.Record }
                val better = outcomes.size - records
                if (outcomes.isNotEmpty()) {
                    Text(
                        listOfNotNull(
                            records.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.history_records, it, it) },
                            better.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.history_improved, it, it) },
                        ).joinToString("  ·  "),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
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
            item {
                Column {
                    SectionHeader(pluralStringResource(R.plurals.exercises_count, performed.size, performed.size))
                    Text(
                        stringResource(R.string.history_edit_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 8.dp),
                    )
                }
            }
            itemsIndexed(performed, key = { _, run -> run.id }) { index, run ->
                ListItem(
                    onClick = { progressFor = run },
                    supportingContent = {
                        // Same cells as the session Overview: done sets filled, the add cell outlined like a pending one.
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.horizontalScroll(rememberScrollState()).padding(top = 8.dp),
                        ) {
                            run.logged.forEachIndexed { setIndex, set ->
                                val editLabel = stringResource(R.string.history_edit_set, setIndex + 1)
                                Surface(
                                    onClick = { editingSet = run to set },
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    modifier = Modifier.height(40.dp).widthIn(min = 76.dp).semantics { contentDescription = editLabel },
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text(
                                            setLabel(set.reps, set.loadKg, unit),
                                            style = Numerals.Row,
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                        )
                                    }
                                }
                            }
                            Surface(
                                onClick = { editingSet = run to null },
                                shape = RoundedCornerShape(12.dp),
                                color = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.size(width = 56.dp, height = 40.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Add, contentDescription = stringResource(R.string.next_add_set))
                                }
                            }
                        }
                    },
                    shapes = ListItemDefaults.segmentedShapes(index, performed.size),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(run.historyName, modifier = Modifier.weight(1f, fill = false))
                        outcomes[run.id]?.let { OutcomeBadge(it, unit, Modifier.padding(start = 8.dp)) }
                    }
                }
            }
        }
    }

    progressFor?.let { run ->
        val name = run.historyName
        val flow = remember(name) { viewModel.progress(name) }
        val points by flow.collectAsStateWithLifecycle(emptyList())
        ExerciseProgressSheet(
            name, points, unit,
            onDismiss = { progressFor = null },
            onResetBefore = { viewModel.resetExercise(name, it) },
            onChangeMachine = { machineFor = run; progressFor = null },
        )
    }

    machineFor?.let { run ->
        MachineDialog(
            exercise = run.name,
            current = run.machine,
            historyNames = historyNames,
            onDismiss = { machineFor = null },
            onConfirm = { machine -> viewModel.setMachine(run.id, machine); machineFor = null },
        )
    }

    editingSet?.let { (run, set) ->
        val last = run.logged.last()
        NumpadSheet(
            request = if (set != null) {
                NumpadRequest(NumpadTarget.Logged(run.id, set.id), NumpadField.Load, set.reps, set.loadKg, null, null)
            } else {
                NumpadRequest(NumpadTarget.Logged(run.id, -1), NumpadField.Load, last.reps, last.loadKg, last.reps, last.loadKg)
            },
            unit = unit,
            onDismiss = { editingSet = null },
            onConfirm = { reps, load, _ ->
                if (set != null) viewModel.updateSet(run.id, set.id, reps, load) else viewModel.addSet(run.id, reps, load)
                editingSet = null
            },
            onDelete = set?.let { { deletingSet = run to it; editingSet = null } },
        )
    }

    deletingSet?.let { (run, set) ->
        DeleteSetDialog(run, set, unit, onDismiss = { deletingSet = null }) {
            viewModel.deleteSet(run.id, set.id)
            deletingSet = null
        }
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
                }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** "Record", or what beat last time: "+2,5 kg", "+1 rep". */
@Composable
private fun OutcomeBadge(outcome: Outcome, unit: WeightUnit, modifier: Modifier = Modifier) {
    val text = when (outcome) {
        Outcome.Record -> stringResource(R.string.outcome_record)
        is Outcome.Better -> when {
            outcome.loadDeltaKg > 0.01 -> "+" + loadWithUnit(outcome.loadDeltaKg, unit)
            else -> pluralStringResource(R.plurals.stats_reps_up, outcome.repsDelta, outcome.repsDelta)
        }
    }
    val record = outcome == Outcome.Record
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (record) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondaryContainer,
        modifier = modifier,
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            if (record) Icon(Icons.Rounded.EmojiEvents, contentDescription = null, modifier = Modifier.size(16.dp).padding(end = 4.dp))
            Text(text, style = MaterialTheme.typography.labelLarge)
        }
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
