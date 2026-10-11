package io.github.matteopollet.stepset.ui.common

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue

/**
 * Gates a workout start behind the notification permission — the rest timer lives in a
 * notification, so we ask right before the first workout. Whatever identifies the session
 * to start is carried through the permission prompt untouched.
 */
@Composable
fun <T> rememberSessionStarter(start: (T) -> Unit): (T) -> Unit {
    val currentStart by rememberUpdatedState(start)
    var pending by remember { mutableStateOf<T?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pending?.let(currentStart)
        pending = null
    }
    return remember(permission) {
        { target: T ->
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pending = target
                permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                currentStart(target)
            }
        }
    }
}
