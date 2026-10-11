package io.github.matteopollet.stepset.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.data.HistoryFilter
import io.github.matteopollet.stepset.data.db.WorkoutEntity
import io.github.matteopollet.stepset.ui.common.EmptyState
import io.github.matteopollet.stepset.ui.common.SectionHeader
import io.github.matteopollet.stepset.ui.common.StepsetScaffold
import io.github.matteopollet.stepset.ui.common.formatDuration
import io.github.matteopollet.stepset.ui.common.formatVolume
import io.github.matteopollet.stepset.ui.common.stepsetViewModel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun HistoryScreen(onOpenWorkout: (Long) -> Unit) {
    val viewModel = stepsetViewModel { HistoryViewModel(it.workouts, it.settings) }
    val history by viewModel.history.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var exportSheet by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<Set<Long>?>(null) }
    BackHandler(enabled = selection != null) { selection = null }

    val shareTitle = stringResource(R.string.share_history)
    val historyTitle = stringResource(R.string.nav_history)
    fun share(filter: HistoryFilter) {
        scope.launch {
            val send = Intent(Intent.ACTION_SEND)
                .setType("text/plain")
                .putExtra(Intent.EXTRA_SUBJECT, historyTitle)
                .putExtra(Intent.EXTRA_TEXT, viewModel.exportJson(filter))
            context.startActivity(Intent.createChooser(send, shareTitle))
        }
    }

    StepsetScaffold(
        title = selection?.let { selected ->
            if (selected.isEmpty()) {
                stringResource(R.string.export_pick)
            } else {
                pluralStringResource(R.plurals.history_selected, selected.size, selected.size)
            }
        } ?: stringResource(R.string.nav_history),
        actions = {
            if (selection == null) {
                IconButton(enabled = !history.isNullOrEmpty(), onClick = { exportSheet = true }) {
                    Icon(Icons.Rounded.Share, contentDescription = shareTitle)
                }
            }
        },
        bottomBar = {
            selection?.let { selected ->
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    FilledTonalButton(
                        onClick = { selection = null },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.weight(1f),
                    ) { Text(stringResource(R.string.action_cancel)) }
                    Button(
                        onClick = { share(HistoryFilter.Selection(selected)); selection = null },
                        enabled = selected.isNotEmpty(),
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(pluralStringResource(R.plurals.share_selection, selected.size, selected.size))
                    }
                }
            }
        },
    ) { padding ->
        val workouts = history ?: return@StepsetScaffold
        if (workouts.isEmpty()) {
            EmptyState(
                icon = Icons.Rounded.History,
                title = stringResource(R.string.history_empty_title),
                body = stringResource(R.string.history_empty_body),
                modifier = Modifier.padding(padding),
            )
            return@StepsetScaffold
        }
        val zone = ZoneId.systemDefault()
        val months = workouts.groupBy { monthFormatter.format(Instant.ofEpochMilli(it.startedAtMs).atZone(zone)) }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            months.forEach { (month, items) ->
                item(key = month) { SectionHeader(month.replaceFirstChar { it.titlecase() }) }
                itemsIndexed(items, key = { _, it -> it.id }) { index, workout ->
                    WorkoutRow(
                        workout = workout,
                        index = index,
                        count = items.size,
                        unit = unit,
                        zone = zone,
                        selected = selection?.contains(workout.id),
                        onToggle = {
                            val current = selection.orEmpty()
                            selection = if (workout.id in current) current - workout.id else current + workout.id
                        },
                    ) { onOpenWorkout(workout.id) }
                }
            }
        }
        if (exportSheet) {
            HistoryExportSheet(
                workoutCount = workouts.size,
                onAll = { exportSheet = false; share(HistoryFilter.All) },
                onLast = { exportSheet = false; share(HistoryFilter.Last(it)) },
                onSince = { exportSheet = false; share(HistoryFilter.Since(it)) },
                onPick = { exportSheet = false; selection = emptySet() },
                onDismiss = { exportSheet = false },
            )
        }
    }
}

private val monthFormatter = DateTimeFormatter.ofPattern("LLLL yyyy")
private val dayFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

@Composable
private fun WorkoutRow(
    workout: WorkoutEntity,
    index: Int,
    count: Int,
    unit: io.github.matteopollet.stepset.domain.WeightUnit,
    zone: ZoneId,
    selected: Boolean?,
    onToggle: () -> Unit,
    onClick: () -> Unit,
) {
    val duration = ((workout.finishedAtMs ?: workout.startedAtMs) - workout.startedAtMs) / 1000
    val isSelected = selected == true
    val container by animateColorAsState(
        targetValue = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        label = "selectedRow",
    )
    ListItem(
        onClick = if (selected != null) onToggle else onClick,
        leadingContent = selected?.let { checked ->
            { Checkbox(checked = checked, onCheckedChange = null) }
        },
        overlineContent = { Text(dayFormatter.format(Instant.ofEpochMilli(workout.startedAtMs).atZone(zone))) },
        supportingContent = {
            Text(
                listOf(
                    formatDuration(duration),
                    formatVolume(workout.volumeKg, unit),
                    pluralStringResource(R.plurals.sets_count, workout.setCount, workout.setCount),
                ).joinToString(" · "),
            )
        },
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = ListItemDefaults.colors(
            containerColor = container,
            headlineColor = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else Color.Unspecified,
            overlineColor = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else Color.Unspecified,
            supportingColor = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else Color.Unspecified,
        ),
    ) {
        Text(listOfNotNull(workout.sessionName, workout.programName).joinToString(" · "), style = MaterialTheme.typography.titleMedium)
    }
}
