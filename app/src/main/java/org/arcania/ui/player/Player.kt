package org.arcania.ui.player

import android.os.Build
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.animation.Crossfade
import androidx.compose.material.icons.rounded.Person
import androidx.compose.runtime.produceState
import androidx.compose.ui.text.style.TextAlign
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.media3.common.Player
import kotlinx.coroutines.launch
import org.arcania.R
import org.arcania.container
import org.arcania.data.api.Song
import org.arcania.playback.PlayerState
import org.arcania.playback.QueueEntry
import org.arcania.playback.qid
import org.arcania.playback.toSong
import org.arcania.playback.isRadio
import org.arcania.playback.qid
import org.arcania.playback.stationName
import org.arcania.playback.isAuto
import org.arcania.playback.isPodcast
import org.arcania.playback.isYoutube
import org.arcania.playback.episodeId
import org.arcania.playback.podcastId
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material.icons.rounded.AllInclusive
import org.arcania.ui.library.StationLogo
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.material.icons.Icons
import org.arcania.ui.common.LocalSongMenu
import org.arcania.ui.common.formatDuration
import org.arcania.ui.common.formatTotal
import org.arcania.ui.components.CoverArt
import org.arcania.ui.components.PlayingIndicator
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.math.abs
import kotlin.math.roundToInt

// ============================================================================ mini player

@Composable
fun MiniPlayer(state: PlayerState, onExpand: () -> Unit, modifier: Modifier = Modifier) {
    val item = state.current ?: return
    val player = LocalContext.current.container.player
    val position by remember { player.positionFlow(500) }.collectAsState(player.currentPosition)
    val progress = if (state.durationMs > 0) (position.toFloat() / state.durationMs).coerceIn(0f, 1f) else 0f
    val primary = MaterialTheme.colorScheme.primary
    val swipe = rememberTrackSwipeState(item.qid)

    Surface(
        color = lerp(MaterialTheme.colorScheme.surfaceContainerHigh, primary, 0.12f),
        shape = MaterialTheme.shapes.large,
        shadowElevation = 8.dp,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .height(64.dp)
            .clip(MaterialTheme.shapes.large)
            .trackSwipe(swipe, state.hasNext, onNext = player::next, onPrevious = player::previousTrack)
            .clickable(onClick = onExpand),
    ) {
        Box {
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(start = 8.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Artwork stays put and cross-fades; only the text follows the swipe.
                Crossfade(item, animationSpec = tween(300), label = "miniArt") { it ->
                    if (it.isRadio) StationLogo(it.stationName.orEmpty(), playing = false, size = 48.dp)
                    else CoverArt(null, Modifier.size(48.dp), url = it.mediaMetadata.artworkUri?.toString(), shape = MaterialTheme.shapes.small)
                }
                Spacer(Modifier.width(12.dp))
                Row(
                    Modifier
                        .weight(1f)
                        .clipToBounds()
                        .graphicsLayer {
                            translationX = swipe.offset.value
                            alpha = swipe.alpha()
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        // Like the full player: a title that does not fit scrolls in a loop.
                        Text(
                            item.mediaMetadata.title?.toString().orEmpty(),
                            style = MaterialTheme.typography.titleSmall, maxLines = 1,
                            modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 2500),
                        )
                        Text(
                            item.mediaMetadata.artist?.toString() ?: if (item.isRadio) stringResource(R.string.live) else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Box(contentAlignment = Alignment.Center) {
                    if (state.isBuffering) CircularProgressIndicator(Modifier.size(40.dp), strokeWidth = 2.dp)
                    IconButton(onClick = player::togglePlay) {
                        Icon(
                            if (state.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            stringResource(R.string.play), Modifier.size(30.dp),
                        )
                    }
                }
                if (item.isPodcast) {
                    IconButton(onClick = player::seekForward) {
                        Icon(Icons.Rounded.Forward30, stringResource(R.string.seek_forward_30), Modifier.size(28.dp))
                    }
                } else {
                    IconButton(onClick = player::next, enabled = state.hasNext) {
                        Icon(Icons.Rounded.SkipNext, null, Modifier.size(28.dp))
                    }
                }
            }
            // Thin progress line hugging the bottom edge.
            Canvas(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(2.dp).padding(horizontal = 14.dp)) {
                drawRoundRect(primary.copy(alpha = 0.2f), cornerRadius = CornerRadius(2f))
                drawRoundRect(primary, size = Size(size.width * progress, size.height), cornerRadius = CornerRadius(2f))
            }
        }
    }
}

// ============================================================================ full player

@Composable
fun PlayerScreen(state: PlayerState, onCollapse: () -> Unit) {
    val item = state.current ?: run { LaunchedEffect(Unit) { onCollapse() }; return }
    val app = LocalContext.current.container
    val player = app.player
    val source by player.source.collectAsState()
    val overrides by app.starOverrides.collectAsState()
    val song = remember(item) { item.toSong() }
    val starred = overrides[song.id] ?: song.isStarred
    val menu = LocalSongMenu.current
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showSpeed by rememberSaveable { mutableStateOf(false) }
    var showTimer by rememberSaveable { mutableStateOf(false) }
    val primary = MaterialTheme.colorScheme.primary
    val artwork = item.mediaMetadata.artworkUri?.toString()
    val radio = item.isRadio
    val podcast = item.isPodcast
    val youtube = item.isYoutube
    /** A song from the server (not radio, podcast or YouTube): the only kind with lyrics, favourites, mixes… */
    val music = !radio && !podcast && !youtube
    val nav = org.arcania.ui.common.LocalNavActions.current
    var pickArtist by remember { mutableStateOf(false) }
    // Every credited artist (OpenSubsonic); falls back to the main one offline.
    val artists by produceState(
        listOfNotNull(song.artistId?.let { org.arcania.data.api.ArtistRef(it, song.artist.orEmpty()) }),
        song.id,
    ) {
        if (!music) return@produceState
        trackArtistsCache[song.id]?.let { value = it; return@produceState }
        runCatching { app.api.song(song.id)?.artists }.getOrNull()
            ?.filter { it.id.isNotBlank() }?.takeIf { it.isNotEmpty() }
            ?.let { trackArtistsCache[song.id] = it; value = it }
    }
    fun openArtist() {
        when (artists.size) {
            0 -> return
            1 -> { nav.openArtist(artists[0].id); onCollapse() }
            else -> pickArtist = true
        }
    }

    // Drag-down-to-dismiss
    var dragY by remember { mutableFloatStateOf(0f) }
    val animatedDrag by animateFloatAsState(dragY, label = "drag")
    val density = LocalDensity.current
    val dismissModifier = Modifier.pointerInput(Unit) {
        detectVerticalDragGestures(
            onDragEnd = {
                if (dragY > with(density) { 140.dp.toPx() }) onCollapse()
                dragY = 0f
            },
            onDragCancel = { dragY = 0f },
        ) { _, delta -> dragY = (dragY + delta).coerceAtLeast(0f) }
    }

    BackHandler { if (showLyrics) showLyrics = false else onCollapse() }

    val onDark = Color.White
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { translationY = animatedDrag }
            .background(Color(0xFF0B0B10))
    ) {
        // ---- backdrop
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            CoverArt(
                null, Modifier.fillMaxSize().blur(90.dp).alpha(0.75f).scale(1.3f),
                url = artwork, shape = RectangleShape, placeholder = null,
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    listOf(primary.copy(alpha = 0.35f), Color.Black.copy(alpha = 0.45f), Color.Black.copy(alpha = 0.85f))
                )
            )
        )

        // Opaque status bar strip (no backdrop showing through the clock/icons).
        Box(
            Modifier.fillMaxWidth()
                .windowInsetsTopHeight(androidx.compose.foundation.layout.WindowInsets.statusBars)
                .background(primary.copy(alpha = 0.3f).compositeOver(Color(0xFF0B0B10)))
        )
        // ---- pieces shared by the portrait and landscape layouts
        val serverUp by app.server.reachable.collectAsState()

        val topBar: @Composable () -> Unit = {
            Row(
                Modifier.fillMaxWidth().then(dismissModifier).padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onCollapse) { Icon(Icons.Rounded.KeyboardArrowDown, null, tint = onDark, modifier = Modifier.size(30.dp)) }
                // Balances the two buttons on the right so the title stays centred.
                if (music) Spacer(Modifier.size(48.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        stringResource(if (source != null) R.string.playing_from else R.string.now_playing).uppercase(),
                        style = MaterialTheme.typography.labelSmall, color = onDark.copy(alpha = 0.7f),
                        letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing * 1.5f,
                    )
                    if (source != null) {
                        Text(source!!, style = MaterialTheme.typography.labelLarge, color = onDark, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (podcast) SleepTimerButton(onDark) { showTimer = true }
                else if (!music) Spacer(Modifier.size(48.dp))
                else {
                    IconButton(onClick = { app.instantMix(song) }) {
                        Icon(Icons.Rounded.AutoAwesome, stringResource(R.string.instant_mix), tint = onDark)
                    }
                    IconButton(onClick = { menu.open(song) }) { Icon(Icons.Rounded.MoreVert, null, tint = onDark) }
                }
            }
        }

        val banner: @Composable () -> Unit = {
            androidx.compose.animation.AnimatedVisibility(!serverUp && music) {
                org.arcania.ui.components.ServerDownBanner(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp))
            }
        }

        // ---- artwork or lyrics
        val artOrLyrics: @Composable () -> Unit = {
            AnimatedContent(
                targetState = showLyrics,
                transitionSpec = { fadeIn() togetherWith fadeOut() },
                label = "art",
            ) { lyrics ->
                if (lyrics && music) LyricsView(song, Modifier.fillMaxSize(), onDark)
                else if (lyrics && podcast) EpisodeNotesView(item.episodeId, onDark)
                else ArtCarousel(state, dismissModifier)
            }
        }

        // ---- title, artist, album (centred; artist/album open their pages)
        val trackInfo: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.size(48.dp))
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        song.title, style = MaterialTheme.typography.headlineSmall, color = onDark, maxLines = 1,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE, repeatDelayMillis = 2500),
                    )
                    if (podcast) {
                        LinkText(
                            song.artist.orEmpty(), MaterialTheme.typography.titleMedium, onDark.copy(alpha = 0.9f),
                            enabled = item.podcastId != null,
                        ) { item.podcastId?.let { nav.openPodcast(it); onCollapse() } }
                    } else if (radio) {
                        Text(
                            song.artist ?: stringResource(R.string.tab_radio),
                            style = MaterialTheme.typography.bodyLarge, color = onDark.copy(alpha = 0.75f),
                            maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                        )
                    } else {
                        song.artist?.let { name ->
                            LinkText(name, MaterialTheme.typography.titleMedium, onDark.copy(alpha = 0.9f), enabled = artists.isNotEmpty(), onClick = ::openArtist)
                        }
                        song.album?.let { album ->
                            val year = song.year?.takeIf { it > 0 }
                            LinkText(
                                if (year != null) "$album · $year" else album,
                                MaterialTheme.typography.bodyMedium, onDark.copy(alpha = 0.65f),
                                enabled = song.albumId != null,
                            ) { song.albumId?.let { nav.openAlbum(it); onCollapse() } }
                        }
                    }
                }
                if (music) IconButton(onClick = { app.setStarred(song.id, !starred) }) {
                    Icon(
                        if (starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        stringResource(R.string.favourite),
                        tint = if (starred) primary else onDark,
                        modifier = Modifier.size(28.dp),
                    )
                } else Spacer(Modifier.size(48.dp))
            }
        }

        val progress: @Composable (Modifier) -> Unit = { m ->
            if (radio) LiveBar(m) else SeekBar(state.durationMs, m)
        }

        // ---- transport (smaller in landscape, where height is scarce)
        val transport: @Composable (Boolean) -> Unit = { compact ->
            val skip = if (compact) 52.dp else 64.dp
            val skipIcon = if (compact) 34.dp else 42.dp
            if (podcast) Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (compact) 2.dp else 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Podcasts: shuffle and repeat make room for back 10 s / forward 30 s.
                IconButton(onClick = player::previous) {
                    Icon(Icons.Rounded.SkipPrevious, null, tint = onDark.copy(alpha = 0.75f))
                }
                IconButton(onClick = player::seekBack, modifier = Modifier.size(skip)) {
                    Icon(Icons.Rounded.Replay10, stringResource(R.string.seek_back_10), tint = onDark, modifier = Modifier.size(skipIcon))
                }
                PlayPauseButton(state.isPlaying, state.isBuffering, player::togglePlay, size = if (compact) 64.dp else 80.dp)
                IconButton(onClick = player::seekForward, modifier = Modifier.size(skip)) {
                    Icon(Icons.Rounded.Forward30, stringResource(R.string.seek_forward_30), tint = onDark, modifier = Modifier.size(skipIcon))
                }
                IconButton(onClick = player::next, enabled = state.hasNext) {
                    Icon(Icons.Rounded.SkipNext, null, tint = onDark.copy(alpha = if (state.hasNext) 0.75f else 0.3f))
                }
            } else Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (compact) 2.dp else 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconToggleButton(checked = state.shuffle, onCheckedChange = { player.toggleShuffle() }) {
                    Icon(Icons.Rounded.Shuffle, stringResource(R.string.shuffle), tint = if (state.shuffle) primary else onDark.copy(alpha = 0.75f))
                }
                IconButton(onClick = player::previous, modifier = Modifier.size(skip)) {
                    Icon(Icons.Rounded.SkipPrevious, null, tint = onDark, modifier = Modifier.size(skipIcon))
                }
                PlayPauseButton(state.isPlaying, state.isBuffering, player::togglePlay, size = if (compact) 64.dp else 80.dp)
                IconButton(onClick = player::next, enabled = state.hasNext, modifier = Modifier.size(skip)) {
                    Icon(Icons.Rounded.SkipNext, null, tint = onDark.copy(alpha = if (state.hasNext) 1f else 0.4f), modifier = Modifier.size(skipIcon))
                }
                IconToggleButton(checked = state.repeatMode != Player.REPEAT_MODE_OFF, onCheckedChange = { player.cycleRepeat() }) {
                    Icon(
                        if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        stringResource(
                            when (state.repeatMode) {
                                Player.REPEAT_MODE_ONE -> R.string.repeat_one
                                Player.REPEAT_MODE_ALL -> R.string.repeat_all
                                else -> R.string.repeat_off
                            }
                        ),
                        tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) primary else onDark.copy(alpha = 0.75f),
                    )
                }
            }
        }

        // ---- bottom actions (format and speed side by side in landscape)
        val actions: @Composable (Boolean) -> Unit = { compact ->
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = if (compact) 4.dp else 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Both sides take the same share of the width, so the middle (speed) stays centred
                // and long labels ellipsize instead of pushing it.
                Box(Modifier.weight(1f).padding(end = 16.dp), contentAlignment = Alignment.CenterStart) {
                    if (podcast) {
                        PillButton(Icons.AutoMirrored.Rounded.Notes, stringResource(R.string.podcast_notes_short), active = showLyrics) { showLyrics = !showLyrics }
                    } else if (music) {
                        PillButton(Icons.Rounded.Lyrics, stringResource(R.string.lyrics), active = showLyrics) { showLyrics = !showLyrics }
                    }
                }
                if (podcast || youtube) {
                    SpeedChip(state.speed) { showSpeed = true }
                } else if (!radio) {
                    if (compact) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            FormatBadge(song)
                            Spacer(Modifier.width(6.dp))
                            SpeedChip(state.speed) { showSpeed = true }
                        }
                    } else {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            FormatBadge(song)
                            Spacer(Modifier.height(6.dp))
                            SpeedChip(state.speed) { showSpeed = true }
                        }
                    }
                }
                Box(Modifier.weight(1f).padding(start = 16.dp), contentAlignment = Alignment.CenterEnd) {
                    PillButton(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.queue), active = false) { showQueue = true }
                }
            }
        }

        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            if (maxWidth > maxHeight) {
                // Landscape: artwork (or lyrics) on the left, info and controls on the right.
                Row(Modifier.fillMaxSize().displayCutoutPadding()) {
                    Box(
                        // Clipped so the neighbouring covers of the carousel stay in this half.
                        Modifier.weight(0.45f).fillMaxHeight().clipToBounds(),
                        contentAlignment = Alignment.Center,
                    ) { artOrLyrics() }
                    Column(
                        Modifier.weight(0.55f).fillMaxHeight().padding(end = 8.dp, bottom = 8.dp),
                        verticalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        topBar()
                        banner()
                        trackInfo()
                        progress(Modifier.padding(horizontal = 28.dp))
                        transport(true)
                        actions(true)
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    topBar()
                    banner()
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { artOrLyrics() }
                    Spacer(Modifier.height(12.dp))
                    trackInfo()
                    Spacer(Modifier.height(12.dp))
                    progress(Modifier.padding(horizontal = 28.dp))
                    transport(false)
                    actions(false)
                    // Keep the controls off the very bottom edge.
                    Spacer(Modifier.height(40.dp))
                }
            }
        }
    }

    if (showQueue) QueueSheet(state, onDismiss = { showQueue = false })
    if (showSpeed) SpeedSheet(state.speed, onDismiss = { showSpeed = false })
    if (showTimer) SleepTimerSheet(onDismiss = { showTimer = false })
    if (pickArtist) ArtistPickerSheet(
        artists,
        onDismiss = { pickArtist = false },
        onPick = { id -> pickArtist = false; nav.openArtist(id); onCollapse() },
    )
}

/** Show notes of the playing episode, in place of the artwork. */
@Composable
private fun EpisodeNotesView(episodeId: Long?, color: Color) {
    val app = LocalContext.current.container
    val episode by remember(episodeId) {
        if (episodeId == null) kotlinx.coroutines.flow.flowOf(null) else app.podcasts.episode(episodeId)
    }.collectAsState(null)
    Box(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            episode?.let { e ->
                Text(e.episode.title, style = MaterialTheme.typography.titleMedium, color = color, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(4.dp))
                Text(
                    org.arcania.ui.podcast.formatEpisodeDate(e.episode.pubDate),
                    style = MaterialTheme.typography.labelMedium, color = color.copy(alpha = 0.6f),
                )
                Spacer(Modifier.height(12.dp))
                org.arcania.ui.podcast.EpisodeNotesText(e.episode.description, color.copy(alpha = 0.85f))
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}

/** Artists of recently shown tracks, so the picker does not refetch them. */
private val trackArtistsCache = java.util.concurrent.ConcurrentHashMap<String, List<org.arcania.data.api.ArtistRef>>()

/** Single line of text that navigates somewhere when tapped. */
@Composable
private fun LinkText(text: String, style: androidx.compose.ui.text.TextStyle, color: Color, enabled: Boolean, onClick: () -> Unit) {
    Text(
        text, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
        modifier = Modifier
            .clip(MaterialTheme.shapes.small)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

/** Lets the user choose which of a track's artists to open. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ArtistPickerSheet(artists: List<org.arcania.data.api.ArtistRef>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(
                stringResource(R.string.go_to_artist), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            artists.forEach { a ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(a.id) }.padding(horizontal = 24.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                        contentAlignment = Alignment.Center,
                    ) { Icon(Icons.Rounded.Person, null, tint = MaterialTheme.colorScheme.onSecondaryContainer) }
                    Spacer(Modifier.width(16.dp))
                    Text(a.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

private fun formatSpeed(speed: Float) = "%.2f".format(java.util.Locale.ROOT, speed).trimEnd('0').trimEnd('.').let { if ('.' in it) it else "$it.0" } + "×"

@Composable
private fun SpeedChip(speed: Float, onClick: () -> Unit) {
    val changed = kotlin.math.abs(speed - 1f) > 0.001f
    Text(
        formatSpeed(speed),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = if (changed) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.7f),
        modifier = Modifier
            .clip(CircleShape)
            .background(Color.White.copy(alpha = if (changed) 0.16f else 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 5.dp),
    )
}

/** Playback speed (handy for podcasts and audiobooks); remembered across sessions. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SpeedSheet(speed: Float, onDismiss: () -> Unit) {
    val player = LocalContext.current.container.player
    var value by remember { mutableFloatStateOf(speed) }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.playback_speed), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                Text(formatSpeed(value), style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
            }
            androidx.compose.material3.Slider(
                value = value,
                onValueChange = { value = (it * 20).roundToInt() / 20f },
                onValueChangeFinished = { player.setSpeed(value) },
                valueRange = 0.5f..2.5f,
                steps = 39,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { preset ->
                    androidx.compose.material3.FilterChip(
                        selected = kotlin.math.abs(value - preset) < 0.001f,
                        onClick = { value = preset; player.setSpeed(preset) },
                        label = { Text(formatSpeed(preset)) },
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun PlayPauseButton(playing: Boolean, buffering: Boolean, onClick: () -> Unit, size: Dp = 80.dp) {
    val corner by animateDpAsState(if (playing) size * 0.325f else size / 2, label = "corner")
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(size)
                .clip(RoundedCornerShape(corner))
                .background(Color.White)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, null,
                tint = Color(0xFF111015), modifier = Modifier.size(size * 0.55f),
            )
        }
        // Inside the button so nothing around it moves while loading.
        if (buffering) CircularProgressIndicator(Modifier.size(size * 0.85f), color = Color(0xFF111015).copy(alpha = 0.35f), strokeWidth = 3.dp)
    }
}

@Composable
private fun PillButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    val primary = MaterialTheme.colorScheme.primary
    Row(
        Modifier
            .clip(CircleShape)
            .background(if (active) primary.copy(alpha = 0.3f) else Color.White.copy(alpha = 0.1f))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun FormatBadge(song: Song) {
    val text = listOfNotNull(song.suffix?.uppercase(), song.bitRate?.let { "$it kbps" }).joinToString(" · ")
    if (text.isEmpty()) return
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White.copy(alpha = 0.6f),
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color.White.copy(alpha = 0.08f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

/** Thin, custom seek bar that grows while dragged. */
@Composable
private fun SeekBar(durationMs: Long, modifier: Modifier = Modifier) {
    val player = LocalContext.current.container.player
    val position by remember { player.positionFlow(250) }.collectAsState(player.currentPosition)
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val fraction = dragFraction ?: if (durationMs > 0) (position.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
    val thickness by animateDpAsState(if (dragFraction != null) 8.dp else 4.dp, label = "thick")

    Column(modifier) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(28.dp)
                .pointerInput(durationMs) {
                    detectTapGestures { o ->
                        if (durationMs > 0) player.seekTo((o.x / size.width * durationMs).toLong())
                    }
                }
                .pointerInput(durationMs) {
                    detectHorizontalDragGestures(
                        onDragStart = { o -> dragFraction = (o.x / size.width).coerceIn(0f, 1f) },
                        onDragEnd = {
                            dragFraction?.let { if (durationMs > 0) player.seekTo((it * durationMs).toLong()) }
                            dragFraction = null
                        },
                        onDragCancel = { dragFraction = null },
                    ) { change, _ -> dragFraction = (change.position.x / size.width).coerceIn(0f, 1f) }
                }
        ) {
            val h = thickness.toPx()
            val y = (size.height - h) / 2
            drawRoundRect(Color.White.copy(alpha = 0.2f), Offset(0f, y), Size(size.width, h), CornerRadius(h / 2))
            drawRoundRect(Color.White, Offset(0f, y), Size(size.width * fraction, h), CornerRadius(h / 2))
            drawCircle(Color.White, radius = h * 1.1f + 2.dp.toPx(), center = Offset(size.width * fraction, size.height / 2))
        }
        Row(Modifier.fillMaxWidth()) {
            val shown = dragFraction?.let { (it * durationMs).toLong() } ?: position
            Text(formatDuration(shown / 1000), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
            Spacer(Modifier.weight(1f))
            Text(
                "-" + formatDuration(((durationMs - shown).coerceAtLeast(0)) / 1000),
                style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f),
            )
        }
    }
}

/** Replaces the seek bar for live radio: a pulsing "live" badge and the listening time. */
@Composable
private fun LiveBar(modifier: Modifier = Modifier) {
    val player = LocalContext.current.container.player
    val position by remember { player.positionFlow(500) }.collectAsState(player.currentPosition)
    val pulse = rememberInfiniteTransition(label = "live")
    val alpha by pulse.animateFloat(1f, 0.3f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "dot")
    Row(modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.clip(CircleShape).background(Color(0xFFE53935).copy(alpha = 0.22f)).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).alpha(alpha).clip(CircleShape).background(Color(0xFFFF5252)))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.live).uppercase(), style = MaterialTheme.typography.labelMedium, color = Color.White, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.weight(1f))
        Text(formatDuration(position / 1000), style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.7f))
    }
}

// ============================================================================ queue

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueSheet(state: PlayerState, onDismiss: () -> Unit) {
    val player = LocalContext.current.container.player
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val listState = rememberLazyListState()
    var local by remember { mutableStateOf(state.queue) }
    var dragging by remember { mutableStateOf(false) }
    var dragFrom by remember { mutableIntStateOf(-1) }
    LaunchedEffect(state.queue) { if (!dragging) local = state.queue }
    LaunchedEffect(Unit) { listState.scrollToItem((state.queuePosition - 1).coerceAtLeast(0)) }
    // Toggling shuffle: bring the playing song to the top so it's never lost.
    var lastShuffle by remember { mutableStateOf(state.shuffle) }
    LaunchedEffect(state.shuffle, state.queuePosition) {
        if (state.shuffle != lastShuffle) {
            lastShuffle = state.shuffle
            if (state.queuePosition >= 0) listState.animateScrollToItem(state.queuePosition)
        }
    }

    // A fling that hits the top of the list must not carry on into the sheet and
    // drag it (and the player behind) down: the list keeps its leftover scroll.
    // The sheet still closes by dragging its header or tapping outside.
    val keepScroll = remember {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ) = available
            override suspend fun onPostFling(consumed: androidx.compose.ui.unit.Velocity, available: androidx.compose.ui.unit.Velocity) = available
        }
    }
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        local = local.toMutableList().apply { add(to.index, removeAt(from.index)) }
    }
    val remaining = state.queue.drop(state.queuePosition + 1)
        .sumOf { ((it.item.mediaMetadata.durationMs ?: 0L) / 1000).toInt() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheet,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        // A fixed height: a fraction of the sheet's own (changing) space feeds back
        // into its anchors, so dragging it to the top made it jitter endlessly.
        val windowHeight = with(LocalDensity.current) { androidx.compose.ui.platform.LocalWindowInfo.current.containerSize.height.toDp() }
        Column(Modifier.height(windowHeight * 0.85f)) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.queue), style = MaterialTheme.typography.titleLarge)
                    Text(
                        "${state.queuePosition + 1} / ${state.queue.size} · " + stringResource(R.string.up_next) + " " + formatTotal(remaining),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconToggleButton(state.shuffle, { player.toggleShuffle() }) {
                    Icon(Icons.Rounded.Shuffle, null, tint = if (state.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconToggleButton(state.repeatMode != Player.REPEAT_MODE_OFF, { player.cycleRepeat() }) {
                    Icon(
                        if (state.repeatMode == Player.REPEAT_MODE_ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat, null,
                        tint = if (state.repeatMode != Player.REPEAT_MODE_OFF) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = player::clearUpcoming, enabled = remaining > 0 || state.queuePosition < state.queue.lastIndex) {
                    Text(stringResource(R.string.clear_queue))
                }
            }
            HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            if (local.isEmpty()) {
                org.arcania.ui.components.MessageBox(text = stringResource(R.string.queue_empty), icon = Icons.AutoMirrored.Rounded.QueueMusic)
            }
            LazyColumn(state = listState, modifier = Modifier.weight(1f).nestedScroll(keepScroll)) {
                items(local, key = { it.key }) { entry ->
                    ReorderableItem(reorder, key = entry.key) { isDragging ->
                        val position = local.indexOfFirst { it.key == entry.key }
                        val isCurrent = entry.index == state.currentIndex
                        QueueSwipe(
                            enabled = !isCurrent && !isDragging,
                            onPlayNext = { player.playNextFromQueue(entry.item.qid) },
                            onRemove = { player.removeFromQueue(entry.item.qid) },
                        ) { swipeProgress ->
                            QueueRow(
                                entry = entry,
                                isCurrent = isCurrent,
                                played = position < state.queuePosition,
                                isPlaying = state.isPlaying,
                                elevated = isDragging,
                                canDrag = true,
                                onClick = { player.skipToQueueItem(entry.index) },
                                onRemove = { player.removeFromQueue(entry.item.qid) },
                                swipeProgress = swipeProgress,
                                handle = {
                                    Modifier.draggableHandle(
                                        onDragStarted = { dragging = true; dragFrom = local.indexOfFirst { it.key == entry.key } },
                                        onDragStopped = {
                                            val to = local.indexOfFirst { it.key == entry.key }
                                            if (dragFrom >= 0 && to >= 0) player.moveQueueItem(dragFrom, to)
                                            dragging = false
                                            dragFrom = -1
                                        },
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Swipe right: play next. Swipe left: remove from the queue.
 *
 * Nothing shows until the finger has travelled a small neutral distance; then
 * the colour and icon fade in progressively and the action is only armed past
 * the threshold. Letting go before it (or dragging back) does nothing.
 * [content] receives the progress (0..1) to dim the row's trailing controls.
 */
@Composable
private fun QueueSwipe(
    enabled: Boolean,
    onPlayNext: () -> Unit,
    onRemove: () -> Unit,
    content: @Composable (progress: () -> Float) -> Unit,
) {
    // The row is keyed by queue id and survives reorders: always call the latest callbacks.
    val playNext by androidx.compose.runtime.rememberUpdatedState(onPlayNext)
    val remove by androidx.compose.runtime.rememberUpdatedState(onRemove)
    val offset = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val density = LocalDensity.current
    val neutral = with(density) { 28.dp.toPx() }
    val threshold = with(density) { 110.dp.toPx() }
    var width by remember { mutableFloatStateOf(1f) }
    var armed by remember { mutableStateOf(false) }

    fun progress(): Float = ((kotlin.math.abs(offset.value) - neutral) / (threshold - neutral)).coerceIn(0f, 1f)

    val playColor = MaterialTheme.colorScheme.primaryContainer
    val removeColor = MaterialTheme.colorScheme.errorContainer
    val playIcon = MaterialTheme.colorScheme.onPrimaryContainer
    val removeIcon = MaterialTheme.colorScheme.onErrorContainer

    Box(
        Modifier
            .fillMaxWidth()
            .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectHorizontalDragGestures(
                    onDragEnd = {
                        val v = offset.value
                        scope.launch {
                            when {
                                v >= threshold -> {
                                    playNext()
                                    offset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f))
                                }
                                v <= -threshold -> {
                                    offset.animateTo(-width, tween(160))
                                    remove()
                                    // If the row is still there (e.g. it became the current song), bring it back.
                                    kotlinx.coroutines.delay(600)
                                    offset.animateTo(0f)
                                }
                                else -> offset.animateTo(0f, spring(dampingRatio = 0.8f, stiffness = 500f))
                            }
                            armed = false
                        }
                    },
                    onDragCancel = { scope.launch { offset.animateTo(0f) }; armed = false },
                ) { change, delta ->
                    change.consume()
                    scope.launch {
                        offset.snapTo(offset.value + delta)
                        val nowArmed = kotlin.math.abs(offset.value) >= threshold
                        if (nowArmed != armed) {
                            armed = nowArmed
                            if (nowArmed) haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureThresholdActivate)
                        }
                    }
                }
            },
    ) {
        // Background: neutral at first, then the action's colour and icon fade in.
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    val p = progress()
                    if (p > 0f) {
                        val color = if (offset.value > 0) playColor else removeColor
                        drawRect(color.copy(alpha = color.alpha * p))
                    }
                }
                .padding(horizontal = 24.dp),
        ) {
            val right = offset.value > 0
            Icon(
                if (right) org.arcania.ui.components.PlayNextIcon else Icons.Rounded.DeleteOutline,
                stringResource(if (right) R.string.play_next else R.string.remove_from_queue),
                tint = if (right) playIcon else removeIcon,
                modifier = Modifier
                    .align(if (right) Alignment.CenterStart else Alignment.CenterEnd)
                    .graphicsLayer {
                        val p = progress()
                        alpha = p
                        val s = 0.6f + 0.4f * p + if (armed) 0.15f else 0f
                        scaleX = s; scaleY = s
                    },
            )
        }
        Box(Modifier.graphicsLayer { translationX = offset.value }) {
            content { progress() }
        }
    }
}

@Composable
private fun QueueRow(
    entry: QueueEntry,
    isCurrent: Boolean,
    played: Boolean,
    isPlaying: Boolean,
    elevated: Boolean,
    canDrag: Boolean,
    onClick: () -> Unit,
    onRemove: () -> Unit,
    swipeProgress: () -> Float = { 0f },
    handle: @Composable () -> Modifier,
) {
    val m = entry.item.mediaMetadata
    // Duration and the remove button fade out while the row is swiped.
    val trailing = Modifier.graphicsLayer { alpha = 1f - swipeProgress() }
    val elevation by animateDpAsState(if (elevated) 8.dp else 0.dp, label = "elev")
    Surface(
        shadowElevation = elevation,
        color = when {
            elevated -> MaterialTheme.colorScheme.surfaceContainerHighest
            isCurrent -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f)
            else -> Color.Transparent
        },
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.clickable(onClick = onClick).padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 4.dp).alpha(if (played && !isCurrent) 0.5f else 1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (canDrag) {
                IconButton(onClick = {}, modifier = handle()) {
                    Icon(Icons.Rounded.DragHandle, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            } else Spacer(Modifier.width(16.dp))
            Box(contentAlignment = Alignment.Center) {
                if (entry.item.isRadio) StationLogo(entry.item.stationName.orEmpty(), playing = false, size = 44.dp)
                else CoverArt(null, Modifier.size(44.dp), url = m.artworkUri?.toString())
                if (isCurrent) {
                    Box(Modifier.size(44.dp).clip(MaterialTheme.shapes.small).background(Color.Black.copy(alpha = 0.45f)), contentAlignment = Alignment.Center) {
                        PlayingIndicator(isPlaying, color = Color.White)
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    m.title?.toString().orEmpty(),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Songs the queue continuation added on its own.
                    if (entry.item.isAuto) {
                        Icon(
                            Icons.Rounded.AllInclusive, stringResource(R.string.auto_added),
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(end = 4.dp).size(14.dp),
                        )
                    }
                    Text(
                        m.artist?.toString() ?: if (entry.item.isRadio) stringResource(R.string.tab_radio) else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (!entry.item.isRadio) Text(
                formatDuration((m.durationMs ?: 0L) / 1000),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = trailing,
            )
            if (!isCurrent) {
                IconButton(onClick = onRemove, modifier = trailing) { Icon(Icons.Rounded.Close, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
            } else Spacer(Modifier.width(48.dp))
        }
    }
}


// ---------------------------------------------------------------------------- sleep timer

private fun formatTimer(ms: Long): String {
    val total = (ms + 999) / 1000
    val h = total / 3600
    val m = total % 3600 / 60
    val sec = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** Top-bar button of the podcast player; shows the time left while the timer runs. */
@Composable
private fun SleepTimerButton(tint: Color, onClick: () -> Unit) {
    val remaining by LocalContext.current.container.sleepTimer.remaining.collectAsState()
    val left = remaining
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .background(if (left != null) Color.White.copy(alpha = 0.16f) else Color.Transparent)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (left == null) {
            Icon(Icons.Rounded.Bedtime, stringResource(R.string.sleep_timer), tint = tint)
        } else {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                // White like the rest of the top bar: the theme colour can vanish on the artwork backdrop.
                Icon(Icons.Rounded.Bedtime, stringResource(R.string.sleep_timer), tint = tint, modifier = Modifier.size(18.dp))
                Text(
                    formatTimer(left), color = tint, maxLines = 1, softWrap = false,
                    style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

private val TIMER_PRESETS = listOf(10, 20, 30, 60)

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SleepTimerSheet(onDismiss: () -> Unit) {
    val app = LocalContext.current.container
    val settings by app.settings.settings.collectAsState()
    val remaining by app.sleepTimer.remaining.collectAsState()
    val last = settings.sleepTimerMinutes
    var custom by remember { mutableStateOf(false) }
    var customText by remember { mutableStateOf(last.toString()) }
    val customMinutes = customText.toIntOrNull()?.takeIf { it in 1..720 }
    fun start(minutes: Int) {
        app.sleepTimer.start(minutes)
        app.appScope.launch { app.settings.setSleepTimerMinutes(minutes) }
        onDismiss()
    }
    fun label(m: Int) = if (m % 60 == 0) app.context.getString(R.string.hours_short, m / 60) else app.context.getString(R.string.minutes_short, m)

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp)) {
            Text(stringResource(R.string.sleep_timer), style = MaterialTheme.typography.titleLarge)
            val left = remaining
            if (left != null) {
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.sleep_timer_remaining, formatTimer(left)),
                    style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    listOf(5, 15).forEach { m ->
                        androidx.compose.material3.OutlinedButton(onClick = { app.sleepTimer.extend(m) }) {
                            Text(stringResource(R.string.add_minutes, m))
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    androidx.compose.material3.FilledTonalButton(onClick = { app.sleepTimer.cancel(); onDismiss() }) {
                        Text(stringResource(R.string.sleep_timer_off))
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                TIMER_PRESETS.forEach { m ->
                    androidx.compose.material3.FilterChip(
                        selected = !custom && m == last,
                        onClick = { start(m) },
                        label = { Text(label(m)) },
                    )
                }
                // The last custom length is remembered and shown on its chip.
                androidx.compose.material3.FilterChip(
                    selected = custom || last !in TIMER_PRESETS,
                    onClick = { custom = true },
                    label = {
                        Text(
                            if (last in TIMER_PRESETS) stringResource(R.string.sleep_timer_custom)
                            else stringResource(R.string.sleep_timer_custom) + " · " + label(last)
                        )
                    },
                )
            }
            androidx.compose.animation.AnimatedVisibility(custom) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.OutlinedTextField(
                        customText, { v -> customText = v.filter(Char::isDigit).take(3) },
                        label = { Text(stringResource(R.string.sleep_timer_minutes)) },
                        singleLine = true,
                        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                            keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                            imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                        ),
                        keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { customMinutes?.let(::start) }),
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(12.dp))
                    androidx.compose.material3.Button(onClick = { customMinutes?.let(::start) }, enabled = customMinutes != null) {
                        Text(stringResource(R.string.sleep_timer_start))
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.sleep_timer_hint),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SheetSwitch(stringResource(R.string.sleep_timer_auto), stringResource(R.string.sleep_timer_auto_desc), settings.sleepTimerAuto) { v ->
                app.appScope.launch { app.settings.setSleepTimerAuto(v) }
            }
            SheetSwitch(stringResource(R.string.sleep_timer_close_app), stringResource(R.string.sleep_timer_close_app_desc), settings.sleepTimerCloseApp) { v ->
                app.appScope.launch { app.settings.setSleepTimerCloseApp(v) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SheetSwitch(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable { onChange(!checked) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(12.dp))
        androidx.compose.material3.Switch(checked = checked, onCheckedChange = onChange)
    }
}
