package io.github.matteopollet.stepset.ui.programs

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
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
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.domain.ExercisePlan
import io.github.matteopollet.stepset.ui.common.ExerciseInfoSheet
import io.github.matteopollet.stepset.ui.common.SectionHeader
import io.github.matteopollet.stepset.ui.common.StepsetScaffold
import io.github.matteopollet.stepset.ui.common.planSummary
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
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var infoExercise by remember { mutableStateOf<ExercisePlan?>(null) }
    var pendingSession by remember { mutableIntStateOf(-1) }
    val finishCurrentFirst = stringResource(R.string.finish_current_first)

    fun start(index: Int) = scope.launch {
        when (viewModel.start(index)) {
            StartResult.Started -> onStarted()
            StartResult.AnotherInProgress -> snackbar.showSnackbar(finishCurrentFirst)
        }
    }

    // Ask for notifications once, right before the first workout: the rest timer lives there.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (pendingSession >= 0) start(pendingSession)
    }

    fun requestStart(index: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pendingSession = index
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            start(index)
        }
    }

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
                        if (sessionIndex == 0) {
                            Button(onClick = { requestStart(sessionIndex) }, shapes = ButtonDefaults.shapes()) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                                Text(startLabel)
                            }
                        } else {
                            FilledTonalButton(onClick = { requestStart(sessionIndex) }, shapes = ButtonDefaults.shapes()) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                                Text(startLabel)
                            }
                        }
                    }
                }
                itemsIndexed(session.exercises, key = { i, _ -> "ex-$sessionIndex-$i" }) { index, exercise ->
                    ListItem(
                        supportingContent = {
                            Text(
                                planSummary(exercise, unit) + (exercise.notes?.let { "\n$it" } ?: ""),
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
                }) { Text(stringResource(R.string.action_delete)) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}
