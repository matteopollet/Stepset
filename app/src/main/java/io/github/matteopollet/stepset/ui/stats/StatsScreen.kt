package io.github.matteopollet.stepset.ui.stats

import io.github.matteopollet.stepset.ui.common.scrub
import java.time.format.DateTimeFormatter
import java.time.LocalDate
import java.time.DayOfWeek
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import android.text.format.DateFormat
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.TrendingDown
import androidx.compose.material.icons.automirrored.rounded.TrendingFlat
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.domain.ExerciseTrend
import io.github.matteopollet.stepset.domain.Rhythm
import io.github.matteopollet.stepset.domain.Trend
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.ui.common.EmptyState
import io.github.matteopollet.stepset.ui.common.ExerciseProgressSheet
import io.github.matteopollet.stepset.ui.common.StepsetScaffold
import io.github.matteopollet.stepset.ui.common.formatLoad
import io.github.matteopollet.stepset.ui.common.loadWithUnit
import io.github.matteopollet.stepset.ui.common.unitLabel
import io.github.matteopollet.stepset.ui.common.stepsetViewModel
import io.github.matteopollet.stepset.ui.theme.Numerals
import java.text.DecimalFormat
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun StatsScreen() {
    val viewModel = stepsetViewModel { StatsViewModel(it.workouts, it.settings) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    var progressFor by remember { mutableStateOf<String?>(null) }

    StepsetScaffold(title = stringResource(R.string.nav_stats)) { padding ->
        val stats = state ?: return@StepsetScaffold
        if (!stats.hasData) {
            EmptyState(
                icon = Icons.Rounded.QueryStats,
                title = stringResource(R.string.stats_empty_title),
                body = stringResource(R.string.stats_empty_body),
                modifier = Modifier.padding(padding),
            )
            return@StepsetScaffold
        }
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { RhythmInstrument(stats.rhythm) }
            if (stats.movers.isNotEmpty()) {
                item { LiftsInstrument(stats.movers, unit) { progressFor = it } }
            }
            if (stats.watch.isNotEmpty()) {
                item { WatchInstrument(stats.watch, unit) { progressFor = it } }
            }
        }
    }

    progressFor?.let { name ->
        val flow = remember(name) { viewModel.progress(name) }
        val points by flow.collectAsStateWithLifecycle(emptyList())
        ExerciseProgressSheet(
            name, points, unit,
            onDismiss = { progressFor = null },
            onResetBefore = { viewModel.resetExercise(name, it) },
        )
    }
}

/** A 40dp-corner tonal block answering one question — the stats screen's stage. */
@Composable
private fun Instrument(
    title: String,
    container: Color,
    titleColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(shape = RoundedCornerShape(40.dp), color = container, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 20.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor)
            content()
        }
    }
}

/** Weeks fill up or they don't: a 12-week strip, days since the last session, and the
 * verdict against the user's own cadence. Tertiary when the pace has slipped. */
@Composable
private fun RhythmInstrument(rhythm: Rhythm) {
    val colors = MaterialTheme.colorScheme
    val alert = rhythm.offCadence
    val container = if (alert) colors.tertiaryContainer else colors.primaryContainer
    val onContainer = if (alert) colors.onTertiaryContainer else colors.onPrimaryContainer
    val accent = if (alert) colors.tertiary else colors.primary

    Surface(shape = RoundedCornerShape(40.dp), color = container, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.stats_rhythm), style = MaterialTheme.typography.titleMedium, color = onContainer)
                Spacer(Modifier.weight(1f))
                // No verdict before the cadence is known: "on pace" after a 3-week gap would lie.
                if (rhythm.cadenceKnown) {
                    Text(
                        stringResource(if (alert) R.string.stats_off_pace else R.string.stats_on_pace),
                        style = MaterialTheme.typography.titleSmall,
                        color = onContainer.copy(alpha = 0.78f),
                    )
                }
            }
            WeekStrip(
                weeks = rhythm.weeks,
                accent = accent,
                empty = onContainer.copy(alpha = 0.16f),
                onContainer = onContainer,
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
            )
            Row(Modifier.padding(top = 14.dp), verticalAlignment = Alignment.Bottom) {
                Column {
                    Text(
                        if (rhythm.daysSinceLast == 0L) {
                            stringResource(R.string.stats_today)
                        } else {
                            pluralStringResource(R.plurals.days_count, rhythm.daysSinceLast.toInt(), rhythm.daysSinceLast)
                        },
                        style = MaterialTheme.typography.headlineMedium,
                        color = onContainer,
                    )
                    Text(
                        stringResource(
                            if (rhythm.daysSinceLast == 0L) R.string.stats_last_session else R.string.stats_since_last,
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = onContainer.copy(alpha = 0.78f),
                    )
                    if (alert && rhythm.typicalGapDays > 0) {
                        Text(
                            stringResource(R.string.stats_usual_gap, rhythm.typicalGapDays.roundToInt().coerceAtLeast(1)),
                            style = MaterialTheme.typography.bodySmall,
                            color = onContainer.copy(alpha = 0.78f),
                            modifier = Modifier.padding(top = 2.dp),
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        DecimalFormat("0.#").format(rhythm.sessionsPerWeek),
                        style = Numerals.Chip,
                        color = onContainer,
                    )
                    Text(
                        stringResource(R.string.stats_per_week),
                        style = MaterialTheme.typography.bodySmall,
                        color = onContainer.copy(alpha = 0.78f),
                    )
                }
            }
        }
    }
}

/**
 * Sessions per week over the last weeks, one capsule each: height follows the count, empty
 * weeks stay stubs. Tap or slide to read a week; the current one is read by default, so the
 * strip always says what it shows. Axis ends name the window.
 */
@Composable
private fun WeekStrip(weeks: List<Int>, accent: Color, empty: Color, onContainer: Color, modifier: Modifier = Modifier) {
    val locale = LocalConfiguration.current.locales[0]
    val dayFormat = remember(locale) { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMM"), locale) }
    val thisWeek = remember { LocalDate.now().with(DayOfWeek.MONDAY) }
    val labels = weeks.indices.map { i ->
        if (i == weeks.lastIndex) {
            stringResource(R.string.stats_this_week)
        } else {
            stringResource(R.string.stats_week_of, dayFormat.format(thisWeek.minusWeeks((weeks.lastIndex - i).toLong())))
        }
    }
    var selected by rememberSaveable(weeks.size) { mutableIntStateOf(weeks.lastIndex) }
    val haptics = LocalHapticFeedback.current
    val max = weeks.maxOrNull()?.coerceAtLeast(1) ?: 1
    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(labels.getOrElse(selected) { "" }, style = MaterialTheme.typography.titleSmall, color = onContainer)
            Spacer(Modifier.weight(1f))
            val count = weeks.getOrElse(selected) { 0 }
            Text(pluralStringResource(R.plurals.sessions_count, count, count), style = Numerals.Row, color = onContainer)
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.Bottom,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .height(56.dp)
                .scrub(weeks.size) { index ->
                    if (index != selected) {
                        selected = index
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                    }
                },
        ) {
            weeks.forEachIndexed { index, sessions ->
                val isSelected = index == selected
                // The read week stands out; the others step back without disappearing.
                val color by animateColorAsState(
                    when {
                        isSelected -> accent
                        sessions == 0 -> empty
                        else -> accent.copy(alpha = 0.45f)
                    },
                    tween(150),
                    label = "week",
                )
                val description = labels[index] + " · " + pluralStringResource(R.plurals.sessions_count, sessions, sessions)
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(if (sessions == 0) 0.12f else 0.3f + 0.7f * sessions / max)
                        .background(color, RoundedCornerShape(50))
                        .semantics {
                            contentDescription = description
                            this.selected = isSelected
                            onClick { selected = index; true }
                        },
                )
            }
        }
        Row(Modifier.padding(top = 6.dp)) {
            Text(
                pluralStringResource(R.plurals.stats_weeks_ago, weeks.lastIndex, weeks.lastIndex),
                style = MaterialTheme.typography.bodySmall,
                color = onContainer.copy(alpha = 0.78f),
            )
            Spacer(Modifier.weight(1f))
            // Named above already when the current week is the one being read.
            if (selected != weeks.lastIndex) {
                Text(stringResource(R.string.stats_this_week), style = MaterialTheme.typography.bodySmall, color = onContainer.copy(alpha = 0.78f))
            }
        }
    }
}

/** Exercises on the move: trend, last best, and how much the recent window gained. */
@Composable
private fun LiftsInstrument(movers: List<ExerciseTrend>, unit: WeightUnit, onOpen: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Instrument(title = stringResource(R.string.stats_lifts), container = colors.surfaceContainer, titleColor = colors.primary) {
        movers.forEach { trend ->
            val rising = trend.trend == Trend.Rising
            ExerciseRow(
                trend = trend,
                unit = unit,
                icon = if (rising) Icons.AutoMirrored.Rounded.TrendingUp else null,
                iconTint = colors.primary,
                sparkTint = colors.primary,
                qualifier = if (rising) {
                    when {
                        trend.deltaLoadKg != 0.0 -> stringResource(
                            R.string.stats_load_up,
                            formatLoad(abs(trend.deltaLoadKg), unit),
                            unitLabel(unit),
                        )
                        else -> pluralStringResource(R.plurals.stats_reps_up, trend.deltaReps, trend.deltaReps)
                    }
                } else {
                    stringResource(R.string.stats_trend_new)
                },
                qualifierColor = if (rising) colors.primary else colors.onSurfaceVariant,
                onClick = { onOpen(trend.name) },
            )
        }
    }
}

/** Exercises that went flat or backwards, each named with the reason. */
@Composable
private fun WatchInstrument(watch: List<ExerciseTrend>, unit: WeightUnit, onOpen: (String) -> Unit) {
    val colors = MaterialTheme.colorScheme
    Instrument(title = stringResource(R.string.stats_watch), container = colors.surfaceContainer, titleColor = colors.primary) {
        watch.forEach { trend ->
            val slipping = trend.trend == Trend.Slipping
            ExerciseRow(
                trend = trend,
                unit = unit,
                icon = if (slipping) Icons.AutoMirrored.Rounded.TrendingDown else Icons.AutoMirrored.Rounded.TrendingFlat,
                iconTint = if (slipping) colors.tertiary else colors.onSurfaceVariant,
                sparkTint = colors.onSurfaceVariant,
                qualifier = if (slipping) {
                    when {
                        trend.behindLoadKg < 0 -> stringResource(
                            R.string.stats_load_down,
                            formatLoad(abs(trend.behindLoadKg), unit),
                            unitLabel(unit),
                        )
                        trend.behindReps < 0 -> pluralStringResource(
                            R.plurals.stats_reps_down,
                            abs(trend.behindReps),
                            abs(trend.behindReps),
                        )
                        else -> stringResource(R.string.stats_back_at_best)
                    }
                } else {
                    pluralStringResource(R.plurals.stats_no_best_sessions, trend.sessionsSinceBest, trend.sessionsSinceBest)
                },
                qualifierColor = colors.onSurfaceVariant,
                onClick = { onOpen(trend.name) },
            )
        }
    }
}

@Composable
private fun ExerciseRow(
    trend: ExerciseTrend,
    unit: WeightUnit,
    icon: ImageVector?,
    iconTint: Color,
    sparkTint: Color,
    qualifier: String,
    qualifierColor: Color,
    onClick: () -> Unit,
) {
    val last = trend.lastBest
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(trend.name, style = MaterialTheme.typography.titleMedium)
            if (last != null) {
                Text(
                    buildAnnotatedString {
                        withStyle(Numerals.Row.toSpanStyle().copy(color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                            append(
                                if (last.loadKg == null) {
                                    "${last.reps} ${stringResource(R.string.reps_short)}"
                                } else {
                                    "${loadWithUnit(last.loadKg, unit)} × ${last.reps}"
                                },
                            )
                        }
                        withStyle(SpanStyle(color = qualifierColor)) {
                            append("  ·  $qualifier")
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
        val scores = trend.points.takeLast(8).map { it.chartScore }
        if (scores.size >= 2) {
            Sparkline(scores, sparkTint, Modifier.size(56.dp, 28.dp))
        }
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.padding(start = 8.dp).size(20.dp))
        }
    }
}

/** A pocket version of the progress chart: the recent best-set scores as a bare line. */
@Composable
private fun Sparkline(values: List<Double>, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val min = values.min()
        val max = values.max()
        val range = (max - min).takeIf { it > 0 } ?: 1.0
        val pad = 3.dp.toPx()
        fun point(i: Int) = Offset(
            x = size.width * i / (values.size - 1),
            y = (size.height * (1 - (values[i] - min) / range)).toFloat().coerceIn(pad, size.height - pad),
        )
        for (i in 1 until values.size) {
            drawLine(color, point(i - 1), point(i), 2.5.dp.toPx(), StrokeCap.Round)
        }
        drawCircle(color, 3.dp.toPx(), point(values.size - 1))
    }
}
