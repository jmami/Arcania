package org.arcania.ui.player

import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import org.arcania.R
import org.arcania.container
import org.arcania.data.api.Song
import org.arcania.data.api.StructuredLyrics
import org.arcania.ui.components.MessageBox
import org.arcania.ui.theme.LyricsStyle

private val lyricsCache = LruCache<String, List<StructuredLyrics>>(64)

private sealed interface LyricsState {
    data object Loading : LyricsState
    data class Ready(val lyrics: StructuredLyrics?) : LyricsState
}

@Composable
fun LyricsView(song: Song, modifier: Modifier = Modifier, contentColor: Color = Color.White) {
    val app = LocalContext.current.container
    // Reading along: keep the screen awake while the lyrics are on screen.
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }
    val state by produceState<LyricsState>(LyricsState.Loading, song.id) {
        val cached = lyricsCache.get(song.id)
        val list = cached ?: runCatching { app.api.lyrics(song) }.getOrDefault(emptyList()).also {
            lyricsCache.put(song.id, it)
        }
        // Prefer synced lyrics when available.
        value = LyricsState.Ready(list.firstOrNull { it.synced && it.line.isNotEmpty() } ?: list.firstOrNull { it.line.isNotEmpty() })
    }

    when (val s = state) {
        LyricsState.Loading -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = contentColor, strokeWidth = 3.dp)
        }
        is LyricsState.Ready -> {
            val lyrics = s.lyrics
            when {
                lyrics == null -> MessageBox(stringResource(R.string.no_lyrics), Icons.Rounded.Lyrics, modifier)
                lyrics.synced -> SyncedLyrics(lyrics, modifier, contentColor)
                else -> PlainLyrics(lyrics, modifier, contentColor)
            }
        }
    }
}

@Composable
private fun PlainLyrics(lyrics: StructuredLyrics, modifier: Modifier, color: Color) {
    Text(
        lyrics.line.joinToString("\n") { it.value },
        style = LyricsStyle.copy(fontSize = LyricsStyle.fontSize * 0.8f, lineHeight = LyricsStyle.lineHeight * 0.85f),
        color = color.copy(alpha = 0.9f),
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 24.dp),
    )
}

@Composable
private fun SyncedLyrics(lyrics: StructuredLyrics, modifier: Modifier, color: Color) {
    val player = LocalContext.current.container.player
    val position by remember { player.positionFlow(100) }.collectAsState(player.currentPosition)
    val lines = lyrics.line
    val current by remember(lines) {
        derivedStateOf {
            val pos = position + lyrics.offset
            lines.indexOfLast { (it.start ?: 0) <= pos }
        }
    }
    val listState = rememberLazyListState()

    LaunchedEffect(current) {
        if (current < 0) return@LaunchedEffect
        val viewport = listState.layoutInfo.viewportSize.height
        val offset = -(viewport * 0.3f).toInt()
        if (listState.isScrollInProgress) return@LaunchedEffect
        listState.animateScrollToItem(current, offset)
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 40.dp, bottom = 240.dp),
    ) {
        itemsIndexed(lines) { i, line ->
            val active = i == current
            val alpha by animateFloatAsState(
                when {
                    active -> 1f
                    i < current -> 0.35f
                    else -> 0.5f
                }, label = "alpha"
            )
            val scale by animateFloatAsState(if (active) 1f else 0.94f, label = "scale")
            val tint by animateColorAsState(color, label = "color")
            Text(
                line.value.ifBlank { "♪" },
                style = LyricsStyle,
                color = tint,
                textAlign = TextAlign.Start,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { line.start?.let { player.seekTo(it - lyrics.offset) } }
                    .padding(horizontal = 28.dp, vertical = 10.dp)
                    .graphicsLayer {
                        scaleX = scale; scaleY = scale
                        transformOrigin = TransformOrigin(0f, 0.5f)
                    }
                    .alpha(alpha),
            )
        }
    }
}
