package io.github.matteopollet.stepset.ui.session

import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.AnimatedContent
import io.github.matteopollet.stepset.ui.common.setName
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import java.util.Date
import java.text.SimpleDateFormat
import androidx.compose.ui.platform.LocalConfiguration
import android.text.format.DateFormat
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.domain.ExerciseRun
import io.github.matteopollet.stepset.domain.LoggedSet
import io.github.matteopollet.stepset.domain.SetType
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.WorkoutState
import io.github.matteopollet.stepset.domain.addExercise
import io.github.matteopollet.stepset.domain.addSet
import io.github.matteopollet.stepset.domain.adjustRest
import io.github.matteopollet.stepset.domain.deleteSet
import io.github.matteopollet.stepset.domain.editSet
import io.github.matteopollet.stepset.domain.extendSession
import io.github.matteopollet.stepset.domain.finishExercise
import io.github.matteopollet.stepset.domain.pairExercises
import io.github.matteopollet.stepset.domain.selectExercise
import io.github.matteopollet.stepset.domain.setMachine
import io.github.matteopollet.stepset.domain.skipRest
import io.github.matteopollet.stepset.domain.swapExercise
import io.github.matteopollet.stepset.domain.unpairExercise
import io.github.matteopollet.stepset.domain.updateDraft
import io.github.matteopollet.stepset.session.WorkoutService
import io.github.matteopollet.stepset.ui.common.ExerciseInfoSheet
import io.github.matteopollet.stepset.ui.common.animationsDisabled
import io.github.matteopollet.stepset.ui.common.formatClock
import io.github.matteopollet.stepset.ui.common.loadWithUnit
import io.github.matteopollet.stepset.ui.common.planSummary
import io.github.matteopollet.stepset.ui.common.rememberNow
import io.github.matteopollet.stepset.ui.common.stepsetViewModel
import io.github.matteopollet.stepset.ui.theme.Numerals
import kotlinx.coroutines.launch

private enum class SessionSheet { Overview, Swap, AddExercise, Discard, Info }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SessionScreen(
    onBack: () -> Unit,
    onFinished: (workoutId: Long?) -> Unit,
) {
    val viewModel = stepsetViewModel { SessionViewModel(it.activeWorkout, it.programs, it.workouts, it.settings) }
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val workout = ui.workout
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // While finishing or discarding from here, this screen navigates itself.
    var leaving by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(ui.loaded, workout == null) {
        if (ui.loaded && workout == null && !leaving) onBack()
    }
    LaunchedEffect(workout?.id) {
        if (workout != null) WorkoutService.start(context)
    }
    val view = LocalView.current
    DisposableEffect(ui.settings.keepScreenOn) {
        view.keepScreenOn = ui.settings.keepScreenOn
        onDispose { view.keepScreenOn = false }
    }
    if (workout == null) return

    val state = workout.state
    val unit = ui.settings.unit
    val haptics = LocalHapticFeedback.current
    val snackbar = remember { SnackbarHostState() }
    val setDeleted = stringResource(R.string.logged_set_deleted)
    val resting = state.rest != null
    val now by rememberNow(if (resting) 50 else 1_000)

    var sheet by rememberSaveable { mutableStateOf<SessionSheet?>(null) }
    var numpad by remember { mutableStateOf<NumpadRequest?>(null) }
    var deleteTarget by remember { mutableStateOf<Pair<ExerciseRun, LoggedSet>?>(null) }
    var machineFor by remember { mutableStateOf<Long?>(null) }
    var menuOpen by remember { mutableStateOf(false) }

    var finishSync by remember { mutableStateOf<FinishDeviation?>(null) }
    var saveFree by remember { mutableStateOf(false) }
    val knownExercises by viewModel.knownExercises.collectAsStateWithLifecycle()
    val historyNames by viewModel.historyNames.collectAsStateWithLifecycle()

    fun finish() {
        if (viewModel.isFree && state.loggedSets.isNotEmpty() && !saveFree) {
            saveFree = true
            return
        }
        scope.launch {
            val deviation = viewModel.deviation()
            if (deviation == null) {
                leaving = true
                onFinished(viewModel.finish())
            } else {
                finishSync = deviation
            }
        }
    }

    fun openNumpad(field: NumpadField, target: NumpadTarget = NumpadTarget.Draft, completeOnConfirm: Boolean = false) {
        numpad = when (target) {
            NumpadTarget.Draft -> {
                val run = state.current ?: return
                val previous = run.logged.lastOrNull()
                run.nextDraft.let {
                    NumpadRequest(target, field, it.reps, it.loadKg, previous?.reps, previous?.loadKg, completeOnConfirm)
                }
            }
            is NumpadTarget.Logged -> {
                val set = state.exercise(target.exerciseId)?.logged?.firstOrNull { it.id == target.setId } ?: return
                NumpadRequest(target, field, set.reps, set.loadKg, null, null)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.sessionName, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            formatClock((now - state.startedAtMs) / 1000),
                            style = Numerals.Row,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                actions = {
                    IconButton(onClick = { sheet = SessionSheet.Overview }) {
                        Icon(Icons.Rounded.GridView, contentDescription = stringResource(R.string.session_overview))
                    }
                    Box {
                        IconButton(onClick = { menuOpen = true }) {
                            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.action_more))
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.session_finish)) },
                                leadingIcon = { Icon(Icons.Rounded.Check, null) },
                                onClick = { menuOpen = false; finish() },
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.session_discard)) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                                onClick = { menuOpen = false; sheet = SessionSheet.Discard },
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface),
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val done = state.loggedSets.size
            val total = state.totalPlannedSets.coerceAtLeast(1)
            // The bar fills when a set is logged, so the tap visibly counts toward the session.
            val progress by animateFloatAsState(done.toFloat() / total, tween(400, easing = FastOutSlowInEasing), label = "progress")
            LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())

            val current = state.current
            if (current == null) {
                AllDoneStage(
                    empty = state.exercises.isEmpty(),
                    onAddExercise = { sheet = SessionSheet.AddExercise },
                    modifier = Modifier.weight(1f),
                )
            } else {
                ExerciseHeader(current, unit, onShowInfo = { sheet = SessionSheet.Info }, onMachine = { machineFor = current.id })
                SessionStage(
                    run = current,
                    rest = state.rest,
                    nowMs = now,
                    unit = unit,
                    lastTime = ui.lastTime,
                    animationsOff = animationsDisabled(),
                    onEditLoad = { openNumpad(NumpadField.Load) },
                    onEditReps = { openNumpad(NumpadField.Reps) },
                    onAdjustRest = { delta -> viewModel.update { adjustRest(delta) } },
                    onSkipRest = { viewModel.update { skipRest() } },
                    modifier = Modifier.weight(1f),
                )
            }

            val rest = state.rest
            val restSet = rest?.let { r -> state.exercise(r.exerciseId)?.let { run -> run to run.logged.firstOrNull { it.id == r.setId } } }
            AnimatedVisibility(
                visible = restSet?.second != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                val (run, set) = restSet ?: return@AnimatedVisibility
                if (set == null) return@AnimatedVisibility
                LoggedSetCorrection(
                    run = run,
                    set = set,
                    unit = unit,
                    otherExercise = run.id != state.currentId,
                    onReps = { reps ->
                        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                        viewModel.update { editSet(run.id, set.id, reps = reps) }
                    },
                    onEdit = { openNumpad(NumpadField.Load, NumpadTarget.Logged(run.id, set.id)) },
                    onUndo = { deleteTarget = run to set },
                    onOtherMachine = { machineFor = run.id },
                )
            }

            if (current == null && state.exercises.isEmpty()) {
                // A free session starts here: the one action is naming the first exercise.
                Button(
                    onClick = { sheet = SessionSheet.AddExercise },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().height(96.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.next_add_exercise), style = MaterialTheme.typography.titleLarge)
                }
            } else if (current == null) {
                Button(
                    onClick = ::finish,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().height(96.dp),
                ) {
                    Text(stringResource(R.string.session_finish), style = MaterialTheme.typography.titleLarge)
                }
            } else {
                // During rest the label names the set it will log, so the tap is never ambiguous.
                val setNumber = current.logged.size + 1
                Button(
                    onClick = {
                        when {
                            // An AMRAP set has no count to propose yet: ask for it, then log.
                            current.needsReps -> openNumpad(NumpadField.Reps, completeOnConfirm = true)
                            viewModel.completeSet() -> haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        }
                    },
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth().height(96.dp),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(
                        if (resting) stringResource(R.string.session_set_n_done, setNumber) else stringResource(R.string.session_set_done),
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
        }
    }

    when (sheet) {
        SessionSheet.Overview -> OverviewSheet(
            state = state,
            unit = unit,
            onDismiss = { sheet = null },
            onSelect = { id -> viewModel.update { selectExercise(id) }; sheet = null },
            onEditSet = { exerciseId, setId -> sheet = null; openNumpad(NumpadField.Load, NumpadTarget.Logged(exerciseId, setId)) },
            onAddSet = { id -> viewModel.update { addSet(id).selectExercise(id) }; sheet = null },
            onFinishExercise = { id -> viewModel.update { finishExercise(id) }; sheet = null },
            onSwap = { sheet = SessionSheet.Swap },
            onAddExercise = { sheet = SessionSheet.AddExercise },
            onExtend = { viewModel.update { extendSession(EXTEND_SECONDS) } },
            onPair = { first, second -> viewModel.update { pairExercises(first, second) } },
            onUnpair = { id -> viewModel.update { unpairExercise(id) } },
        )
        SessionSheet.Swap -> state.current?.let { run ->
            SwapExerciseDialog(
                currentName = run.name,
                suggestions = knownExercises,
                onDismiss = { sheet = null },
                onOtherMachine = { machineFor = run.id; sheet = null },
                onConfirm = { name -> viewModel.update { swapExercise(run.id, name) }; sheet = null },
            )
        }
        SessionSheet.AddExercise -> AddExerciseDialog(
            suggestions = knownExercises,
            onDismiss = { sheet = null },
            onConfirm = { name, sets, reps ->
                viewModel.update { addExercise(name, sets, reps, ui.settings.defaultRestSeconds) }
                sheet = null
            },
        )
        SessionSheet.Info -> state.current?.let { run ->
            ExerciseInfoSheet(
                name = run.name,
                instructions = run.instructions,
                notes = run.notes,
                onDismiss = { sheet = null },
            )
        }
        SessionSheet.Discard -> AlertDialog(
            onDismissRequest = { sheet = null },
            title = { Text(stringResource(R.string.session_discard_title)) },
            text = { Text(stringResource(R.string.session_discard_body)) },
            confirmButton = {
                TextButton(onClick = {
                    sheet = null
                    leaving = true
                    scope.launch { viewModel.discard(); onFinished(null) }
                }) {
                    Text(stringResource(R.string.session_discard), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { sheet = null }) { Text(stringResource(R.string.action_cancel)) } },
        )
        null -> Unit
    }

    finishSync?.let { deviation ->
        FinishSyncSheet(
            sessionName = deviation.plan.name,
            diff = deviation.diff,
            onDismiss = { finishSync = null },
            onChoice = { choice ->
                finishSync = null
                leaving = true
                scope.launch { onFinished(viewModel.finish(deviation, choice)) }
            },
        )
    }

    if (saveFree) {
        // Named after its day, so it never reads like the "Free session" action that made it.
        val locale = LocalConfiguration.current.locales[0]
        val day = remember(state.startedAtMs) {
            SimpleDateFormat(DateFormat.getBestDateTimePattern(locale, "dMMMM"), locale).format(Date(state.startedAtMs))
        }
        SaveFreeSessionDialog(
            initialName = stringResource(R.string.free_program_name, day),
            onDismiss = { saveFree = false },
            onSave = { name ->
                leaving = true
                scope.launch { onFinished(viewModel.finishAsProgram(name)) }
            },
            onSkip = { finish() },
        )
    }

    deleteTarget?.let { (run, set) ->
        DeleteSetDialog(run, set, unit, onDismiss = { deleteTarget = null }) {
            viewModel.update { deleteSet(run.id, set.id) }
            deleteTarget = null
            scope.launch { snackbar.showSnackbar(setDeleted) }
        }
    }

    machineFor?.let { id -> state.exercise(id) }?.let { run ->
        MachineDialog(
            exercise = run.name,
            current = run.machine,
            historyNames = historyNames,
            onDismiss = { machineFor = null },
            onConfirm = { machine ->
                viewModel.update { setMachine(run.id, machine, historyNames) }
                machineFor = null
            },
        )
    }

    numpad?.let { request ->
        NumpadSheet(
            request = request,
            unit = unit,
            onDismiss = { numpad = null },
            onConfirm = { reps, load, applyToRemaining ->
                when (val target = request.target) {
                    NumpadTarget.Draft -> {
                        viewModel.update {
                            updateDraft(reps = reps, loadKg = load, clearLoad = load == null, applyLoadToRemaining = applyToRemaining)
                        }
                        if (request.completeOnConfirm && reps > 0 && viewModel.completeSet()) {
                            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        }
                    }
                    is NumpadTarget.Logged -> viewModel.update {
                        editSet(target.exerciseId, target.setId, reps = reps, loadKg = load, clearLoad = load == null)
                    }
                }
                numpad = null
            },
            onDelete = (request.target as? NumpadTarget.Logged)?.let { target ->
                {
                    numpad = null
                    state.exercise(target.exerciseId)?.let { run ->
                        run.logged.firstOrNull { it.id == target.setId }?.let { deleteTarget = run to it }
                    }
                }
            },
        )
    }
}

@Composable
private fun ExerciseHeader(run: ExerciseRun, unit: WeightUnit, onShowInfo: () -> Unit, onMachine: () -> Unit) {
    // Warm-ups are named on the stage; the count is the working sets the plan announces.
    val warmups = run.planned.count { it.type == SetType.Warmup }
    val warmingUp = run.nextPlan.type == SetType.Warmup && run.logged.size < run.planned.size
    val setNumber = run.logged.count { it.type != SetType.Warmup } + 1
    val workingSets = run.targetSets - warmups
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // A short crossfade marks the move to another exercise; the same name never animates.
            AnimatedContent(
                targetState = run.name,
                transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
                label = "exerciseName",
                modifier = Modifier.weight(1f),
            ) { name ->
                Text(name, style = MaterialTheme.typography.headlineMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (run.instructions != null || run.notes != null) {
                IconButton(onClick = onShowInfo) {
                    Icon(Icons.Rounded.Info, contentDescription = stringResource(R.string.exercise_info))
                }
            }
        }
        // The plan line stays on screen through lift and rest, so the jargon explains itself here, on tap.
        val termsPlan = run.planned.firstOrNull { it.type != SetType.Warmup } ?: run.nextPlan
        val hasTerms = termsPlan.rir != null || termsPlan.rpe != null || termsPlan.reps?.let { it.isRange || it.amrap } == true
        var explain by remember { mutableStateOf(false) }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(top = 2.dp)
                .clip(RoundedCornerShape(12.dp))
                .then(if (hasTerms) Modifier.clickable(onClickLabel = stringResource(R.string.terms_title)) { explain = true } else Modifier),
        ) {
            Text(
                when {
                    warmingUp -> stringResource(R.string.set_type_warmup)
                    setNumber <= workingSets -> stringResource(R.string.session_set_of, setNumber, workingSets)
                    else -> stringResource(R.string.session_extra_set, setNumber - workingSets)
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                // The plan's loads are the usual machine's: meaningless on another one.
                "  ·  " + planSummary(if (run.machine == null) run.planned else run.planned.map { it.copy(loadKg = null) }, unit),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (hasTerms) {
                Icon(
                    Icons.AutoMirrored.Outlined.HelpOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 6.dp).size(18.dp),
                )
            }
        }
        if (explain) {
            TermsDialog(run, termsPlan, bodyweight = run.nextDraft.loadKg == null && !run.needsLoad, onDismiss = { explain = false })
        }
        run.machine?.let {
            Text(
                stringResource(R.string.machine_on, it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(8.dp)).clickable(onClick = onMachine),
            )
        }
        run.replacedName?.let {
            Text(
                stringResource(R.string.session_replaces, it),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Log first, correct during rest: the set just logged, with one-tap rep corrections
 * around the target, a full edit and an undo.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun LoggedSetCorrection(
    run: ExerciseRun,
    set: LoggedSet,
    unit: WeightUnit,
    otherExercise: Boolean,
    onReps: (Int) -> Unit,
    onEdit: () -> Unit,
    onUndo: () -> Unit,
    onOtherMachine: () -> Unit,
) {
    val index = run.logged.indexOf(set)
    // A load far off the plan's on the usual machine is most likely another gym's machine.
    val planLoad = run.planned.getOrNull(index)?.loadKg
    val offMachine = run.machine == null && planLoad != null && planLoad > 0 && set.loadKg != null &&
        (set.loadKg / planLoad).let { it >= OFF_MACHINE_RATIO || it <= 1 / OFF_MACHINE_RATIO }
    val plannedTop = run.planned.getOrNull(index)?.reps?.max ?: set.reps
    // Fixed when the set is logged: picking the top chip must not shift every chip under the thumb.
    val top = remember(set.id) { maxOf(plannedTop, set.reps) }
    val options = ((top - 3).coerceAtLeast(1)..top + 1).toList()
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f).padding(start = 4.dp)) {
                Row {
                    Text(
                        listOfNotNull(
                            // The set may belong to the exercise we just left: name it then.
                            run.name.takeIf { otherExercise },
                            if (set.type == SetType.Warmup) {
                                stringResource(R.string.warmup_logged)
                            } else {
                                stringResource(R.string.logged_set, run.logged.filter { it.type != SetType.Warmup }.indexOf(set) + 1)
                            },
                            loadWithUnit(set.loadKg, unit) + " × ",
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    // The corrected count rolls in, so a tap on a chip visibly lands.
                    AnimatedContent(
                        targetState = set.reps,
                        transitionSpec = { rollTransition(if (targetState > initialState) 1 else -1) },
                        label = "loggedReps",
                    ) { reps -> Text(reps.toString(), style = MaterialTheme.typography.titleSmall) }
                }
                if (offMachine) {
                    Text(
                        stringResource(R.string.machine_prompt),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.minimumInteractiveComponentSize().clip(RoundedCornerShape(8.dp)).clickable(onClick = onOtherMachine),
                    )
                } else {
                    Text(
                        stringResource(R.string.logged_reps_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            IconButton(onClick = onEdit) { Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.action_edit) + " · " + setName(run, set)) }
            IconButton(onClick = onUndo) { Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = stringResource(R.string.action_delete_set)) }
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        ) {
            options.forEachIndexed { i, reps ->
                ToggleButton(
                    checked = reps == set.reps,
                    onCheckedChange = { onReps(reps) },
                    shapes = when (i) {
                        0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                        options.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                        else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                    },
                    modifier = Modifier.weight(1f).height(56.dp).semantics { role = Role.RadioButton },
                ) {
                    Text(reps.toString(), style = Numerals.Chip)
                }
            }
        }
    }
}

/** Load ratio to the plan beyond which a logged set is likely on another machine. */
private const val OFF_MACHINE_RATIO = 1.5
