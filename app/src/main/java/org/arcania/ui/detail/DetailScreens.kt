package org.arcania.ui.detail

import androidx.compose.ui.graphics.compositeOver
import android.os.Build
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Close
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Switch
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import org.arcania.ui.common.Loadable
import org.arcania.ui.components.GroupDownload
import org.arcania.ui.components.rememberGroupDownload
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.arcania.AppContainer
import org.arcania.R
import org.arcania.container
import org.arcania.data.api.AlbumWithSongs
import org.arcania.data.api.ArtistInfo
import org.arcania.data.api.ArtistWithAlbums
import org.arcania.data.api.PlaylistWithSongs
import org.arcania.data.api.Song
import org.arcania.data.api.StarKind
import org.arcania.ui.common.LoadViewModel
import org.arcania.ui.common.LocalNavActions
import org.arcania.ui.common.appViewModel
import org.arcania.ui.common.formatTotal
import org.arcania.ui.components.AddToPlaylistDialog
import org.arcania.ui.components.AlbumCard
import org.arcania.ui.components.CoverArt
import org.arcania.ui.components.LoadableContent
import org.arcania.ui.components.SectionHeader
import org.arcania.ui.components.SongRow
import org.arcania.ui.components.coverUrl
import org.arcania.ui.components.rememberArtworkColor
import org.arcania.ui.theme.LocalIsDark
import org.arcania.ui.theme.ArcaniaTheme

// ---------------------------------------------------------------------------- shared header

@Composable
private fun TintedByArtwork(coverArt: String?, content: @Composable () -> Unit) {
    val color = rememberArtworkColor(coverUrl(coverArt, 800))
    ArcaniaTheme(dark = LocalIsDark.current, accent = color ?: MaterialTheme.colorScheme.primary, pureBlack = org.arcania.ui.theme.LocalPureBlack.current) {
        Surface(color = MaterialTheme.colorScheme.background) { content() }
    }
}

@Composable
private fun DetailHeader(
    coverArt: String?,
    title: String,
    subtitle: String?,
    meta: String,
    round: Boolean = false,
    placeholder: ImageVector = Icons.Rounded.Album,
    onSubtitleClick: (() -> Unit)? = null,
    /** Landscape: fills the left pane, the cover shrinks to fit and the pane scrolls if needed. */
    pane: DetailPane? = null,
    actions: @Composable () -> Unit,
) {
    val nav = LocalNavActions.current
    val bg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    org.arcania.ui.common.StatusBarColor(primary.copy(alpha = 0.25f).compositeOver(bg))
    androidx.compose.foundation.layout.BoxWithConstraints(if (pane != null) Modifier.fillMaxSize() else Modifier.fillMaxWidth()) {
        // Room left for the cover once the texts and buttons are placed (portrait: fixed size).
        val coverSize = if (pane == null) 228.dp
        else (maxHeight - 190.dp - pane.bottom).coerceIn(112.dp, minOf(228.dp, maxWidth - 96.dp))
        // Backdrop: blurred artwork (Android 12+) fading into the background.
        Box(Modifier.matchParentSize()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                CoverArt(
                    coverArt, Modifier.fillMaxSize().blur(60.dp).alpha(0.55f), size = 300,
                    shape = androidx.compose.ui.graphics.RectangleShape,
                )
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(listOf(primary.copy(alpha = 0.25f), bg.copy(alpha = 0.7f), bg))
                )
            )
        }
        Column(
            if (pane == null) Modifier.fillMaxWidth().statusBarsPadding()
            else Modifier
                .fillMaxSize()
                .verticalScroll(androidx.compose.foundation.rememberScrollState())
                .statusBarsPadding()
                .padding(bottom = pane.bottom),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = if (pane != null) Arrangement.Center else Arrangement.Top,
        ) {
            val back = @Composable { IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) } }
            val shape = if (round) CircleShape else MaterialTheme.shapes.large
            val cover = @Composable {
                CoverArt(
                    coverArt,
                    Modifier.size(coverSize).shadow(24.dp, shape, ambientColor = primary, spotColor = primary),
                    size = 800, shape = shape, placeholder = placeholder,
                )
            }
            if (pane == null) {
                Row(Modifier.fillMaxWidth().padding(4.dp)) { back() }
                cover()
                Spacer(Modifier.height(20.dp))
            } else {
                // Back button beside the cover instead of above it, to save height.
                Box(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Box(Modifier.align(Alignment.TopStart).padding(start = 4.dp)) { back() }
                    Box(Modifier.align(Alignment.Center)) { cover() }
                }
                Spacer(Modifier.height(12.dp))
            }
            Text(
                title,
                style = if (pane == null) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 24.dp),
            )
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(top = 4.dp, start = 24.dp, end = 24.dp)
                        .then(if (onSubtitleClick != null) Modifier.clickable(onClick = onSubtitleClick) else Modifier),
                )
            }
            Text(
                meta, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp),
            )
            Spacer(Modifier.height(if (pane == null) 16.dp else 12.dp))
            actions()
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** What the landscape header needs to know about its pane. */
class DetailPane(val bottom: androidx.compose.ui.unit.Dp)

/**
 * Portrait: the header scrolls away with the list. Landscape: header (cover and
 * buttons) fixed on the left, the scrollable content on the right.
 */
@Composable
private fun DetailLayout(
    contentPadding: PaddingValues,
    header: @Composable (pane: DetailPane?) -> Unit,
    content: LazyListScope.(landscape: Boolean) -> Unit,
) {
    val bottom = contentPadding.calculateBottomPadding()
    if (!org.arcania.ui.common.isLandscape()) {
        LazyColumn(contentPadding = PaddingValues(bottom = bottom + 24.dp)) {
            item { header(null) }
            content(false)
        }
        return
    }
    // The mini player only covers the list side, so the header just clears the gesture bar.
    val headerBottom = androidx.compose.foundation.layout.WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val list = org.arcania.ui.common.LANDSCAPE_LIST_FRACTION
    Row(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f - list).fillMaxHeight()) { header(DetailPane(headerBottom)) }
        LazyColumn(
            Modifier.weight(list).fillMaxHeight(),
            contentPadding = PaddingValues(
                top = androidx.compose.foundation.layout.WindowInsets.statusBars.asPaddingValues().calculateTopPadding() + 8.dp,
                bottom = bottom + 24.dp,
            ),
        ) { content(true) }
    }
}

@Composable
private fun CollectionActions(
    songs: List<Song>,
    source: String,
    starred: Boolean? = null,
    /** Playlists have their own "available offline" switch, so they hide this. */
    showDownload: Boolean = true,
    onToggleStar: (() -> Unit)? = null,
) {
    val app = LocalContext.current.container
    val queuedMsg = stringResource(R.string.added_to_queue)
    val downloadMsg = stringResource(R.string.download_queued)
    var addToPlaylist by remember { mutableStateOf(false) }
    val download = rememberGroupDownload(songs.map { it.id })
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (starred != null && onToggleStar != null) {
            FilledTonalIconButton(onClick = onToggleStar, modifier = Modifier.size(44.dp)) {
                Icon(if (starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, stringResource(R.string.favourite))
            }
        }
        if (showDownload) FilledTonalIconButton(
            onClick = {
                if (download == GroupDownload.DONE) app.downloads.remove(songs.map { it.id })
                else { app.downloads.download(songs); app.toast(downloadMsg) }
            },
            modifier = Modifier.size(44.dp),
        ) {
            Icon(
                when (download) {
                    GroupDownload.DONE -> Icons.Rounded.DownloadDone
                    GroupDownload.DOWNLOADING -> Icons.Rounded.Downloading
                    else -> Icons.Rounded.Download
                },
                stringResource(if (download == GroupDownload.DONE) R.string.remove_download else R.string.download),
                tint = if (download == GroupDownload.DONE) MaterialTheme.colorScheme.primary else LocalContentColor.current,
            )
        }
        // Keep Play in the middle: with nothing on the left, "add to playlist" moves there.
        val playlistLeft = !showDownload && starred == null
        val addToPlaylistButton = @Composable {
            FilledTonalIconButton(onClick = { addToPlaylist = true }, modifier = Modifier.size(44.dp)) {
                Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.add_to_playlist))
            }
        }
        if (playlistLeft) addToPlaylistButton()
        // Holding Play adds everything to the queue instead.
        HoldToQueuePlayButton(
            onPlay = { app.player.playSongs(songs, source = source) },
            onQueue = { app.player.addToQueue(songs); app.toast(queuedMsg) },
        )
        if (!playlistLeft) addToPlaylistButton()
        FilledTonalIconButton(
            onClick = { app.player.playSongs(songs, shuffle = true, source = source) },
            modifier = Modifier.size(44.dp),
        ) { Icon(Icons.Rounded.Shuffle, stringResource(R.string.shuffle)) }
    }
    if (addToPlaylist) AddToPlaylistDialog(songs) { addToPlaylist = false }
}

/**
 * Tap = play. Press and hold: the icon morphs into "add to queue" while a ring
 * fills inside the button; after [holdMs] the songs are queued. Letting go early cancels.
 */
@Composable
private fun HoldToQueuePlayButton(onPlay: () -> Unit, onQueue: () -> Unit, holdMs: Int = 1500) {
    val scope = rememberCoroutineScope()
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val progress = remember { androidx.compose.animation.core.Animatable(0f) }
    var holding by remember { mutableStateOf(false) }
    val playLabel = stringResource(R.string.play)
    val queueLabel = stringResource(R.string.add_to_queue)
    val container = MaterialTheme.colorScheme.primary
    val content = MaterialTheme.colorScheme.onPrimary
    val press = 220L
    Box(
        Modifier
            .size(64.dp)
            .clip(CircleShape)
            .background(container)
            .semantics {
                role = androidx.compose.ui.semantics.Role.Button
                contentDescription = playLabel
                onClick { onPlay(); true }
                onLongClick(queueLabel) { onQueue(); true }
            }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    var done = false
                    val job = scope.launch {
                        kotlinx.coroutines.delay(press)
                        holding = true
                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                        progress.animateTo(
                            1f,
                            androidx.compose.animation.core.tween((holdMs - press).toInt(), easing = androidx.compose.animation.core.LinearEasing),
                        )
                        done = true
                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.Confirm)
                        onQueue()
                    }
                    tryAwaitRelease()
                    val wasHolding = holding
                    job.cancel()
                    if (!wasHolding && !done) onPlay()
                    holding = false
                    scope.launch { progress.animateTo(0f, androidx.compose.animation.core.tween(250)) }
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.animation.AnimatedContent(
            targetState = holding,
            transitionSpec = {
                (androidx.compose.animation.fadeIn() + androidx.compose.animation.scaleIn(initialScale = 0.6f)) togetherWith
                    (androidx.compose.animation.fadeOut() + androidx.compose.animation.scaleOut(targetScale = 0.6f))
            },
            label = "holdIcon",
        ) { h ->
            if (h) Icon(Icons.AutoMirrored.Rounded.QueueMusic, null, tint = content, modifier = Modifier.size(28.dp))
            else Icon(Icons.Rounded.PlayArrow, null, tint = content, modifier = Modifier.size(34.dp))
        }
        if (progress.value > 0f) {
            androidx.compose.material3.CircularProgressIndicator(
                progress = { progress.value },
                modifier = Modifier.size(54.dp),
                color = content,
                trackColor = content.copy(alpha = 0.2f),
                strokeWidth = 3.dp,
                gapSize = 0.dp,
            )
        }
    }
}

private fun LazyListScope.trackList(songs: List<Song>, source: String, numbered: Boolean, onPlay: (Int) -> Unit) {
    val discs = songs.mapNotNull { it.discNumber }.distinct()
    val multiDisc = numbered && discs.size > 1
    var lastDisc: Int? = null
    songs.forEachIndexed { i, song ->
        if (multiDisc && song.discNumber != lastDisc) {
            lastDisc = song.discNumber
            item(key = "disc_${song.discNumber}_$i") {
                Row(Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Album, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.disc_n, song.discNumber ?: 1),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        item(key = "${song.id}_$i") {
            SongRow(
                song,
                onClick = { onPlay(i) },
                leadingNumber = if (numbered) (song.track ?: (i + 1)) else null,
                showAlbum = !numbered,
            )
        }
    }
}

// ---------------------------------------------------------------------------- album

/** Local database first; falls back to the server for albums not synced yet. */
@OptIn(ExperimentalCoroutinesApi::class)
class AlbumViewModel(private val app: AppContainer, private val id: String) : ViewModel() {
    private val retry = MutableStateFlow(0)
    val state: StateFlow<Loadable<AlbumWithSongs>> = retry.flatMapLatest {
        combine(app.library.album(id), app.library.albumSongs(id)) { a, songs ->
            a?.let {
                AlbumWithSongs(it.id, it.name, it.artist, it.artistId, it.coverArt, it.songCount, it.duration, it.year, it.genre, it.starred, songs)
            }
        }.transformLatest { local ->
            if (local != null && local.song.isNotEmpty()) emit(Loadable.Ready(local))
            else emit(runCatching { Loadable.Ready(app.api.album(id)) }.getOrElse { Loadable.Failed(it.message ?: "") })
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Loadable.Loading)

    fun reload() { retry.value++ }
}

@Composable
fun AlbumScreen(id: String, contentPadding: PaddingValues) {
    val vm = appViewModel(key = "album_$id") { AlbumViewModel(it, id) }
    val state by vm.state.collectAsState()
    val app = LocalContext.current.container
    val nav = LocalNavActions.current
    val overrides by app.starOverrides.collectAsState()

    LoadableContent(state, onRetry = vm::reload) { album ->
        TintedByArtwork(album.coverArt) {
            val starred = overrides[album.id] ?: (album.starred != null)
            DetailLayout(
                contentPadding,
                header = { pane ->
                    DetailHeader(
                        pane = pane,
                        coverArt = album.coverArt,
                        title = album.name,
                        subtitle = album.artist,
                        meta = listOfNotNull(
                            album.year?.toString(), album.genre,
                            pluralStringResource(R.plurals.n_songs, album.song.size, album.song.size), formatTotal(album.duration),
                        ).joinToString(" · "),
                        onSubtitleClick = album.artistId?.let { aid -> { nav.openArtist(aid) } },
                    ) {
                        CollectionActions(album.song, album.name, starred) {
                            app.setStarred(album.id, !starred, StarKind.ALBUM)
                        }
                    }
                },
            ) {
                trackList(album.song, album.name, numbered = true) { i ->
                    app.player.playSongs(album.song, i, source = album.name)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- artist

class ArtistViewModel(private val app: AppContainer, private val id: String) : ViewModel() {
    val artist = app.library.artist(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val albums = app.library.artistAlbums(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val top = app.library.artistTopSongs(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    private val _info = MutableStateFlow<ArtistInfo?>(null)
    val info: StateFlow<ArtistInfo?> = _info

    init {
        viewModelScope.launch { if (!app.library.filter.value.offline) _info.value = app.api.artistInfo(id) }
    }

    suspend fun allSongs(): List<Song> = app.library.artistSongs(id)
}

@Composable
fun ArtistScreen(id: String, contentPadding: PaddingValues) {
    val vm = appViewModel(key = "artist_$id") { ArtistViewModel(it, id) }
    val artist by vm.artist.collectAsState()
    val albumsState by vm.albums.collectAsState()
    val top by vm.top.collectAsState()
    val info by vm.info.collectAsState()
    val app = LocalContext.current.container
    val nav = LocalNavActions.current
    val overrides by app.starOverrides.collectAsState()

    val a = artist ?: run { org.arcania.ui.components.CenteredLoading(); return }
    val albums = albumsState.orEmpty()
    val starred = overrides[a.id] ?: (a.starred != null)
    val queuedMsg = stringResource(R.string.added_to_queue)
    TintedByArtwork(a.coverArt) {
        DetailLayout(
            contentPadding,
            header = { pane ->
                DetailHeader(
                    pane = pane,
                    coverArt = a.coverArt,
                    title = a.name,
                    subtitle = null,
                    meta = pluralStringResource(R.plurals.n_albums, albums.size, albums.size),
                    round = true,
                    placeholder = Icons.Rounded.Person,
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalIconButton(onClick = { app.setStarred(a.id, !starred, StarKind.ARTIST) }, modifier = Modifier.size(48.dp)) {
                            Icon(if (starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, stringResource(R.string.favourite))
                        }
                        // Same as albums: tap plays, hold queues all the artist's songs.
                        HoldToQueuePlayButton(
                            onPlay = {
                                if (top.isNotEmpty()) app.player.playSongs(top, source = a.name)
                                else app.appScope.launch { app.player.playSongs(vm.allSongs(), source = a.name) }
                            },
                            onQueue = {
                                app.appScope.launch {
                                    app.player.addToQueue(vm.allSongs())
                                    app.toast(queuedMsg)
                                }
                            },
                        )
                        FilledTonalIconButton(
                            onClick = { app.appScope.launch { app.player.playSongs(vm.allSongs(), shuffle = true, source = a.name) } },
                            modifier = Modifier.size(48.dp),
                        ) { Icon(Icons.Rounded.Shuffle, stringResource(R.string.shuffle)) }
                    }
                }
            },
        ) { landscape ->
            if (top.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.top_songs)) }
                itemsIndexed(top.take(5), key = { i, s -> "top_${s.id}_$i" }) { i, song ->
                    SongRow(song, onClick = { app.player.playSongs(top, i, source = a.name) })
                }
            }
            if (albums.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.albums)) }
                // The right pane of landscape is wide enough for three covers per row.
                val perRow = if (landscape) 3 else 2
                albums.chunked(perRow).forEachIndexed { row, pair ->
                    item(key = "albums_$row") {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            pair.forEach { al ->
                                Box(Modifier.weight(1f)) {
                                    AlbumCard(al, onClick = { nav.openAlbum(al.id) }, width = null, subtitle = al.year?.toString())
                                }
                            }
                            repeat(perRow - pair.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            val bio = info?.biography
                ?.let { HtmlCompat.fromHtml(it, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim() }
                ?.takeIf { it.isNotBlank() }
            if (bio != null) {
                item { SectionHeader(stringResource(R.string.about_artist)) }
                item { Biography(bio) }
            }
        }
    }
}

@Composable
private fun Biography(text: String) {
    var expanded by remember { mutableStateOf(false) }
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.padding(horizontal = 16.dp).fillMaxWidth().clickable { expanded = !expanded },
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = if (expanded) Int.MAX_VALUE else 5,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(16.dp).animateContentSize(),
        )
    }
}

// ---------------------------------------------------------------------------- playlist

class PlaylistViewModel(private val app: AppContainer, private val id: String) : ViewModel() {
    val playlist = app.library.playlist(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val songs = app.library.playlistSongs(id).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Keeps every song of the playlist downloaded, now and after future syncs. */
    fun setOffline(enabled: Boolean, songs: List<Song>) {
        app.appScope.launch {
            app.library.setPlaylistOffline(id, enabled)
            if (enabled) app.downloads.download(songs)
            else {
                val keep = app.db.playlists().offline().flatMap { app.library.playlistSongIds(it.id) }.toSet()
                app.downloads.removeNow(songs.map { it.id }.filter { it !in keep })
            }
        }
    }
}

@Composable
fun PlaylistScreen(id: String, contentPadding: PaddingValues) {
    val vm = appViewModel(key = "playlist_$id") { PlaylistViewModel(it, id) }
    val item by vm.playlist.collectAsState()
    val songsState by vm.songs.collectAsState()
    val app = LocalContext.current.container

    val pl = item ?: run { org.arcania.ui.components.CenteredLoading(); return }
    val songs = songsState.orEmpty()
    val playlist = pl.playlist
    TintedByArtwork(playlist.coverArt) {
        DetailLayout(
            contentPadding,
            header = { pane ->
                DetailHeader(
                    pane = pane,
                    coverArt = playlist.coverArt,
                    title = playlist.name,
                    subtitle = playlist.comment?.takeIf { it.isNotBlank() } ?: playlist.owner,
                    meta = listOf(pluralStringResource(R.plurals.n_songs, songs.size, songs.size), formatTotal(songs.sumOf { it.duration })).joinToString(" · "),
                    placeholder = Icons.AutoMirrored.Rounded.QueueMusic,
                ) {
                    CollectionActions(songs, playlist.name, showDownload = false)
                    Row(
                        Modifier
                            .padding(horizontal = 24.dp, vertical = 8.dp)
                            .clip(MaterialTheme.shapes.large)
                            .clickable { vm.setOffline(!pl.offline, songs) }
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.OfflinePin, null, tint = if (pl.offline) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.available_offline), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Switch(checked = pl.offline, onCheckedChange = { vm.setOffline(it, songs) })
                    }
                }
            },
        ) {
            trackList(songs, playlist.name, numbered = false) { i ->
                app.player.playSongs(songs, i, source = playlist.name)
            }
        }
    }
}

// ---------------------------------------------------------------------------- playlists list

@Composable
fun PlaylistsScreen(contentPadding: PaddingValues) {
    val app = LocalContext.current.container
    val playlists by app.library.playlists.collectAsState(null)
    val sync by app.sync.state.collectAsState()
    val settings by app.settings.settings.collectAsState()
    val nav = LocalNavActions.current
    var query by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
    val showSearch = androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    fun closeSearch() { query = ""; showSearch.value = false }
    androidx.activity.compose.BackHandler(enabled = showSearch.value) { closeSearch() }

    // Pulling the grid down while it is already at the top reveals the search field.
    val threshold = with(androidx.compose.ui.platform.LocalDensity.current) { 72.dp.toPx() }
    val pullToSearch = remember(threshold) {
        object : androidx.compose.ui.input.nestedscroll.NestedScrollConnection {
            var pull = 0f
            override fun onPostScroll(
                consumed: androidx.compose.ui.geometry.Offset,
                available: androidx.compose.ui.geometry.Offset,
                source: androidx.compose.ui.input.nestedscroll.NestedScrollSource,
            ): androidx.compose.ui.geometry.Offset {
                if (source == androidx.compose.ui.input.nestedscroll.NestedScrollSource.UserInput && available.y > 0f && !showSearch.value) {
                    pull += available.y
                    if (pull >= threshold) {
                        pull = 0f
                        showSearch.value = true
                        haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.GestureThresholdActivate)
                    }
                } else pull = 0f
                return androidx.compose.ui.geometry.Offset.Zero
            }
            override suspend fun onPreFling(available: androidx.compose.ui.unit.Velocity): androidx.compose.ui.unit.Velocity {
                pull = 0f
                return androidx.compose.ui.unit.Velocity.Zero
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.nav_playlists),
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.statusBarsPadding().padding(start = 20.dp, top = 12.dp, bottom = 8.dp),
        )
        androidx.compose.animation.AnimatedVisibility(showSearch.value) {
            androidx.compose.material3.OutlinedTextField(
                query, { query = it },
                singleLine = true,
                placeholder = { Text(stringResource(R.string.search_playlists)) },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                trailingIcon = {
                    IconButton(onClick = ::closeSearch) { Icon(Icons.Rounded.Close, stringResource(R.string.clear)) }
                },
                shape = MaterialTheme.shapes.extraLarge,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp).focusRequester(focus),
            )
            // Pulled on purpose: ready to type straight away.
            androidx.compose.runtime.LaunchedEffect(Unit) { focus.requestFocus() }
        }
        val all = playlists ?: run { org.arcania.ui.components.CenteredLoading(); return@Column }
        if (all.isEmpty()) {
            if (sync.running) org.arcania.ui.components.CenteredLoading()
            else org.arcania.ui.components.MessageBox(stringResource(R.string.empty), Icons.AutoMirrored.Rounded.QueueMusic)
            return@Column
        }
        val needle = foldForSearch(query.trim())
        val list = if (needle.isEmpty()) all else all.filter { foldForSearch(it.playlist.name).contains(needle) }
        if (list.isEmpty()) {
            org.arcania.ui.components.MessageBox(stringResource(R.string.no_results), Icons.Rounded.Search)
            return@Column
        }
        androidx.compose.foundation.layout.BoxWithConstraints(Modifier.weight(1f)) {
            // The chosen count fills the phone's short side; wider screens (landscape)
            // fit more covers of that same size instead of making them bigger.
            val config = androidx.compose.ui.platform.LocalConfiguration.current
            val portraitWidth = minOf(config.screenWidthDp, config.screenHeightDp).dp
            val gap = 14.dp
            val n = settings.playlistColumns.coerceIn(1, 6)
            val cell = (portraitWidth - 32.dp - gap * (n - 1)) / n
            val columns = maxOf(n, ((maxWidth - 32.dp + gap) / (cell + gap)).toInt())
            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(columns),
                modifier = Modifier.fillMaxSize().nestedScroll(pullToSearch),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                items(list.size, key = { list[it].playlist.id }) { i ->
                    val (p, offline) = list[i]
                    Column(
                        Modifier
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { nav.openPlaylist(p.id) }
                            .padding(bottom = 6.dp)
                    ) {
                        Box {
                            CoverArt(
                                p.coverArt, Modifier.fillMaxWidth().aspectRatio(1f), size = 400,
                                shape = MaterialTheme.shapes.medium, placeholder = Icons.AutoMirrored.Rounded.QueueMusic,
                            )
                            if (offline) {
                                Icon(
                                    Icons.Rounded.OfflinePin, stringResource(R.string.available_offline),
                                    tint = Color.White,
                                    modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp)
                                        .background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(4.dp).size(18.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(pluralStringResource(R.plurals.n_songs, p.songCount, p.songCount), formatTotal(p.duration)).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Lower-case without accents, so "cancion" finds "Canción". */
private fun foldForSearch(text: String): String =
    java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
