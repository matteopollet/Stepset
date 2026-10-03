package io.github.matteopollet.stepset.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
fun ExerciseProgressSheet(name: String, points: List<ExerciseBest>, unit: WeightUnit, onDismiss: () -> Unit) {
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
