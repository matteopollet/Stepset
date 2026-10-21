package io.github.matteopollet.stepset.ui.settings

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import java.time.LocalDate
import androidx.compose.ui.platform.LocalResources
import androidx.compose.material3.SnackbarHostState
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.rememberLauncherForActivityResult
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.data.Settings
import io.github.matteopollet.stepset.domain.WeightUnit
import io.github.matteopollet.stepset.ui.common.SectionHeader
import io.github.matteopollet.stepset.ui.common.StepsetScaffold
import io.github.matteopollet.stepset.ui.common.appContainer
import io.github.matteopollet.stepset.ui.common.formatClock
import kotlinx.coroutines.launch

private val restChoices = listOf(45, 60, 90, 120, 150, 180, 240)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SettingsScreen() {
    val repository = appContainer().settings
    val settings by repository.settings.collectAsStateWithLifecycle(Settings())
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var pickRest by remember { mutableStateOf(false) }
    val colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
    val backups = appContainer().backups
    val snackbar = remember { SnackbarHostState() }
    val backupDone = stringResource(R.string.backup_done)
    val backupFailed = stringResource(R.string.backup_failed)
    val restoreFailed = stringResource(R.string.restore_failed)
    val restoreDone = stringResource(R.string.restore_done)
    val restoreNothing = stringResource(R.string.restore_nothing)
    val resources = LocalResources.current
    val backupName = stringResource(R.string.backup_file_name, LocalDate.now().toString())

    // Local-first means the user holds the copy: one file out, one file back in.
    val saveBackup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val saved = runCatching {
                val text = backups.export(settings.unit)
                withContext(Dispatchers.IO) {
                    checkNotNull(context.contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(text) }
                }
            }.isSuccess
            snackbar.showSnackbar(if (saved) backupDone else backupFailed)
        }
    }
    val openBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val text = runCatching {
                withContext(Dispatchers.IO) { context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }
            }.getOrNull()
            val result = text?.let { backups.restore(it) }
            snackbar.showSnackbar(
                if (result == null) {
                    restoreFailed
                } else if (result.programs == 0 && result.workouts == 0) {
                    restoreNothing
                } else {
                    restoreDone.format(
                        resources.getQuantityString(R.plurals.programs_count, result.programs, result.programs),
                        resources.getQuantityString(R.plurals.sessions_count, result.workouts, result.workouts),
                    )
                },
            )
        }
    }

    StepsetScaffold(title = stringResource(R.string.nav_settings), snackbarHostState = snackbar) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding(), bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item { SectionHeader(stringResource(R.string.settings_units)) }
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    WeightUnit.entries.forEachIndexed { index, unit ->
                        ToggleButton(
                            checked = settings.unit == unit,
                            onCheckedChange = { scope.launch { repository.setUnit(unit) } },
                            shapes = if (index == 0) {
                                ButtonGroupDefaults.connectedLeadingButtonShapes()
                            } else {
                                ButtonGroupDefaults.connectedTrailingButtonShapes()
                            },
                            modifier = Modifier.weight(1f),
                        ) {
                            Text(stringResource(if (unit == WeightUnit.Kg) R.string.unit_kg else R.string.unit_lb))
                        }
                    }
                }
            }

            item { SectionHeader(stringResource(R.string.nav_programs)) }
            item {
                ListItem(
                    onClick = { pickRest = true },
                    supportingContent = { Text(stringResource(R.string.settings_default_rest_value, formatClock(settings.defaultRestSeconds.toLong()))) },
                    shapes = ListItemDefaults.segmentedShapes(0, 4),
                    colors = colors,
                ) { Text(stringResource(R.string.settings_default_rest)) }
            }
            item {
                SwitchRow(
                    title = stringResource(R.string.settings_keep_screen_on),
                    body = stringResource(R.string.settings_keep_screen_on_body),
                    checked = settings.keepScreenOn,
                    onChange = { scope.launch { repository.setKeepScreenOn(it) } },
                    index = 1,
                )
            }
            item {
                SwitchRow(
                    title = stringResource(R.string.settings_vibrate),
                    body = stringResource(R.string.settings_vibrate_body),
                    checked = settings.vibrate,
                    onChange = { scope.launch { repository.setVibrate(it) } },
                    index = 2,
                )
            }
            item {
                SwitchRow(
                    title = stringResource(R.string.settings_sound),
                    body = stringResource(R.string.settings_sound_body),
                    checked = settings.sound,
                    onChange = { scope.launch { repository.setSound(it) } },
                    index = 3,
                )
            }

            item { SectionHeader(stringResource(R.string.settings_data)) }
            item {
                ListItem(
                    onClick = { saveBackup.launch(backupName) },
                    supportingContent = { Text(stringResource(R.string.settings_backup_body)) },
                    shapes = ListItemDefaults.segmentedShapes(0, 2),
                    colors = colors,
                ) { Text(stringResource(R.string.settings_backup)) }
            }
            item {
                ListItem(
                    onClick = { openBackup.launch(arrayOf("application/json", "text/*")) },
                    supportingContent = { Text(stringResource(R.string.settings_restore_body)) },
                    shapes = ListItemDefaults.segmentedShapes(1, 2),
                    colors = colors,
                ) { Text(stringResource(R.string.settings_restore)) }
            }

            item { SectionHeader(stringResource(R.string.settings_about)) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                item {
                    ListItem(
                        onClick = {
                            context.startActivity(
                                Intent(AndroidSettings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null)),
                            )
                        },
                        supportingContent = { Text(stringResource(R.string.settings_language_body)) },
                        shapes = ListItemDefaults.segmentedShapes(0, 2),
                        colors = colors,
                    ) { Text(stringResource(R.string.settings_language)) }
                }
            }
            item {
                ListItem(
                    supportingContent = { Text(stringResource(R.string.settings_about_body)) },
                    shapes = ListItemDefaults.segmentedShapes(1, 2),
                    colors = colors,
                ) { Text(stringResource(R.string.app_name)) }
            }
        }
    }

    if (pickRest) {
        AlertDialog(
            onDismissRequest = { pickRest = false },
            title = { Text(stringResource(R.string.settings_default_rest)) },
            text = {
                Column(Modifier.selectableGroup()) {
                    restChoices.forEach { seconds ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .selectable(settings.defaultRestSeconds == seconds, role = Role.RadioButton) {
                                    scope.launch { repository.setDefaultRest(seconds) }
                                    pickRest = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings.defaultRestSeconds == seconds, onClick = null)
                            Text(formatClock(seconds.toLong()), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp))
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickRest = false }) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

@Composable
private fun SwitchRow(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit, index: Int) {
    ListItem(
        checked = checked,
        onCheckedChange = onChange,
        supportingContent = { Text(body) },
        trailingContent = { Switch(checked = checked, onCheckedChange = null) },
        shapes = ListItemDefaults.segmentedShapes(index, 4),
        // The switch carries the state; a tinted row would set it apart from its group.
        colors = ListItemDefaults.colors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            selectedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
        ),
    ) { Text(title) }
}
