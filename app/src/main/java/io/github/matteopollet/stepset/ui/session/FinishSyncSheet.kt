package io.github.matteopollet.stepset.ui.session

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.PostAdd
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.matteopollet.stepset.R
import io.github.matteopollet.stepset.domain.SessionDiff
import io.github.matteopollet.stepset.ui.common.rememberExpandedSheetState

/**
 * The workout ran differently from the routine: offer to write the performed exercises
 * back into the session, save them as a new session, or leave the routine untouched.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FinishSyncSheet(
    sessionName: String,
    diff: SessionDiff,
    onChoice: (SyncChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val itemColors = ListItemDefaults.colors(containerColor = colors.surfaceContainerHigh)
    val changes = buildList {
        diff.added.forEach { add(Change(Icons.Rounded.Add, colors.primary, it)) }
        diff.removed.forEach { add(Change(Icons.Rounded.Remove, colors.onSurfaceVariant, it)) }
        if (diff.reordered) {
            add(Change(Icons.Rounded.SwapVert, colors.onSurfaceVariant, stringResource(R.string.finish_sync_reordered)))
        }
    }
    val actions = listOf(
        Action(Icons.Rounded.Sync, stringResource(R.string.finish_sync_update, sessionName), SyncChoice.Update),
        Action(Icons.Rounded.PostAdd, stringResource(R.string.finish_sync_new), SyncChoice.SaveAsNew),
        Action(Icons.Rounded.Close, stringResource(R.string.finish_sync_keep, sessionName), SyncChoice.Keep),
    )

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberExpandedSheetState()) {
        LazyColumn(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            item {
                Text(
                    stringResource(R.string.finish_sync_title, sessionName),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
            item {
                Surface(shape = RoundedCornerShape(20.dp), color = colors.surfaceContainerHigh) {
                    Column(Modifier.fillMaxWidth()) {
                        changes.forEach { change ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                            ) {
                                Icon(change.icon, contentDescription = null, tint = change.tint, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(16.dp))
                                Text(change.text, style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }
            itemsIndexed(actions) { index, action ->
                ListItem(
                    onClick = { onChoice(action.choice) },
                    leadingContent = { Icon(action.icon, contentDescription = null) },
                    shapes = ListItemDefaults.segmentedShapes(index, actions.size),
                    colors = itemColors,
                ) { Text(action.label) }
            }
            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

private data class Change(val icon: ImageVector, val tint: Color, val text: String)

private data class Action(val icon: ImageVector, val label: String, val choice: SyncChoice)
