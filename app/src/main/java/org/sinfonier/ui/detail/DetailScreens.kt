package org.sinfonier.ui.detail

import android.os.Build
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.sinfonier.AppContainer
import org.sinfonier.R
import org.sinfonier.container
import org.sinfonier.data.api.AlbumWithSongs
import org.sinfonier.data.api.ArtistInfo
import org.sinfonier.data.api.ArtistWithAlbums
import org.sinfonier.data.api.PlaylistWithSongs
import org.sinfonier.data.api.Song
import org.sinfonier.data.api.StarKind
import org.sinfonier.ui.common.LoadViewModel
import org.sinfonier.ui.common.LocalNavActions
import org.sinfonier.ui.common.appViewModel
import org.sinfonier.ui.common.formatTotal
import org.sinfonier.ui.components.AddToPlaylistDialog
import org.sinfonier.ui.components.AlbumCard
import org.sinfonier.ui.components.CoverArt
import org.sinfonier.ui.components.LoadableContent
import org.sinfonier.ui.components.SectionHeader
import org.sinfonier.ui.components.SongRow
import org.sinfonier.ui.components.coverUrl
import org.sinfonier.ui.components.rememberArtworkColor
import org.sinfonier.ui.theme.LocalIsDark
import org.sinfonier.ui.theme.SinfonierTheme

// ---------------------------------------------------------------------------- shared header

@Composable
private fun TintedByArtwork(coverArt: String?, content: @Composable () -> Unit) {
    val color = rememberArtworkColor(coverUrl(coverArt, 800))
    SinfonierTheme(dark = LocalIsDark.current, accent = color ?: MaterialTheme.colorScheme.primary) {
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
    actions: @Composable () -> Unit,
) {
    val nav = LocalNavActions.current
    val bg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxWidth()) {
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
            Modifier.fillMaxWidth().statusBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(4.dp)) {
                IconButton(onClick = nav::back) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, null) }
            }
            val shape = if (round) CircleShape else MaterialTheme.shapes.large
            CoverArt(
                coverArt,
                Modifier.size(228.dp).shadow(24.dp, shape, ambientColor = primary, spotColor = primary),
                size = 800, shape = shape, placeholder = placeholder,
            )
            Spacer(Modifier.height(20.dp))
            Text(
                title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center,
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
            Spacer(Modifier.height(16.dp))
            actions()
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun CollectionActions(
    songs: List<Song>,
    source: String,
    starred: Boolean? = null,
    onToggleStar: (() -> Unit)? = null,
) {
    val app = LocalContext.current.container
    val queuedMsg = stringResource(R.string.added_to_queue)
    var addToPlaylist by remember { mutableStateOf(false) }
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (starred != null && onToggleStar != null) {
            FilledTonalIconButton(onClick = onToggleStar, modifier = Modifier.size(48.dp)) {
                Icon(if (starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, stringResource(R.string.favourite))
            }
        }
        FilledTonalIconButton(onClick = { addToPlaylist = true }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.add_to_playlist))
        }
        FilledTonalIconButton(
            onClick = { app.player.addToQueue(songs); app.toast(queuedMsg) },
            modifier = Modifier.size(48.dp),
        ) { Icon(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.add_to_queue)) }
        FilledTonalIconButton(
            onClick = { app.player.playSongs(songs, shuffle = true, source = source) },
            modifier = Modifier.size(56.dp),
        ) { Icon(Icons.Rounded.Shuffle, stringResource(R.string.shuffle)) }
        FilledIconButton(
            onClick = { app.player.playSongs(songs, source = source) },
            modifier = Modifier.size(64.dp),
            colors = IconButtonDefaults.filledIconButtonColors(),
        ) { Icon(Icons.Rounded.PlayArrow, stringResource(R.string.play), Modifier.size(34.dp)) }
    }
    if (addToPlaylist) AddToPlaylistDialog(songs) { addToPlaylist = false }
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

class AlbumViewModel(app: AppContainer, private val id: String) : LoadViewModel<AlbumWithSongs>(app) {
    init { reload() }
    override suspend fun load() = app.api.album(id)
}

@Composable
fun AlbumScreen(id: String, contentPadding: PaddingValues) {
    val vm = appViewModel(key = "album_$id") { AlbumViewModel(it, id) }
    val state by vm.state.collectAsState()
    val app = LocalContext.current.container
    val nav = LocalNavActions.current
    val overrides by app.starOverrides.collectAsState()

    LoadableContent(state, onRetry = { vm.reload() }) { album ->
        TintedByArtwork(album.coverArt) {
            val starred = overrides[album.id] ?: (album.starred != null)
            LazyColumn(contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp)) {
                item {
                    DetailHeader(
                        coverArt = album.coverArt,
                        title = album.name,
                        subtitle = album.artist,
                        meta = listOfNotNull(
                            album.year?.toString(), album.genre,
                            stringResource(R.string.n_songs, album.song.size), formatTotal(album.duration),
                        ).joinToString(" · "),
                        onSubtitleClick = album.artistId?.let { aid -> { nav.openArtist(aid) } },
                    ) {
                        CollectionActions(album.song, album.name, starred) {
                            app.overrideStar(album.id, !starred)
                            app.appScope.launch {
                                runCatching { app.api.setStarred(album.id, !starred, StarKind.ALBUM) }
                                    .onFailure { app.overrideStar(album.id, starred) }
                            }
                        }
                    }
                }
                trackList(album.song, album.name, numbered = true) { i ->
                    app.player.playSongs(album.song, i, source = album.name)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- artist

data class ArtistData(val artist: ArtistWithAlbums, val info: ArtistInfo?, val top: List<Song>)

class ArtistViewModel(app: AppContainer, private val id: String) : LoadViewModel<ArtistData>(app) {
    init { reload() }
    override suspend fun load(): ArtistData = coroutineScope {
        val artist = app.api.artist(id)
        val info = async { app.api.artistInfo(id) }
        val top = async { app.api.topSongs(artist.name, 10) }
        ArtistData(artist, info.await(), top.await())
    }

    suspend fun allSongs(): List<Song> = coroutineScope {
        val data = (state.value as? org.sinfonier.ui.common.Loadable.Ready)?.value ?: return@coroutineScope emptyList()
        data.artist.album.map { async { runCatching { app.api.album(it.id).song }.getOrDefault(emptyList()) } }
            .awaitAll().flatten()
    }
}

@Composable
fun ArtistScreen(id: String, contentPadding: PaddingValues) {
    val vm = appViewModel(key = "artist_$id") { ArtistViewModel(it, id) }
    val state by vm.state.collectAsState()
    val app = LocalContext.current.container
    val nav = LocalNavActions.current

    LoadableContent(state, onRetry = { vm.reload() }) { data ->
        val artist = data.artist
        TintedByArtwork(artist.coverArt) {
            LazyColumn(contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp)) {
                item {
                    DetailHeader(
                        coverArt = artist.coverArt,
                        title = artist.name,
                        subtitle = null,
                        meta = stringResource(R.string.n_albums, artist.album.size),
                        round = true,
                        placeholder = Icons.Rounded.Person,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            FilledTonalIconButton(
                                onClick = { app.appScope.launch { app.player.playSongs(vm.allSongs(), shuffle = true, source = artist.name) } },
                                modifier = Modifier.size(56.dp),
                            ) { Icon(Icons.Rounded.Shuffle, stringResource(R.string.shuffle)) }
                            FilledIconButton(
                                onClick = {
                                    if (data.top.isNotEmpty()) app.player.playSongs(data.top, source = artist.name)
                                    else app.appScope.launch { app.player.playSongs(vm.allSongs(), source = artist.name) }
                                },
                                modifier = Modifier.size(64.dp),
                            ) { Icon(Icons.Rounded.PlayArrow, stringResource(R.string.play), Modifier.size(34.dp)) }
                        }
                    }
                }
                if (data.top.isNotEmpty()) {
                    item { SectionHeader(stringResource(R.string.top_songs)) }
                    itemsIndexed(data.top.take(5), key = { i, s -> "top_${s.id}_$i" }) { i, song ->
                        SongRow(song, onClick = { app.player.playSongs(data.top, i, source = artist.name) })
                    }
                }
                if (artist.album.isNotEmpty()) {
                    item { SectionHeader(stringResource(R.string.albums)) }
                    val sorted = artist.album.sortedByDescending { it.year ?: 0 }
                    sorted.chunked(2).forEachIndexed { row, pair ->
                        item(key = "albums_$row") {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                pair.forEach { a ->
                                    Box(Modifier.weight(1f)) {
                                        AlbumCard(a, onClick = { nav.openAlbum(a.id) }, width = null, subtitle = a.year?.toString())
                                    }
                                }
                                if (pair.size == 1) Spacer(Modifier.weight(1f))
                            }
                        }
                    }
                }
                val bio = data.info?.biography
                    ?.let { HtmlCompat.fromHtml(it, HtmlCompat.FROM_HTML_MODE_COMPACT).toString().trim() }
                    ?.takeIf { it.isNotBlank() }
                if (bio != null) {
                    item { SectionHeader(stringResource(R.string.about_artist)) }
                    item { Biography(bio) }
                }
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

class PlaylistViewModel(app: AppContainer, private val id: String) : LoadViewModel<PlaylistWithSongs>(app) {
    init { reload() }
    override suspend fun load() = app.api.playlist(id)
}

@Composable
fun PlaylistScreen(id: String, contentPadding: PaddingValues) {
    val vm = appViewModel(key = "playlist_$id") { PlaylistViewModel(it, id) }
    val state by vm.state.collectAsState()
    val app = LocalContext.current.container

    LoadableContent(state, onRetry = { vm.reload() }) { pl ->
        TintedByArtwork(pl.coverArt) {
            LazyColumn(contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 24.dp)) {
                item {
                    DetailHeader(
                        coverArt = pl.coverArt,
                        title = pl.name,
                        subtitle = pl.comment?.takeIf { it.isNotBlank() } ?: pl.owner,
                        meta = listOf(stringResource(R.string.n_songs, pl.entry.size), formatTotal(pl.duration)).joinToString(" · "),
                        placeholder = Icons.Rounded.QueueMusic,
                    ) { CollectionActions(pl.entry, pl.name) }
                }
                trackList(pl.entry, pl.name, numbered = false) { i ->
                    app.player.playSongs(pl.entry, i, source = pl.name)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- playlists list

class PlaylistsViewModel(app: AppContainer) : LoadViewModel<List<org.sinfonier.data.api.Playlist>>(app) {
    init { reload() }
    override suspend fun load() = app.api.playlists()
}

@Composable
fun PlaylistsScreen(contentPadding: PaddingValues) {
    val vm = appViewModel { PlaylistsViewModel(it) }
    val state by vm.state.collectAsState()
    val nav = LocalNavActions.current
    Column(Modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.nav_playlists),
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.statusBarsPadding().padding(start = 20.dp, top = 12.dp, bottom = 8.dp),
        )
        LoadableContent(state, onRetry = { vm.reload() }) { playlists ->
            if (playlists.isEmpty()) {
                org.sinfonier.ui.components.MessageBox(stringResource(R.string.empty), Icons.Rounded.QueueMusic)
            } else {
                androidx.compose.foundation.lazy.grid.LazyVerticalGrid(
                    columns = androidx.compose.foundation.lazy.grid.GridCells.Adaptive(160.dp),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = contentPadding.calculateBottomPadding() + 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(playlists.size, key = { playlists[it].id }) { i ->
                        val p = playlists[i]
                        Column(
                            Modifier
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { nav.openPlaylist(p.id) }
                                .padding(bottom = 6.dp)
                        ) {
                            CoverArt(
                                p.coverArt, Modifier.fillMaxWidth().aspectRatio(1f), size = 400,
                                shape = MaterialTheme.shapes.medium, placeholder = Icons.Rounded.QueueMusic,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(p.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                listOf(stringResource(R.string.n_songs, p.songCount), formatTotal(p.duration)).joinToString(" · "),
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
}
