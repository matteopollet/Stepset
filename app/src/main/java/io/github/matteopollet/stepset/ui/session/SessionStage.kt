package io.github.matteopollet.stepset.ui.session

import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import io.github.matteopollet.stepset.domain.SetPlan
import androidx.compose.material3.AlertDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.data.LastPerformance
import io.github.matteopollet.stepset.domain.ExerciseRun
import io.github.matteopollet.stepset.domain.PastSet
import io.github.matteopollet.stepset.domain.Progression
import io.github.matteopollet.stepset.domain.Rest
import io.github.matteopollet.stepset.domain.RestPhase
import io.github.matteopollet.stepset.domain.SetType
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.exerciseKey
import io.github.matteopollet.stepset.domain.suggestNext
import io.github.matteopollet.stepset.ui.common.MorphShape
import io.github.matteopollet.stepset.ui.common.formatClock
import io.github.matteopollet.stepset.ui.common.formatLoad
import io.github.matteopollet.stepset.ui.common.loadWithUnit
import io.github.matteopollet.stepset.ui.common.repsLabel
import io.github.matteopollet.stepset.ui.common.setLabel
import io.github.matteopollet.stepset.ui.common.setTypeLabel
import io.github.matteopollet.stepset.ui.common.unitLabel
import io.github.matteopollet.stepset.ui.theme.Numerals
import io.github.matteopollet.stepset.ui.theme.numeralFamily
import kotlin.math.roundToInt

/** The stage: the current target while lifting, the rest instrument while resting. */
@Composable
fun SessionStage(
    run: ExerciseRun,
    rest: Rest?,
    nowMs: Long,
    unit: WeightUnit,
    lastTime: LastPerformance?,
    animationsOff: Boolean,
    onEditLoad: () -> Unit,
    onEditReps: () -> Unit,
    onAdjustRest: (Int) -> Unit,
    onSkipRest: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resting = rest != null
    val container by animateColorAsState(
        if (resting) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.primaryContainer,
        label = "stage",
    )
    val content = if (resting) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimaryContainer
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(40.dp),
        color = container,
        contentColor = content,
    ) {
        AnimatedContent(
            targetState = resting,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(150)) },
            label = "stageContent",
        ) { isResting ->
            if (isResting && rest != null) {
                RestInstrument(run, rest, nowMs, unit, animationsOff, onEditLoad, onAdjustRest, onSkipRest)
            } else {
                TargetView(run, unit, lastTime, onEditLoad, onEditReps)
            }
        }
    }
}

@Composable
private fun TargetView(
    run: ExerciseRun,
    unit: WeightUnit,
    lastTime: LastPerformance?,
    onEditLoad: () -> Unit,
    onEditReps: () -> Unit,
) {
    val draft = run.nextDraft
    val plan = run.nextPlan
    // lastTime loads async and may still describe the previous exercise — guard on the key.
    val last = lastTime?.takeIf { it.exerciseKey == exerciseKey(run.historyName) }
    // The suggestion targets the first working set only: once sets are logged it would
    // contradict the draft, which repeats what was just lifted.
    val suggestion = if (plan.type == SetType.Normal && last != null &&
        run.logged.none { it.type != SetType.Warmup }
    ) {
        last.sets.filter { it.type != SetType.Warmup.name }
            .map { PastSet(it.reps, it.loadKg) }
            .let { suggestNext(plan.reps, it, unit, run.loadStepKg, run.repCap, last.carriedGain) }
    } else {
        null
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        // The header already says "Warm-up"; other set types are named here.
        setTypeLabel(draft.type)?.takeIf { draft.type != SetType.Warmup }?.let {
            Text(it, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TappableValue(
                onClick = onEditLoad,
                description = stringResource(R.string.session_edit_target),
                modifier = Modifier.weight(1.35f),
            ) {
                if (draft.loadKg == null) {
                    val label = if (run.needsLoad) R.string.session_load_unknown else R.string.bodyweight_short
                    StageNumber(stringResource(label), value = null, Modifier.weight(1f, fill = false))
                } else {
                    StageNumber(formatLoad(draft.loadKg, unit), value = draft.loadKg, Modifier.weight(1f, fill = false))
                    Text(
                        unitLabel(unit),
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(start = 4.dp, top = 36.dp),
                    )
                }
            }
            Text("×", style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(horizontal = 6.dp))
            TappableValue(
                onClick = onEditReps,
                description = stringResource(R.string.session_edit_target),
                modifier = Modifier.weight(1f),
            ) {
                StageNumber(
                    if (run.needsReps) stringResource(R.string.amrap) else draft.reps.toString(),
                    value = draft.reps.toDouble().takeUnless { run.needsReps },
                )
            }
        }
        val caption = buildList {
            plan.reps?.takeIf { it.isRange || it.amrap }?.let { add("${repsLabel(it)} ${stringResource(R.string.reps_short)}") }
            plan.rir?.let { add(stringResource(R.string.rir_value, it)) }
            plan.rpe?.let { add(stringResource(R.string.rpe_value, it.toString())) }
        }
        if (caption.isNotEmpty()) {
            Text(
                caption.joinToString(" · "),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        // Whenever the draft is the suggestion, say where it comes from: a push, an easing
        // off, or the same target again. A user override names the target instead.
        val push = suggestion?.takeIf { it.reps == draft.reps && it.loadKg == draft.loadKg }
            ?.let { progressionLabel(it, last!!.sets.first { s -> s.type != SetType.Warmup.name }.let { s -> PastSet(s.reps, s.loadKg) }, unit) }
        if (push != null) {
            Text(
                push,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
        } else if (suggestion != null && (suggestion.reps != draft.reps || suggestion.loadKg != draft.loadKg)) {
            val label = suggestion.loadKg?.let { "${loadWithUnit(it, unit)} × ${suggestion.reps}" }
                ?: "${suggestion.reps} ${stringResource(R.string.reps_short)}"
            Text(
                stringResource(R.string.session_target, label),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            text = last?.let { last ->
                stringResource(R.string.session_last_time, last.sets.joinToString(" · ") { setLabel(it.reps, it.loadKg, unit) })
            } ?: stringResource(R.string.session_first_time),
            style = MaterialTheme.typography.bodyLarge,
            color = LocalContentColor.current.copy(alpha = 0.78f),
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Where the suggestion comes from, against the last first working set: "Progression ·
 * +2,5 kg" or "+1 rep", "Allège · −2,5 kg", or the same target as last time.
 */
@Composable
private fun progressionLabel(next: Progression, last: PastSet, unit: WeightUnit): String {
    val loadDelta = (next.loadKg ?: 0.0) - (last.loadKg ?: 0.0)
    val repsDelta = next.reps - last.reps
    return when {
        // Say where a jump bigger than the usual step comes from.
        next.carriedGain > 0 -> stringResource(
            R.string.session_carried,
            "+" + loadWithUnit(loadDelta, unit),
            (next.carriedGain * 100).roundToInt().coerceAtLeast(1),
        )
        loadDelta > 0.01 -> stringResource(R.string.session_progression, "+" + loadWithUnit(loadDelta, unit))
        loadDelta < -0.01 -> stringResource(R.string.session_deload, "−" + loadWithUnit(-loadDelta, unit))
        repsDelta > 0 -> stringResource(R.string.session_progression, pluralStringResource(R.plurals.stats_reps_up, repsDelta, repsDelta))
        else -> stringResource(R.string.session_repeat)
    }
}

/** Plain-language meaning of every term shown for this exercise's sets. */
@Composable
fun TermsDialog(run: ExerciseRun, plan: SetPlan, bodyweight: Boolean, onDismiss: () -> Unit) {
    val lines = buildList {
        plan.reps?.let { reps ->
            when {
                reps.amrap -> add(stringResource(R.string.term_amrap))
                reps.isRange -> add(stringResource(R.string.term_range, repsLabel(reps), reps.min, run.repCap ?: reps.max))
            }
        }
        plan.rir?.let { add(stringResource(R.string.term_rir, it)) }
        plan.rpe?.let { add(stringResource(R.string.term_rpe, it.toString())) }
        if (bodyweight) add(stringResource(R.string.term_bodyweight))
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.terms_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                lines.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) } },
    )
}

/**
 * A stage numeral that shrinks to fit its box instead of wrapping (e.g. "102.5"). A new
 * value rolls in like a clock digit, up when it grows and down when it shrinks, so a
 * change made by a correction or a progression is seen, and its direction with it.
 */
@Composable
private fun StageNumber(text: String, value: Double?, modifier: Modifier = Modifier) {
    AnimatedContent(
        targetState = text to value,
        transitionSpec = {
            val (_, from) = initialState
            val (_, to) = targetState
            if (from == null || to == null || from == to) {
                fadeIn(tween(ROLL_IN_MS)) togetherWith fadeOut(tween(ROLL_OUT_MS))
            } else {
                rollTransition(if (to > from) 1 else -1)
            }
        },
        contentAlignment = Alignment.Center,
        label = "stageNumber",
        modifier = modifier,
    ) { (shown, _) ->
        Text(
            shown,
            style = Numerals.Stage,
            maxLines = 1,
            softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 36.sp, maxFontSize = Numerals.Stage.fontSize),
        )
    }
}

/** A clock-digit roll: up when [sign] is positive, down when negative. */
internal fun rollTransition(sign: Int): ContentTransform =
    (slideInVertically(tween(ROLL_IN_MS, easing = LinearOutSlowInEasing)) { sign * it / 2 } + fadeIn(tween(ROLL_IN_MS))) togetherWith
        (slideOutVertically(tween(ROLL_OUT_MS, easing = FastOutLinearInEasing)) { -sign * it / 2 } + fadeOut(tween(ROLL_OUT_MS)))

private const val ROLL_IN_MS = 220
private const val ROLL_OUT_MS = 150

@Composable
private fun TappableValue(
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = LocalContentColor.current.copy(alpha = 0.08f),
        contentColor = LocalContentColor.current,
        modifier = modifier.semantics { contentDescription = description },
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            content = content,
        )
    }
}

/**
 * The rest instrument. Three states, each with its own shape and color: resting (calm
 * circle), almost done (cookie), overtime (burst). The numerals thin continuously as
 * rest elapses, so progress reads from a bench without reading the number.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun RestInstrument(
    run: ExerciseRun,
    rest: Rest,
    nowMs: Long,
    unit: WeightUnit,
    animationsOff: Boolean,
    onEditNext: () -> Unit,
    onAdjustRest: (Int) -> Unit,
    onSkipRest: () -> Unit,
) {
    val phase = rest.phase(nowMs)
    val remainingMs = rest.endsAtMs - nowMs
    val totalMs = (rest.durationSeconds * 1000L).coerceAtLeast(1)
    val elapsedFraction = (1f - remainingMs.toFloat() / totalMs).coerceIn(0f, 1f)
    val weight = if (phase == RestPhase.Overtime) 800 else (760 - 520 * elapsedFraction).roundToInt()

    val colors = MaterialTheme.colorScheme
    val (blobColor, onBlob) = when (phase) {
        RestPhase.Resting -> colors.primaryContainer to colors.onPrimaryContainer
        RestPhase.AlmostDone -> colors.tertiaryContainer to colors.onTertiaryContainer
        RestPhase.Overtime -> colors.primary to colors.onPrimary
    }
    val animatedBlob by animateColorAsState(blobColor, tween(400), label = "blob")
    val animatedOnBlob by animateColorAsState(onBlob, tween(400), label = "onBlob")

    val shape = phaseShape(phase)
    var from by remember { mutableStateOf(shape) }
    var to by remember { mutableStateOf(shape) }
    val morphProgress = remember { Animatable(1f) }
    LaunchedEffect(shape) {
        if (shape != to) {
            from = to
            to = shape
            morphProgress.snapTo(0f)
            if (animationsOff) morphProgress.snapTo(1f) else morphProgress.animateTo(1f, tween(600))
        }
    }
    val morph = remember(from, to) { Morph(from, to) }
    val rotation = if (animationsOff) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "spin")
        val angle by transition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(if (phase == RestPhase.Overtime) 6_000 else 24_000, easing = LinearEasing), RepeatMode.Restart),
            label = "angle",
        )
        angle
    }

    val phaseLabel = stringResource(
        when (phase) {
            RestPhase.Resting -> R.string.rest_resting
            RestPhase.AlmostDone -> R.string.rest_almost
            RestPhase.Overtime -> R.string.rest_over
        },
    )
    val clock = (if (remainingMs > 0) "" else "+") + formatClock((kotlin.math.abs(remainingMs) + 999) / 1000)

    Column(
        modifier = Modifier.fillMaxSize().padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            val side = minOf(maxWidth - 32.dp, maxHeight)
            Box(
                modifier = Modifier
                    .size(side)
                    .background(animatedBlob, MorphShape(morph, morphProgress.value, rotation)),
            )
            CompositionLocalProvider(LocalContentColor provides animatedOnBlob) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    // 0.62 keeps the numerals inside the inner radius of the burst's valleys.
                    modifier = Modifier
                        .width(side * 0.62f)
                        .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                ) {
                    Text(
                        phaseLabel,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(minFontSize = 11.sp, maxFontSize = MaterialTheme.typography.titleMedium.fontSize),
                    )
                    Text(
                        clock,
                        style = Numerals.Timer.copy(fontFamily = numeralFamily(weight), textAlign = TextAlign.Center),
                        maxLines = 1,
                        softWrap = false,
                        autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = Numerals.Timer.fontSize),
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 12.dp)) {
            FilledTonalButton(onClick = { onAdjustRest(-15) }) { Text(stringResource(R.string.rest_minus)) }
            FilledTonalButton(onClick = { onAdjustRest(30) }) { Text(stringResource(R.string.rest_plus)) }
            FilledTonalButton(onClick = onSkipRest) { Text(stringResource(R.string.rest_skip)) }
        }
        val draft = run.nextDraft
        TextButton(onClick = onEditNext, modifier = Modifier.padding(top = 4.dp)) {
            val load = when {
                draft.loadKg != null -> loadWithUnit(draft.loadKg, unit) + " × "
                run.needsLoad -> stringResource(R.string.session_load_unknown) + " × "
                else -> ""
            }
            val reps = if (run.needsReps) stringResource(R.string.amrap) else draft.reps.toString()
            // The header already names the exercise; repeat it only when rest ends on another one.
            val label = if (rest.exerciseId == run.id) "$load$reps" else "${run.name} · $load$reps"
            Text(
                stringResource(R.string.session_next_label, label),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.session_edit_target), modifier = Modifier.size(18.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun phaseShape(phase: RestPhase): RoundedPolygon = when (phase) {
    RestPhase.Resting -> MaterialShapes.Circle
    RestPhase.AlmostDone -> MaterialShapes.Cookie9Sided
    RestPhase.Overtime -> MaterialShapes.SoftBurst
}

/**
 * Shown in place of the stage when there is no exercise to lift: a free session that has
 * not started yet (primary: ready to act), or every exercise done (tertiary: a phase ends).
 */
@Composable
fun AllDoneStage(empty: Boolean, onAddExercise: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(40.dp),
        color = if (empty) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(if (empty) R.string.empty_session_title else R.string.session_all_done_title),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            Text(
                stringResource(if (empty) R.string.empty_session_body else R.string.session_all_done_body),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
            if (!empty) {
                // Tertiary on its own container, so the action belongs to the "phase ends" stage.
                FilledTonalButton(
                    onClick = onAddExercise,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.tertiary,
                        contentColor = MaterialTheme.colorScheme.onTertiary,
                    ),
                    modifier = Modifier.padding(top = 24.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(R.string.next_add_exercise))
                }
            }
        }
    }
}
