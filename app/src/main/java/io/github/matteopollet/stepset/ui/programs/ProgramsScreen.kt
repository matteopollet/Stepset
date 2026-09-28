package io.github.matteopollet.stepset.ui.programs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MediumExtendedFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.ui.common.EmptyState
import io.github.matteopollet.stepset.ui.common.StepsetScaffold
import io.github.matteopollet.stepset.ui.common.stepsetViewModel

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun ProgramsScreen(onOpenProgram: (Long) -> Unit, onImport: () -> Unit) {
    val viewModel = stepsetViewModel { ProgramsViewModel(it.programs, it.settings) }
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val french = LocalConfiguration.current.locales[0].language == "fr"
    val programs = ui.programs

    StepsetScaffold(
        title = stringResource(R.string.nav_programs),
        floatingActionButton = {
            if (!programs.isNullOrEmpty()) {
                MediumExtendedFloatingActionButton(
                    onClick = onImport,
                    icon = { Icon(Icons.Rounded.ContentPaste, contentDescription = null) },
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
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(onClick = onImport, shapes = ButtonDefaults.shapes(), contentPadding = ButtonDefaults.MediumContentPadding) {
                        Icon(Icons.Rounded.ContentPaste, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
                        Text(stringResource(R.string.action_import), style = MaterialTheme.typography.titleMedium)
                    }
                    FilledTonalButton(onClick = { viewModel.addExample(french, onOpenProgram) }, shapes = ButtonDefaults.shapes()) {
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
                        trailingContent = { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null) },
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
