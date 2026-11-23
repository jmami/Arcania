package org.arcania.ui.player

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.arcania.container
import org.arcania.playback.PlayerState
import org.arcania.playback.isRadio
import org.arcania.playback.qid
import org.arcania.playback.stationName
import org.arcania.ui.components.CoverArt
import org.arcania.ui.components.BeamedNotes
import kotlin.math.abs
import kotlin.time.Duration.Companion.milliseconds

/** Horizontal position of the artwork strip; survives the track switch it triggers. */
private class CarouselState {
    var offset by mutableFloatStateOf(0f)
    /** -1 = committed to the next track, 1 = to the previous one, 0 = idle. */
    var pending by mutableIntStateOf(0)
    /** Queue id that was centred when the swipe was committed. */
    var leftQid: String? = null
}

/**
 * Full-player artwork as a carousel: previous, current and next covers sit side by
 * side, so dragging the current one away pulls the neighbour in behind it.
 * The size is fixed (it does not depend on play/pause).
 */
@Composable
fun ArtCarousel(state: PlayerState, modifier: Modifier, threshold: Dp = 72.dp) {
    val current = state.current ?: return
    val player = LocalContext.current.container.player
    val scope = rememberCoroutineScope()
    val cs = remember { CarouselState() }
    val qid = current.qid

    val queue = state.queue
    fun neighbour(d: Int): MediaItem? {
        if (state.queuePosition < 0 || queue.size < 2) return null
        var i = state.queuePosition + d
        if (i !in queue.indices) {
            if (state.repeatMode != Player.REPEAT_MODE_ALL) return null
            i = (i + queue.size) % queue.size
        }
        return queue[i].item
    }
    val prev = neighbour(-1)
    val next = neighbour(1)
    val hasPrev by rememberUpdatedState(prev != null)
    val hasNext by rememberUpdatedState(next != null && state.hasNext)
    val currentQid by rememberUpdatedState(qid)

    // The player switched to the track we swiped to: it is already centred, reset.
    LaunchedEffect(qid) {
        if (cs.pending != 0 && qid != cs.leftQid) {
            cs.pending = 0
            cs.offset = 0f
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize().then(modifier), contentAlignment = Alignment.Center) {
        val side = minOf(maxWidth - 56.dp, maxHeight - 24.dp)
        val density = LocalDensity.current
        val stride = with(density) { (side + 36.dp).toPx() }
        val t = with(density) { threshold.toPx() }
        /** Offset of the current cover, corrected while the switch is in flight. */
        fun base(): Float =
            if (cs.pending != 0 && qid != cs.leftQid) cs.offset - cs.pending * stride else cs.offset

        Box(
            Modifier.fillMaxSize().pointerInput(stride) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        if (cs.pending != 0) return@detectHorizontalDragGestures
                        val v = cs.offset
                        val dir = when {
                            v < -t && hasNext -> -1
                            v > t && hasPrev -> 1
                            else -> 0
                        }
                        scope.launch {
                            if (dir == 0) {
                                animate(cs.offset, 0f, animationSpec = spring(dampingRatio = 0.8f, stiffness = 500f)) { x, _ -> cs.offset = x }
                                return@launch
                            }
                            val from = currentQid
                            cs.leftQid = from
                            cs.pending = dir
                            animate(cs.offset, dir * stride, animationSpec = tween(220, easing = FastOutSlowInEasing)) { x, _ -> cs.offset = x }
                            if (dir < 0) player.next() else player.previousTrack()
                            // Fallback if the player did not move.
                            delay(1200.milliseconds)
                            if (cs.pending == dir && currentQid == from) {
                                cs.pending = 0
                                animate(cs.offset, 0f, animationSpec = spring(dampingRatio = 0.8f, stiffness = 400f)) { x, _ -> cs.offset = x }
                            }
                        }
                    },
                    onDragCancel = {
                        if (cs.pending == 0) scope.launch {
                            animate(cs.offset, 0f) { x, _ -> cs.offset = x }
                        }
                    },
                ) { change, delta ->
                    if (cs.pending != 0) return@detectHorizontalDragGestures
                    change.consume()
                    val target = cs.offset + delta
                    // Resist when there is nothing on that side.
                    val blocked = (target < 0 && !hasNext) || (target > 0 && !hasPrev)
                    cs.offset += if (blocked) delta * 0.3f else delta
                }
            },
            contentAlignment = Alignment.Center,
        ) {
            listOf(-1 to prev, 0 to current, 1 to next).forEach { (d, item) ->
                if (item == null) return@forEach
                androidx.compose.runtime.key(item.qid) {
                    Box(
                        Modifier
                            .size(side)
                            .graphicsLayer {
                                val x = base() + d * stride
                                translationX = x
                                // Slight fade as a cover leaves the centre.
                                val f = (x / stride).coerceIn(-1f, 1f)
                                alpha = 1f - abs(f) * 0.35f
                            }
                            .then(
                                if (d == 0) Modifier.pointerInput(Unit) { detectTapGestures(onDoubleTap = { player.togglePlay() }) }
                                else Modifier
                            ),
                    ) { ArtPage(item, side) }
                }
            }
        }
    }
}

@Composable
private fun ArtPage(item: MediaItem, side: Dp) {
    if (item.isRadio) {
        StationTile(item.stationName.orEmpty(), side)
    } else {
        CoverArt(
            null,
            Modifier.fillMaxSize().shadow(28.dp, MaterialTheme.shapes.extraLarge),
            url = item.mediaMetadata.artworkUri?.toString(),
            size = 800,
            shape = MaterialTheme.shapes.extraLarge,
            placeholder = BeamedNotes,
        )
    }
}

/** Big station tile shown instead of album art while a radio plays. */
@Composable
private fun StationTile(name: String, side: Dp) {
    val primary = MaterialTheme.colorScheme.primary
    val hue = ((name.lowercase().hashCode() and 0x7fffffff) % 360).toFloat()
    val base = Color.hsl(hue, 0.45f, 0.42f)
    Box(
        Modifier
            .fillMaxSize()
            .shadow(24.dp, MaterialTheme.shapes.extraLarge)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(Brush.linearGradient(listOf(lerp(base, primary, 0.4f), lerp(base, Color.Black, 0.45f)))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Icon(Icons.Rounded.Radio, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(side * 0.28f))
            Spacer(Modifier.height(16.dp))
            Text(
                name, style = MaterialTheme.typography.headlineSmall, color = Color.White,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
