package io.github.matteopollet.stepset.ui.session

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.ui.common.rememberExpandedSheetState
import io.github.matteopollet.stepset.domain.ExerciseRun
import io.github.matteopollet.stepset.domain.ExerciseStatus
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.WorkoutState
import io.github.matteopollet.stepset.ui.common.formatLoad
import io.github.matteopollet.stepset.ui.common.repsLabel
import io.github.matteopollet.stepset.ui.theme.Numerals

/**
 * The whole workout as a fixed grid: one row per exercise, one cell per set. Rows never
 * move; only values and states change in place. Tap a row to jump to that exercise, or a
 * logged set to correct it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OverviewSheet(
    state: WorkoutState,
    unit: WeightUnit,
    onDismiss: () -> Unit,
    onSelect: (Long) -> Unit,
    onEditSet: (exerciseId: Long, setId: Long) -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        LazyColumn(
            Modifier.fillMaxWidth().navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.session_overview),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
            items(state.exercises, key = { it.id }) { run ->
                OverviewRow(
                    run,
                    isCurrent = run.id == state.currentId,
                    unit = unit,
                    onClick = { onSelect(run.id) },
                    onEditSet = { setId -> onEditSet(run.id, setId) },
                )
            }
        }
    }
}

@Composable
private fun OverviewRow(run: ExerciseRun, isCurrent: Boolean, unit: WeightUnit, onClick: () -> Unit, onEditSet: (Long) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (isCurrent) colors.primaryContainer else colors.surfaceContainerHigh,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                run.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (run.status == ExerciseStatus.Skipped) colors.onSurfaceVariant else Color.Unspecified,
            )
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
        }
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
