package org.arcania.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.arcania.data.db.normalizeSearch
import kotlin.math.roundToInt

/** Lists shorter than this scroll fine by hand; the fast scroller only gets in the way. */
const val FAST_SCROLL_MIN_ITEMS = 60

/** Index letter of a name: accent-free upper-case letter, or '#' for digits and symbols. */
fun sectionLetter(name: String?): String {
    val c = normalizeSearch(name?.trimStart().orEmpty()).firstOrNull() ?: return "#"
    return if (c in 'a'..'z') c.uppercaseChar().toString() else if (c.isLetter()) c.uppercase() else "#"
}

/**
 * A scrollbar thumb on the right edge that appears while the list scrolls.
 * Dragging it jumps through the list and shows the letter under the finger.
 *
 * Works on logical item indexes (0 until [itemCount]); the caller maps them to
 * its lazy list, which may have header items or load lazily ([onJump]).
 */
@Composable
fun FastScroller(
    itemCount: Int,
    firstVisible: Int,
    scrolling: Boolean,
    label: (Int) -> String,
    onJump: suspend (Int) -> Unit,
    modifier: Modifier = Modifier,
    topPadding: Dp = 8.dp,
    bottomPadding: Dp = 8.dp,
) {
    if (itemCount < FAST_SCROLL_MIN_ITEMS) return
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val currentLabel by rememberUpdatedState(label)
    val currentJump by rememberUpdatedState(onJump)
    var dragging by remember { mutableStateOf(false) }
    var dragFraction by remember { mutableFloatStateOf(0f) }
    var visible by remember { mutableStateOf(false) }

    // Shown while scrolling or dragging, fades out shortly after.
    LaunchedEffect(scrolling, dragging) {
        if (scrolling || dragging) visible = true
        else { delay(1500); visible = false }
    }

    val thumbHeight = 48.dp
    BoxWithConstraints(modifier.fillMaxHeight().width(56.dp).padding(top = topPadding, bottom = bottomPadding)) {
        val track = with(density) { (maxHeight - thumbHeight).toPx() }.coerceAtLeast(1f)
        val fraction = if (dragging) dragFraction
        else (firstVisible.toFloat() / (itemCount - 1).coerceAtLeast(1)).coerceIn(0f, 1f)
        val index = (fraction * (itemCount - 1)).roundToInt().coerceIn(0, itemCount - 1)
        var lastLetter by remember { mutableStateOf("") }
        var jumpJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }

        fun dragBy(dy: Float) {
            dragFraction = (dragFraction + dy / track).coerceIn(0f, 1f)
            val target = (dragFraction * (itemCount - 1)).roundToInt()
            val letter = currentLabel(target)
            if (letter != lastLetter) {
                lastLetter = letter
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            // Only the latest target matters; a slow jump (loading more items) must not land late.
            jumpJob?.cancel()
            jumpJob = scope.launch { currentJump(target) }
        }

        AnimatedVisibility(
            visible, enter = fadeIn(), exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopEnd),
        ) {
            Box(Modifier.fillMaxHeight().width(56.dp)) {
                // Letter bubble next to the thumb while dragging.
                if (dragging) {
                    Box(
                        Modifier
                            .align(Alignment.TopEnd)
                            .offset { IntOffset(-with(density) { 28.dp.roundToPx() }, (fraction * track).roundToInt() - with(density) { 8.dp.roundToPx() }) }
                            // The scroller strip is narrow: let the bubble grow left for longer labels (years).
                            .wrapContentWidth(Alignment.End, unbounded = true)
                            .height(64.dp)
                            .defaultMinSize(minWidth = 64.dp)
                            .background(MaterialTheme.colorScheme.primaryContainer, RoundedCornerShape(32.dp, 32.dp, 4.dp, 32.dp))
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            currentLabel(index), fontSize = if (currentLabel(index).length > 2) 26.sp else 30.sp,
                            fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
                // Wide invisible touch target, thin visible thumb.
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset { IntOffset(0, (fraction * track).roundToInt()) }
                        .size(28.dp, thumbHeight)
                        .pointerInput(itemCount, track) {
                            detectVerticalDragGestures(
                                onDragStart = {
                                    dragging = true
                                    dragFraction = fraction
                                    lastLetter = currentLabel(index)
                                },
                                onDragEnd = { dragging = false },
                                onDragCancel = { dragging = false },
                            ) { change, dy ->
                                change.consume()
                                dragBy(dy)
                            }
                        },
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    Box(
                        Modifier
                            .padding(end = 4.dp)
                            .size(if (dragging) 8.dp else 6.dp, thumbHeight)
                            .background(
                                if (dragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                CircleShape,
                            ),
                    )
                }
            }
        }
    }
}
