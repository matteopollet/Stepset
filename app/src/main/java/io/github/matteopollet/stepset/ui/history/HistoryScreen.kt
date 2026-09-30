package io.github.matteopollet.stepset.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import android.content.Intent
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.matteopollet.stepset.R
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

    StepsetScaffold(
        title = stringResource(R.string.nav_history),
        actions = {
            val shareTitle = stringResource(R.string.share_history)
            val historyTitle = stringResource(R.string.nav_history)
            IconButton(
                enabled = !history.isNullOrEmpty(),
                onClick = {
                    scope.launch {
                        val send = Intent(Intent.ACTION_SEND)
                            .setType("text/plain")
                            .putExtra(Intent.EXTRA_SUBJECT, historyTitle)
                            .putExtra(Intent.EXTRA_TEXT, viewModel.exportJson())
                        context.startActivity(Intent.createChooser(send, shareTitle))
                    }
                },
            ) {
                Icon(Icons.Rounded.Share, contentDescription = shareTitle)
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
                    WorkoutRow(workout, index, items.size, unit, zone) { onOpenWorkout(workout.id) }
                }
            }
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
    onClick: () -> Unit,
) {
    val duration = ((workout.finishedAtMs ?: workout.startedAtMs) - workout.startedAtMs) / 1000
    ListItem(
        onClick = onClick,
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
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Text(listOfNotNull(workout.sessionName, workout.programName).joinToString(" · "), style = MaterialTheme.typography.titleMedium)
    }
}
