package io.github.matteopollet.stepset.ui.importer

import android.content.ClipData
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileOpen
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.data.StoredProgram
import io.github.matteopollet.stepset.domain.ExercisePlan
import io.github.matteopollet.stepset.domain.RepTarget
import io.github.matteopollet.stepset.domain.SetPlan
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.domain.WorkoutState
import io.github.matteopollet.stepset.format.DecodeError
import io.github.matteopollet.stepset.format.ExamplePrograms
import io.github.matteopollet.stepset.ui.common.CreateRow
import io.github.matteopollet.stepset.ui.common.StepsetScaffold
import io.github.matteopollet.stepset.ui.common.alternationNote
import io.github.matteopollet.stepset.ui.common.planSummary
import io.github.matteopollet.stepset.ui.common.stepsetViewModel
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@Composable
fun ImportScreen(initialText: String?, editProgramId: Long?, onBack: () -> Unit, onSaved: (Long) -> Unit) {
    val viewModel = stepsetViewModel { ImportViewModel(initialText, editProgramId, it.programs, it.workouts, it.settings) }
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()

    val review = ui.review
    val history = ui.history
    when {
        history != null -> {
            BackHandler(onBack = viewModel::backToText)
            HistoryStep(history, viewModel, onBack = viewModel::backToText, onDone = onBack)
        }
        review != null -> {
            val dismiss = if (ui.editingId != null) onBack else viewModel::backToText
            BackHandler(onBack = dismiss)
            ReviewStep(review, unit, viewModel, editing = ui.editingId != null, creating = ui.creating, onBack = dismiss, onSaved = onSaved)
        }
        ui.editingId != null -> StepsetScaffold(
            title = stringResource(R.string.edit_program_title),
            onBack = onBack,
        ) { }
        else -> PasteStep(ui, viewModel, onBack)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun PasteStep(ui: ImportUi, viewModel: ImportViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val prompt = stringResource(R.string.ai_prompt_text, remember { ExamplePrograms.promptExample() })
    val promptCopied = stringResource(R.string.import_prompt_copied)

    val openFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
        }.getOrNull()
        if (text == null) viewModel.fileFailed() else {
            viewModel.setText(text)
            viewModel.read()
        }
    }

    StepsetScaffold(
        title = stringResource(R.string.import_title),
        onBack = onBack,
        snackbarHostState = snackbar,
        bottomBar = {
            Button(
                onClick = viewModel::read,
                enabled = ui.text.isNotBlank(),
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(16.dp).height(64.dp),
            ) { Text(stringResource(R.string.import_read), style = MaterialTheme.typography.titleMedium) }
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Surface(shape = RoundedCornerShape(28.dp), color = MaterialTheme.colorScheme.secondaryContainer) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row {
                        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.padding(end = 12.dp))
                        Text(stringResource(R.string.import_ai_title), style = MaterialTheme.typography.titleMedium)
                    }
                    Text(stringResource(R.string.import_ai_body), style = MaterialTheme.typography.bodyMedium)
                    Button(
                        onClick = {
                            scope.launch {
                                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Stepset prompt", prompt)))
                                snackbar.showSnackbar(promptCopied)
                            }
                        },
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.padding(top = 4.dp),
                    ) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text(stringResource(R.string.import_copy_prompt))
                    }
                }
            }

            OutlinedTextField(
                value = ui.text,
                onValueChange = viewModel::setText,
                placeholder = { Text(stringResource(R.string.import_paste_hint)) },
                isError = ui.error != null || ui.fileError,
                supportingText = errorText(ui)?.let { { Text(it) } },
                textStyle = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.fillMaxWidth().heightIn(min = 220.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = {
                    scope.launch {
                        clipboard.getClipEntry()?.clipData?.let { clip ->
                            val text = (0 until clip.itemCount).joinToString("\n") { clip.getItemAt(it).coerceToText(context) }
                            // Like a shared or opened file: pasting goes straight to the review.
                            viewModel.setText(text)
                            viewModel.read()
                        }
                    }
                }) {
                    Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text(stringResource(R.string.import_paste))
                }
                OutlinedButton(onClick = { openFile.launch(arrayOf("application/json", "text/*")) }) {
                    Icon(Icons.Rounded.FileOpen, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                    Text(stringResource(R.string.import_open_file))
                }
            }
            val programName = stringResource(R.string.new_program_name)
            val sessionName = stringResource(R.string.new_session_name, "A")
            CreateRow(
                Icons.Rounded.Edit,
                stringResource(R.string.create_by_hand),
                body = stringResource(R.string.create_by_hand_body),
                onClick = { viewModel.startBlank(programName, sessionName) },
            )
        }
    }
}

@Composable
private fun errorText(ui: ImportUi): String? = when {
    ui.fileError -> stringResource(R.string.import_error_file)
    else -> when (val error = ui.error) {
        null -> null
        DecodeError.NotJson -> stringResource(R.string.import_error_not_json)
        DecodeError.Empty -> stringResource(R.string.import_error_empty)
        is DecodeError.Invalid -> stringResource(R.string.import_error_invalid, error.detail)
        is DecodeError.UnsupportedVersion -> stringResource(R.string.import_error_version, error.version)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun ReviewStep(
    program: io.github.matteopollet.stepset.domain.Program,
    unit: WeightUnit,
    viewModel: ImportViewModel,
    editing: Boolean,
    creating: Boolean,
    onBack: () -> Unit,
    onSaved: (Long) -> Unit,
) {
    var editingExercise by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var addingTo by remember { mutableIntStateOf(-1) }
    val knownExercises by viewModel.knownExercises.collectAsStateWithLifecycle()
    var conflict by remember { mutableStateOf<StoredProgram?>(null) }
    val scope = rememberCoroutineScope()
    StepsetScaffold(
        title = stringResource(
            when {
                editing -> R.string.edit_program_title
                creating -> R.string.new_program_title
                else -> R.string.review_title
            },
        ),
        onBack = onBack,
        bottomBar = {
            Button(
                onClick = {
                    scope.launch {
                        val existing = if (editing) null else viewModel.nameConflict()
                        if (existing != null) conflict = existing else viewModel.save(onSaved = onSaved)
                    }
                },
                enabled = program.sessions.any { it.exercises.isNotEmpty() },
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(64.dp),
            ) { Text(stringResource(R.string.review_save), style = MaterialTheme.typography.titleMedium) }
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item {
                Text(
                    stringResource(if (creating) R.string.create_body else R.string.review_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 16.dp),
                )
            }
            item {
                OutlinedTextField(
                    value = program.name,
                    onValueChange = viewModel::renameProgram,
                    label = { Text(stringResource(R.string.program_name)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                )
            }
            program.sessions.forEachIndexed { sessionIndex, session ->
                item(key = "session-$sessionIndex") {
                    OutlinedTextField(
                        value = session.name,
                        onValueChange = { viewModel.renameSession(sessionIndex, it) },
                        label = { Text(stringResource(R.string.session_name)) },
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 8.dp),
                    )
                }
                itemsIndexed(session.exercises, key = { i, _ -> "ex-$sessionIndex-$i" }) { index, exercise ->
                    ListItem(
                        onClick = { editingExercise = sessionIndex to index },
                        supportingContent = { Text(planSummary(exercise, unit) + alternationNote(session, index)) },
                        shapes = ListItemDefaults.segmentedShapes(index, session.exercises.size + 1),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) { Text(exercise.name) }
                }
                item(key = "add-$sessionIndex") {
                    ListItem(
                        onClick = { addingTo = sessionIndex },
                        leadingContent = {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        },
                        shapes = ListItemDefaults.segmentedShapes(session.exercises.size, session.exercises.size + 1),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Text(
                            stringResource(R.string.next_add_exercise),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item(key = "add-session") {
                val name = stringResource(R.string.new_session_name, ('A' + program.sessions.size).toString())
                CreateRow(Icons.Rounded.Add, stringResource(R.string.session_add), Modifier.padding(top = 16.dp)) {
                    viewModel.addSession(name)
                }
            }
        }
    }

    editingExercise?.let { (sessionIndex, exerciseIndex) ->
        val exercise: ExercisePlan = program.sessions.getOrNull(sessionIndex)?.exercises?.getOrNull(exerciseIndex) ?: run {
            editingExercise = null
            return
        }
        EditExerciseDialog(
            exercise = exercise,
            unit = unit,
            suggestions = knownExercises,
            canAlternate = exerciseIndex + 1 < program.sessions[sessionIndex].exercises.size,
            onDismiss = { editingExercise = null },
            onSave = { viewModel.updateExercise(sessionIndex, exerciseIndex, it); editingExercise = null },
            onRemove = { viewModel.updateExercise(sessionIndex, exerciseIndex, null); editingExercise = null },
        )
    }

    if (addingTo >= 0) {
        EditExerciseDialog(
            exercise = ExercisePlan(name = "", sets = List(3) { SetPlan(RepTarget(10)) }),
            unit = unit,
            suggestions = knownExercises,
            isNew = true,
            onDismiss = { addingTo = -1 },
            onSave = { viewModel.addExercise(addingTo, it); addingTo = -1 },
            onRemove = { addingTo = -1 },
        )
    }

    conflict?.let { existing ->
        AlertDialog(
            onDismissRequest = { conflict = null },
            title = { Text(stringResource(R.string.replace_program_title, existing.program.name)) },
            text = { Text(stringResource(R.string.replace_program_body)) },
            confirmButton = {
                TextButton(onClick = {
                    conflict = null
                    viewModel.save(replaceId = existing.id, onSaved = onSaved)
                }) { Text(stringResource(R.string.action_update)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    conflict = null
                    viewModel.save(onSaved = onSaved)
                }) { Text(stringResource(R.string.action_save_new)) }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun HistoryStep(
    states: List<WorkoutState>,
    viewModel: ImportViewModel,
    onBack: () -> Unit,
    onDone: () -> Unit,
) {
    var importedCount by remember { mutableStateOf<Int?>(null) }
    var importing by remember { mutableStateOf(false) }
    val dateFormatter = remember { DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM) }
    val zone = ZoneId.systemDefault()
    StepsetScaffold(
        title = stringResource(R.string.import_history_title),
        onBack = onBack,
        bottomBar = {
            Button(
                onClick = {
                    if (importedCount != null) onDone()
                    else {
                        importing = true
                        viewModel.saveHistory {
                            importing = false
                            importedCount = it
                        }
                    }
                },
                enabled = !importing,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(64.dp),
            ) {
                Text(
                    stringResource(if (importedCount != null) R.string.action_done else R.string.import_history_action),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 16.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item {
                Text(
                    importedCount?.let { stringResource(R.string.import_history_done, it) }
                        ?: stringResource(R.string.import_history_body, states.size, states.sumOf { it.loggedSets.size }),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, bottom = 16.dp),
                )
            }
            itemsIndexed(states, key = { i, _ -> "workout-$i" }) { index, state ->
                ListItem(
                    overlineContent = state.programName?.let { { Text(it) } },
                    supportingContent = {
                        val sets = state.loggedSets.size
                        Text("${dateFormatter.format(Instant.ofEpochMilli(state.startedAtMs).atZone(zone))} · ${pluralStringResource(R.plurals.sets_count, sets, sets)}")
                    },
                    shapes = ListItemDefaults.segmentedShapes(index, states.size),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                ) { Text(state.sessionName) }
            }
        }
    }
}
