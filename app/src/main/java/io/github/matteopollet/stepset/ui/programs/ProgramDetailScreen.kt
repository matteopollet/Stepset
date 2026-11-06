package io.github.matteopollet.stepset.ui.programs

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.domain.ExercisePlan
import io.github.matteopollet.stepset.ui.common.ExerciseInfoSheet
import io.github.matteopollet.stepset.ui.common.SectionHeader
import io.github.matteopollet.stepset.ui.common.StepsetScaffold
import io.github.matteopollet.stepset.ui.common.alternationNote
import io.github.matteopollet.stepset.ui.common.planSummary
import io.github.matteopollet.stepset.ui.common.rememberSessionStarter
import io.github.matteopollet.stepset.ui.common.stepsetViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ProgramDetailScreen(programId: Long, onBack: () -> Unit, onStarted: () -> Unit, onEdit: () -> Unit) {
    val viewModel = stepsetViewModel(key = "program-$programId") {
        ProgramDetailViewModel(programId, it.programs, it.settings, it.activeWorkout)
    }
    val stored by viewModel.program.collectAsStateWithLifecycle()
    val unit by viewModel.unit.collectAsStateWithLifecycle()
    val isRoutine by viewModel.isRoutine.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var infoExercise by remember { mutableStateOf<ExercisePlan?>(null) }
    var sessionMenu by remember { mutableIntStateOf(-1) }
    var sessionNameRequest by remember { mutableStateOf<SessionNameRequest?>(null) }
    var confirmDeleteSession by remember { mutableIntStateOf(-1) }
    val finishCurrentFirst = stringResource(R.string.finish_current_first)

    fun start(index: Int) = scope.launch {
        when (viewModel.start(index)) {
            StartResult.Started -> onStarted()
            StartResult.AnotherInProgress -> snackbar.showSnackbar(finishCurrentFirst)
        }
    }

    val requestStart = rememberSessionStarter<Int> { start(it) }

    val program = stored?.program ?: return
    val exportTitle = stringResource(R.string.export_title, program.name)
    StepsetScaffold(
        title = program.name,
        subtitle = pluralStringResource(R.plurals.sessions_count, program.sessions.size, program.sessions.size),
        onBack = onBack,
        snackbarHostState = snackbar,
        actions = {
            IconButton(onClick = {
                scope.launch {
                    val json = viewModel.exportJson() ?: return@launch
                    val send = Intent(Intent.ACTION_SEND)
                        .setType("application/json")
                        .putExtra(Intent.EXTRA_SUBJECT, "${program.name}.json")
                        .putExtra(Intent.EXTRA_TEXT, json)
                    context.startActivity(Intent.createChooser(send, exportTitle))
                }
            }) {
                Icon(Icons.Rounded.Share, contentDescription = stringResource(R.string.action_export))
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.action_more))
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(if (isRoutine) R.string.routine_unset else R.string.routine_set)) },
                        leadingIcon = { Icon(Icons.Rounded.Autorenew, contentDescription = null) },
                        onClick = {
                            menuOpen = false
                            scope.launch { viewModel.setRoutine(!isRoutine) }
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.edit_program_title)) },
                        leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                        onClick = { menuOpen = false; onEdit() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_delete_program)) },
                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                        onClick = { menuOpen = false; confirmDelete = true },
                    )
                }
            }
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            program.sessions.forEachIndexed { sessionIndex, session ->
                item(key = "header-$sessionIndex") {
                    Row(
                        Modifier.fillMaxWidth().padding(top = if (sessionIndex == 0) 4.dp else 20.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        SectionHeader(
                            session.name + " · " + pluralStringResource(R.plurals.exercises_count, session.exercises.size, session.exercises.size),
                            modifier = Modifier.weight(1f).padding(top = 0.dp),
                        )
                        val startLabel = stringResource(R.string.action_start)
                        val canStart = session.exercises.isNotEmpty()
                        if (sessionIndex == 0) {
                            Button(onClick = { requestStart(sessionIndex) }, shapes = ButtonDefaults.shapes(), enabled = canStart) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                                Text(startLabel)
                            }
                        } else {
                            FilledTonalButton(onClick = { requestStart(sessionIndex) }, shapes = ButtonDefaults.shapes(), enabled = canStart) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                                Text(startLabel)
                            }
                        }
                        Box {
                            IconButton(onClick = { sessionMenu = sessionIndex }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.action_more))
                            }
                            DropdownMenu(expanded = sessionMenu == sessionIndex, onDismissRequest = { sessionMenu = -1 }) {
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.session_rename)) },
                                    leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                                    onClick = {
                                        sessionMenu = -1
                                        sessionNameRequest = SessionNameRequest(sessionIndex, session.name)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text(stringResource(R.string.session_duplicate)) },
                                    leadingIcon = { Icon(Icons.Rounded.ContentCopy, contentDescription = null) },
                                    onClick = {
                                        sessionMenu = -1
                                        scope.launch { viewModel.duplicateSession(sessionIndex) }
                                    },
                                )
                                val remaining = program.sessions.filterIndexed { i, _ -> i != sessionIndex }
                                if (remaining.isNotEmpty() && remaining.any { it.exercises.isNotEmpty() }) {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(R.string.session_delete)) },
                                        leadingIcon = { Icon(Icons.Rounded.Delete, contentDescription = null) },
                                        onClick = {
                                            sessionMenu = -1
                                            confirmDeleteSession = sessionIndex
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
                itemsIndexed(session.exercises, key = { i, _ -> "ex-$sessionIndex-$i" }) { index, exercise ->
                    ListItem(
                        supportingContent = {
                            Text(
                                planSummary(exercise, unit) + alternationNote(session, index) + (exercise.notes?.let { "\n$it" } ?: ""),
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        trailingContent = if (exercise.instructions != null) {
                            {
                                IconButton(onClick = { infoExercise = exercise }) {
                                    Icon(
                                        Icons.Rounded.Info,
                                        contentDescription = stringResource(R.string.exercise_info),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            null
                        },
                        shapes = ListItemDefaults.segmentedShapes(index, session.exercises.size),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) { Text(exercise.name) }
                }
            }
            item(key = "add-session") {
                ListItem(
                    onClick = { sessionNameRequest = SessionNameRequest(-1, "") },
                    leadingContent = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    shapes = ListItemDefaults.segmentedShapes(0, 1),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    modifier = Modifier.padding(top = 16.dp),
                ) { Text(stringResource(R.string.session_add)) }
            }
        }
    }

    infoExercise?.let { exercise ->
        ExerciseInfoSheet(
            name = exercise.name,
            instructions = exercise.instructions,
            notes = exercise.notes,
            onDismiss = { infoExercise = null },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_program_title, program.name)) },
            text = { Text(stringResource(R.string.delete_program_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    scope.launch { viewModel.delete(); onBack() }
                }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }

    sessionNameRequest?.let { request ->
        SessionNameDialog(
            title = stringResource(if (request.index < 0) R.string.session_add else R.string.session_rename),
            initial = request.current,
            onDismiss = { sessionNameRequest = null },
            onConfirm = { name ->
                sessionNameRequest = null
                scope.launch {
                    if (request.index < 0) {
                        viewModel.addSession(name)
                    } else {
                        viewModel.renameSession(request.index, name)
                    }
                }
            },
        )
    }

    if (confirmDeleteSession >= 0) {
        AlertDialog(
            onDismissRequest = { confirmDeleteSession = -1 },
            title = {
                Text(
                    stringResource(
                        R.string.session_delete_title,
                        program.sessions.getOrNull(confirmDeleteSession)?.name.orEmpty(),
                    ),
                )
            },
            text = { Text(stringResource(R.string.session_delete_body)) },
            confirmButton = {
                TextButton(onClick = {
                    val index = confirmDeleteSession
                    confirmDeleteSession = -1
                    scope.launch { viewModel.deleteSession(index) }
                }) { Text(stringResource(R.string.action_delete), color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteSession = -1 }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

/** A session-name prompt: index < 0 adds a session, otherwise renames the one at index. */
private data class SessionNameRequest(val index: Int, val current: String)

@Composable
private fun SessionNameDialog(title: String, initial: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.session_name)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) {
                Text(stringResource(R.string.action_confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
