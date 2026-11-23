package org.arcania.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import org.arcania.R

/**
 * Pulling a list down while it is already at the top sets [show] (reveals a
 * search field). Attach with `Modifier.nestedScroll(...)` on the list.
 */
@Composable
fun rememberPullToSearch(show: MutableState<Boolean>, enabled: Boolean = true): NestedScrollConnection {
    val threshold = with(LocalDensity.current) { 72.dp.toPx() }
    val haptics = LocalHapticFeedback.current
    val isEnabled = rememberUpdatedState(enabled)
    return remember(threshold, show) {
        object : NestedScrollConnection {
            var pull = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (isEnabled.value && source == NestedScrollSource.UserInput && available.y > 0f && !show.value) {
                    pull += available.y
                    if (pull >= threshold) {
                        pull = 0f
                        show.value = true
                        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    }
                } else pull = 0f
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                pull = 0f
                return Velocity.Zero
            }
        }
    }
}

/** The search field revealed by [rememberPullToSearch]; focuses itself when it appears. */
@Composable
fun PullSearchField(visible: Boolean, query: String, onQuery: (String) -> Unit, placeholder: String, onClose: () -> Unit) {
    val focus = remember { FocusRequester() }
    AnimatedVisibility(visible) {
        OutlinedTextField(
            query, onQuery,
            singleLine = true,
            placeholder = { Text(placeholder) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = { IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.clear)) } },
            shape = MaterialTheme.shapes.extraLarge,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).focusRequester(focus),
        )
        // Pulled on purpose: ready to type straight away.
        LaunchedEffect(Unit) { focus.requestFocus() }
    }
}

/**
 * Columns for cover grids (playlists, albums): the user's count fills the
 * phone's short side; wider screens (landscape) fit more covers of that size.
 */
@Composable
fun coverGridColumns(
    maxWidth: androidx.compose.ui.unit.Dp,
    perRow: Int, gap: androidx.compose.ui.unit.Dp = 14.dp
): Int {
    val containerSize = LocalWindowInfo.current.containerSize
    val portraitWidth = minOf(containerSize.width, containerSize.height).dp
    val n = perRow.coerceIn(1, 6)
    val cell = (portraitWidth - 32.dp - gap * (n - 1)) / n
    return maxOf(n, ((maxWidth - 32.dp + gap) / (cell + gap)).toInt())
}
