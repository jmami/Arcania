package org.sinfonier.ui.player

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Swipe-to-skip that feels continuous: the current track follows the finger,
 * flies off in the swipe direction on release, and the new track slides in
 * from the opposite side once the player has switched.
 */
class TrackSwipeState internal constructor(internal val scope: CoroutineScope) {
    val offset = Animatable(0f)
    internal var width = 1f
    /** -1 = leaving to the left (next), 1 = leaving to the right (previous), 0 = idle. */
    internal var pending = 0

    /** -1..1, how far the track has moved relative to its width. */
    val fraction: Float get() = (offset.value / width).coerceIn(-1f, 1f)
}

/** [key] identifies the track shown (its queue id); a change triggers the slide-in. */
@Composable
fun rememberTrackSwipeState(key: Any?): TrackSwipeState {
    val scope = rememberCoroutineScope()
    val state = remember { TrackSwipeState(scope) }
    LaunchedEffect(key) {
        val dir = state.pending
        if (dir != 0) {
            state.pending = 0
            state.offset.snapTo(-dir * state.width)
            state.offset.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = 350f))
        }
    }
    return state
}

fun Modifier.trackSwipe(
    state: TrackSwipeState,
    hasNext: Boolean,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
    threshold: Dp = 72.dp,
): Modifier = this
    .onSizeChanged { state.width = it.width.toFloat().coerceAtLeast(1f) }
    .pointerInput(hasNext) {
        val t = threshold.toPx()
        detectHorizontalDragGestures(
            onDragEnd = {
                val v = state.offset.value
                val dir = when {
                    v < -t && hasNext -> -1
                    v > t -> 1
                    else -> 0
                }
                state.scope.launch {
                    if (dir == 0) {
                        state.offset.animateTo(0f, spring(dampingRatio = 0.75f, stiffness = 500f))
                        return@launch
                    }
                    state.pending = dir
                    state.offset.animateTo(dir * state.width, tween(170, easing = FastOutLinearInEasing))
                    if (dir < 0) onNext() else onPrevious()
                    // Same track (e.g. "previous" just restarted it): slide it back in.
                    delay(700)
                    if (state.pending == dir) {
                        state.pending = 0
                        state.offset.snapTo(-dir * state.width)
                        state.offset.animateTo(0f, spring(dampingRatio = 0.9f, stiffness = 350f))
                    }
                }
            },
            onDragCancel = { state.scope.launch { state.offset.animateTo(0f) } },
        ) { change, delta ->
            change.consume()
            // Resist when there is nothing to skip to.
            val d = if (!hasNext && state.offset.value + delta < 0) delta * 0.3f else delta
            state.scope.launch { state.offset.snapTo(state.offset.value + d) }
        }
    }

/** Fade used while a track is being swiped away. */
fun TrackSwipeState.alpha(): Float = 1f - (abs(fraction) * 1.2f).coerceIn(0f, 0.85f)
