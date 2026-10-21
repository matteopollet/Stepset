package io.github.matteopollet.stepset.ui.programs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Autorenew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.ui.common.CreateRow
import io.github.matteopollet.stepset.ui.common.EmptyState
import io.github.matteopollet.stepset.ui.common.StepsetScaffold
import io.github.matteopollet.stepset.ui.common.rememberSessionStarter
import io.github.matteopollet.stepset.ui.common.stepsetViewModel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ProgramsScreen(onOpenProgram: (Long) -> Unit, onImport: () -> Unit, onStarted: () -> Unit) {
    val viewModel = stepsetViewModel { ProgramsViewModel(it.programs, it.settings, it.workouts, it.activeWorkout) }
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val french = LocalConfiguration.current.locales[0].language == "fr"
    val programs = ui.programs
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val finishCurrentFirst = stringResource(R.string.finish_current_first)

    fun start(suggestion: SessionSuggestion) = scope.launch {
        when (viewModel.start(suggestion)) {
            StartResult.Started -> onStarted()
            StartResult.AnotherInProgress -> snackbar.showSnackbar(finishCurrentFirst)
        }
    }

    val requestStart = rememberSessionStarter<SessionSuggestion> { start(it) }
    val freeName = stringResource(R.string.free_session)
    val requestFree = rememberSessionStarter<Unit> {
        scope.launch {
            when (viewModel.startFree(freeName)) {
                StartResult.Started -> onStarted()
                StartResult.AnotherInProgress -> snackbar.showSnackbar(finishCurrentFirst)
            }
        }
    }

    StepsetScaffold(
        title = stringResource(R.string.nav_programs),
        snackbarHostState = snackbar,
        floatingActionButton = {
            if (!programs.isNullOrEmpty()) {
                ExtendedFloatingActionButton(
                    onClick = onImport,
                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.action_import)) },
                )
            }
        },
    ) { padding ->
        when {
            programs == null -> Unit
            programs.isEmpty() -> EmptyState(
                icon = Icons.Rounded.FitnessCenter,
                title = stringResource(R.string.programs_empty_title),
                body = stringResource(R.string.programs_empty_body),
                modifier = Modifier.padding(padding),
            ) {
                // Training first: no program needed to start, adding one is the second step.
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = { requestFree(Unit) }, shapes = ButtonDefaults.shapes(), contentPadding = ButtonDefaults.LargeContentPadding) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 12.dp))
                        Text(stringResource(R.string.free_session_start), style = MaterialTheme.typography.titleLarge)
                    }
                    FilledTonalButton(onClick = onImport, shapes = ButtonDefaults.shapes()) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text(stringResource(R.string.action_import))
                    }
                    TextButton(onClick = { viewModel.addExample(french, onOpenProgram) }) {
                        Text(stringResource(R.string.action_try_example))
                    }
                }
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 112.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
                ui.next?.let { next ->
                    item(key = "next") { NextSessionCard(next, onStart = { requestStart(next) }, onOpen = { onOpenProgram(next.programId) }) }
                }
                item(key = "free") {
                    CreateRow(
                        Icons.Rounded.Add,
                        stringResource(R.string.free_session),
                        Modifier.padding(top = if (ui.next != null) 4.dp else 0.dp, bottom = 12.dp),
                        body = stringResource(R.string.free_session_body),
                        onClick = { requestFree(Unit) },
                    )
                }
                itemsIndexed(programs, key = { _, it -> it.id }) { index, stored ->
                    val program = stored.program
                    val exercises = program.sessions.sumOf { it.exercises.size }
                    ListItem(
                        onClick = { onOpenProgram(stored.id) },
                        supportingContent = {
                            Column {
                                Text(program.sessions.joinToString(" · ") { it.name })
                                Text(
                                    pluralStringResource(R.plurals.sessions_count, program.sessions.size, program.sessions.size) +
                                        " · " + pluralStringResource(R.plurals.exercises_count, exercises, exercises),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (stored.id == ui.routineId) {
                                    Icon(
                                        Icons.Rounded.Autorenew,
                                        contentDescription = stringResource(R.string.routine_current),
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(end = 8.dp),
                                    )
                                }
                                Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null)
                            }
                        },
                        shapes = ListItemDefaults.segmentedShapes(index, programs.size),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                    ) {
                        Text(program.name, style = MaterialTheme.typography.titleLarge)
                    }
                }
            }
        }
    }
}

/**
 * The routine's next session, at the top of the home screen: what to lift today, the
 * program it belongs to, and one button that starts it. Same tonal step as the resume
 * banner — "what you are doing now".
 */
@Composable
private fun NextSessionCard(next: SessionSuggestion, onStart: () -> Unit, onOpen: () -> Unit) {
    val content = MaterialTheme.colorScheme.onPrimaryContainer
    Surface(
        onClick = onOpen,
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(40.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.padding(start = 24.dp, end = 16.dp, top = 20.dp, bottom = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.next_session_label),
                    style = MaterialTheme.typography.titleSmall,
                    color = content.copy(alpha = 0.78f),
                )
                Text(next.session.name, style = MaterialTheme.typography.headlineSmall)
                Text(
                    next.programName + " · " + pluralStringResource(
                        R.plurals.exercises_count,
                        next.session.exercises.size,
                        next.session.exercises.size,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = content.copy(alpha = 0.78f),
                )
            }
            Button(onClick = onStart, shapes = ButtonDefaults.shapes()) {
                Icon(Icons.Rounded.PlayArrow, contentDescription = null, modifier = Modifier.padding(end = 6.dp))
                Text(stringResource(R.string.action_start))
            }
        }
    }
}
