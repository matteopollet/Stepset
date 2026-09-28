package io.github.matteopollet.stepset.ui.common

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

/**
 * Wall-clock time that refreshes every [intervalMs]. Timers derive their display from
 * timestamps, never from counting ticks, so they stay exact across pauses and process death.
 */
@Composable
fun rememberNow(intervalMs: Long = 1_000): State<Long> = produceState(System.currentTimeMillis(), intervalMs) {
    while (isActive) {
        value = System.currentTimeMillis()
        delay(intervalMs - value % intervalMs)
    }
}

/** True when the user disabled animations in the system accessibility settings. */
@Composable
fun animationsDisabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
