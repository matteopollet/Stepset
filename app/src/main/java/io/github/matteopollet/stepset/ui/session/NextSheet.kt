package io.github.matteopollet.stepset.ui.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.domain.ExerciseRun
import io.github.matteopollet.stepset.domain.ExerciseStatus
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.WorkoutState
import io.github.matteopollet.stepset.ui.common.planSummary
import io.github.matteopollet.stepset.ui.common.rememberExpandedSheetState
import io.github.matteopollet.stepset.ui.common.setLabel

private data class SheetAction(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/**
 * "What's next": the plan's order is only a default. Pick any exercise now or next,
 * end the current one early, add a set, swap it, or add something unplanned.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NextSheet(
    state: WorkoutState,
    unit: WeightUnit,
    onDismiss: () -> Unit,
    onAddSet: (Long) -> Unit,
    onFinishExercise: (Long) -> Unit,
    onSwap: (ExerciseRun) -> Unit,
    onAddExercise: () -> Unit,
    onDoNow: (Long) -> Unit,
    onDoNext: (Long) -> Unit,
) {
    val current = state.current
    val remaining = state.exercises.filter { it.status == ExerciseStatus.Pending && it.id != state.currentId }
    val finished = state.exercises.filter { it.status != ExerciseStatus.Pending }
    val actions = buildList {
        if (current != null) {
            add(SheetAction(Icons.Rounded.Add, stringResource(R.string.next_add_set)) { onAddSet(current.id) })
            if (current.logged.isEmpty()) {
                add(SheetAction(Icons.Rounded.SkipNext, stringResource(R.string.next_skip_exercise)) { onFinishExercise(current.id) })
            } else {
                add(SheetAction(Icons.Rounded.Done, stringResource(R.string.next_finish_exercise)) { onFinishExercise(current.id) })
            }
            add(SheetAction(Icons.Rounded.SwapHoriz, stringResource(R.string.next_swap)) { onSwap(current) })
        }
        add(SheetAction(Icons.Rounded.AddCircleOutline, stringResource(R.string.next_add_exercise), onAddExercise))
    }
    val remainingTitle = stringResource(R.string.next_remaining)
    val doneTitle = stringResource(R.string.next_done)
    val itemColors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        LazyColumn(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item {
                Text(
                    stringResource(R.string.next_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
            current?.let { SectionTitle(it.name, primary = true) }
            itemsIndexed(actions) { index, action ->
                ListItem(
                    onClick = action.onClick,
                    leadingContent = { Icon(action.icon, contentDescription = null) },
                    shapes = ListItemDefaults.segmentedShapes(index, actions.size),
                    colors = itemColors,
                ) { Text(action.label) }
            }

            if (remaining.isNotEmpty()) {
                SectionTitle(remainingTitle)
                itemsIndexed(remaining, key = { _, run -> run.id }) { index, run ->
                    val isUpNext = run.id == state.upNext?.id
                    ListItem(
                        onClick = { onDoNow(run.id) },
                        overlineContent = if (isUpNext) {
                            { Text(stringResource(R.string.session_up_next)) }
                        } else {
                            null
                        },
                        supportingContent = { Text(planSummary(run.planned, unit)) },
                        trailingContent = {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (!isUpNext) OutlinedButton(onClick = { onDoNext(run.id) }) { Text(stringResource(R.string.next_do_next)) }
                                FilledTonalButton(onClick = { onDoNow(run.id) }) { Text(stringResource(R.string.next_do_now)) }
                            }
                        },
                        shapes = ListItemDefaults.segmentedShapes(index, remaining.size),
                        colors = itemColors,
                    ) { Text(run.name) }
                }
            }

            if (finished.isNotEmpty()) {
                SectionTitle(doneTitle)
                itemsIndexed(finished, key = { _, run -> run.id }) { index, run ->
                    ListItem(
                        onClick = { onDoNow(run.id) },
                        supportingContent = {
                            Text(
                                if (run.status == ExerciseStatus.Skipped) {
                                    stringResource(R.string.next_skipped)
                                } else {
                                    run.logged.joinToString("  ") { setLabel(it.reps, it.loadKg, unit) }
                                },
                            )
                        },
                        trailingContent = {
                            TextButton(onClick = { onDoNow(run.id) }) { Text(stringResource(R.string.next_reopen)) }
                        },
                        shapes = ListItemDefaults.segmentedShapes(index, finished.size),
                        colors = itemColors,
                    ) { Text(run.name) }
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

private fun LazyListScope.SectionTitle(text: String, primary: Boolean = false) {
    item {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            color = if (primary) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 20.dp, bottom = 6.dp),
        )
    }
}
