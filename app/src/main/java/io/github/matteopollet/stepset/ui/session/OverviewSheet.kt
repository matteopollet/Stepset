package io.github.matteopollet.stepset.ui.session

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Done
import androidx.compose.material.icons.rounded.MoreTime
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.domain.ExerciseRun
import io.github.matteopollet.stepset.domain.ExerciseStatus
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.WorkoutState
import io.github.matteopollet.stepset.domain.extendSession
import io.github.matteopollet.stepset.ui.common.CreateRow
import io.github.matteopollet.stepset.ui.common.formatLoad
import io.github.matteopollet.stepset.ui.common.rememberExpandedSheetState
import io.github.matteopollet.stepset.ui.common.repsLabel
import io.github.matteopollet.stepset.ui.theme.Numerals
import kotlinx.coroutines.launch

/**
 * The whole workout, and the one place to change it. A fixed grid, one row per exercise and
 * one cell per set: tap a row to move to that exercise (reopening it if finished), a logged
 * cell to correct it. The current row carries its own actions (extra set, finish or skip,
 * swap); adding an exercise closes the list. Rows never move; only values and states change.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverviewSheet(
    state: WorkoutState,
    unit: WeightUnit,
    onDismiss: () -> Unit,
    onSelect: (Long) -> Unit,
    onEditSet: (exerciseId: Long, setId: Long) -> Unit,
    onAddSet: (Long) -> Unit,
    onFinishExercise: (Long) -> Unit,
    onSwap: () -> Unit,
    onAddExercise: () -> Unit,
    onExtend: () -> Unit,
    onPair: (Long, Long) -> Unit,
    onUnpair: (Long) -> Unit,
) {
    val sheetState = rememberExpandedSheetState()
    val scope = rememberCoroutineScope()
    // Leaving through an action slides the sheet away instead of cutting it off.
    fun close(then: () -> Unit) {
        scope.launch { sheetState.hide() }.invokeOnCompletion { then() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        LazyColumn(
            Modifier.fillMaxWidth().navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Column(Modifier.padding(horizontal = 8.dp, vertical = 8.dp)) {
                    Text(stringResource(R.string.session_overview), style = MaterialTheme.typography.headlineSmall)
                    Text(
                        stringResource(R.string.overview_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.exercises, key = { it.id }) { run ->
                OverviewRow(
                    run = run,
                    isCurrent = run.id == state.currentId,
                    isUpNext = run.id == state.upNext?.id,
                    unit = unit,
                    onClick = { close { onSelect(run.id) } },
                    onEditSet = { setId -> close { onEditSet(run.id, setId) } },
                    onAddSet = { close { onAddSet(run.id) } },
                    onFinish = { close { onFinishExercise(run.id) } },
                    onSwap = { close(onSwap) },
                )
            }
            item {
                CreateRow(Icons.Rounded.Add, stringResource(R.string.next_add_exercise), Modifier.padding(top = 4.dp), onClick = { close(onAddExercise) })
            }
            val current = state.current
            val partner = state.upNext
            if (current != null && partner != null) {
                item {
                    if (current.pairedWith == partner.id) {
                        CreateRow(Icons.Rounded.Repeat, stringResource(R.string.overview_unpair), onClick = { onUnpair(current.id) })
                    } else {
                        CreateRow(
                            Icons.Rounded.Repeat,
                            stringResource(R.string.overview_pair, partner.name),
                            body = stringResource(R.string.overview_pair_body),
                            onClick = { onPair(current.id, partner.id) },
                        )
                    }
                }
            }
            // Offered only on request, never pushed: hidden once no exercise can take another set.
            if (state.extendSession(EXTEND_SECONDS) != state) {
                item {
                    CreateRow(
                        Icons.Rounded.MoreTime,
                        stringResource(R.string.overview_extend),
                        body = stringResource(R.string.overview_extend_body, EXTEND_SECONDS / 60),
                        onClick = onExtend,
                    )
                }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun OverviewRow(
    run: ExerciseRun,
    isCurrent: Boolean,
    isUpNext: Boolean,
    unit: WeightUnit,
    onClick: () -> Unit,
    onEditSet: (Long) -> Unit,
    onAddSet: () -> Unit,
    onFinish: () -> Unit,
    onSwap: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (isCurrent) colors.primaryContainer else colors.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    run.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (run.status == ExerciseStatus.Skipped) colors.onSurfaceVariant else Color.Unspecified,
                    modifier = Modifier.weight(1f, fill = false),
                )
                val status = when {
                    run.status == ExerciseStatus.Skipped -> stringResource(R.string.next_skipped)
                    run.pairedWith != null -> stringResource(R.string.overview_paired)
                    isUpNext -> stringResource(R.string.session_up_next)
                    else -> null
                }
                status?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.padding(start = 8.dp),
                    )
                }
            }
            Row(
                Modifier.padding(top = 8.dp).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                val cells = maxOf(run.targetSets, run.logged.size)
                repeat(cells) { index ->
                    val logged = run.logged.getOrNull(index)
                    val plan = run.planned.getOrNull(index) ?: run.planned.lastOrNull()
                    val isNext = isCurrent && index == run.logged.size
                    val text = when {
                        logged != null -> cellText(logged.loadKg, logged.reps.toString(), unit)
                        index == run.logged.size -> run.nextDraft.let {
                            cellText(it.loadKg, if (run.needsReps) repsLabel(run.nextPlan.reps) else it.reps.toString(), unit)
                        }
                        plan != null -> cellText(plan.loadKg, repsLabel(plan.reps), unit)
                        else -> "–"
                    }
                    SetCell(text, done = logged != null, next = isNext, onClick = logged?.let { { onEditSet(it.id) } })
                }
            }
            if (isCurrent) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                ) {
                    RowAction(Icons.Rounded.Add, stringResource(R.string.overview_add_set), stringResource(R.string.next_add_set), onAddSet)
                    if (run.logged.isEmpty()) {
                        RowAction(Icons.Rounded.SkipNext, stringResource(R.string.overview_skip), stringResource(R.string.next_skip_exercise), onFinish)
                    } else {
                        RowAction(Icons.Rounded.Done, stringResource(R.string.overview_finish), stringResource(R.string.next_finish_exercise), onFinish)
                    }
                    RowAction(Icons.Rounded.SwapHoriz, stringResource(R.string.overview_swap), stringResource(R.string.next_swap), onSwap)
                }
            }
        }
    }
}

const val EXTEND_SECONDS = 10 * 60

/** A short label on screen, the full action for screen readers. */
@Composable
private fun RowAction(icon: ImageVector, label: String, description: String, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        shapes = ButtonDefaults.shapes(),
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.semantics { contentDescription = description },
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(start = 6.dp))
    }
}

private fun cellText(loadKg: Double?, reps: String, unit: WeightUnit): String =
    if (loadKg == null) reps else "${formatLoad(loadKg, unit)}×$reps"

@Composable
private fun SetCell(text: String, done: Boolean, next: Boolean, onClick: (() -> Unit)?) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = { onClick?.invoke() },
        enabled = onClick != null,
        shape = RoundedCornerShape(12.dp),
        color = if (done) colors.secondaryContainer else Color.Transparent,
        contentColor = if (done) colors.onSecondaryContainer else colors.onSurfaceVariant,
        border = when {
            next -> BorderStroke(2.dp, colors.primary)
            !done -> BorderStroke(1.dp, colors.outlineVariant)
            else -> null
        },
        modifier = Modifier.height(40.dp).widthIn(min = 76.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            Text(text, style = Numerals.Row, maxLines = 1)
        }
    }
}
