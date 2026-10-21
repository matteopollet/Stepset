package io.github.matteopollet.stepset.ui.common

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.roundToInt

/**
 * Tap or slide horizontally across a chart to pick one of [count] items, so a value is read
 * under the finger instead of guessed. Bars fill equal slots; with [points] the items sit
 * on the edges and in between, like the dots of a line. Vertical scrolling passes through.
 */
fun Modifier.scrub(count: Int, points: Boolean = false, onPick: (Int) -> Unit): Modifier {
    if (count == 0) return this
    fun index(x: Float, width: Int): Int {
        val fraction = (x / width).coerceIn(0f, 1f)
        val i = if (points) (fraction * (count - 1)).roundToInt() else (fraction * count).toInt()
        return i.coerceIn(0, count - 1)
    }
    return this
        .pointerInput(count, points) { detectTapGestures { onPick(index(it.x, size.width)) } }
        .pointerInput(count, points) {
            detectHorizontalDragGestures(onDragStart = { onPick(index(it.x, size.width)) }) { change, _ ->
                onPick(index(change.position.x, size.width))
                change.consume()
            }
        }
}
