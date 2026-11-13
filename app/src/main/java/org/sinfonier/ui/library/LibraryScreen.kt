package org.sinfonier.ui.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Sort
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.sinfonier.AppContainer
import org.sinfonier.R
import org.sinfonier.container
import org.sinfonier.data.api.Album
import org.sinfonier.data.api.AlbumListType
import org.sinfonier.data.api.Artist
import org.sinfonier.data.api.Song
import org.sinfonier.ui.common.LoadViewModel
import org.sinfonier.ui.common.LocalNavActions
import org.sinfonier.ui.common.appViewModel
import org.sinfonier.ui.components.AlbumCard
import org.sinfonier.ui.components.ArtistRow
import org.sinfonier.ui.components.CenteredLoading
import org.sinfonier.ui.components.LibraryPickerSheet
import org.sinfonier.ui.components.LoadableContent
import org.sinfonier.ui.components.MessageBox
import org.sinfonier.ui.components.SongRow

// ---------------------------------------------------------------------------- paging

data class PagedState<T>(
    val items: List<T> = emptyList(),
    val loading: Boolean = false,
    val endReached: Boolean = false,
    val error: String? = null,
)

/** Simple offset-based pager used by the album grid and the song list. */
class Pager<T>(
    private val scope: kotlinx.coroutines.CoroutineScope,
    private val pageSize: Int,
    private val fetch: suspend (offset: Int, size: Int) -> List<T>,
) {
    private val _state = MutableStateFlow(PagedState<T>())
    val state: StateFlow<PagedState<T>> = _state
    private var job: Job? = null

    fun reset() {
        job?.cancel()
        _state.value = PagedState()
        loadMore()
    }

    fun loadMore() {
        val s = _state.value
        if (s.loading || s.endReached) return
        _state.update { it.copy(loading = true, error = null) }
        job = scope.launch {
            runCatching { fetch(s.items.size, pageSize) }
                .onSuccess { page ->
                    _state.update { it.copy(items = it.items + page, loading = false, endReached = page.size < pageSize) }
                }
                .onFailure { e ->
                    if (e is kotlinx.coroutines.CancellationException) throw e
                    _state.update { it.copy(loading = false, error = e.message ?: "Error") }
                }
        }
    }
}

enum class AlbumSort(val type: AlbumListType, val label: Int) {
    NAME(AlbumListType.BY_NAME, R.string.sort_name),
    ARTIST(AlbumListType.BY_ARTIST, R.string.sort_artist),
    NEWEST(AlbumListType.NEWEST, R.string.sort_newest),
    YEAR(AlbumListType.BY_YEAR, R.string.sort_year),
    FREQUENT(AlbumListType.FREQUENT, R.string.sort_frequent),
    RANDOM(AlbumListType.RANDOM, R.string.sort_random),
}

class LibraryViewModel(private val app: AppContainer) : ViewModel() {
    var sort = MutableStateFlow(AlbumSort.NAME)
        private set

    val albums = Pager(viewModelScope, 60) { offset, size -> app.api.albumList(sort.value.type, size, offset) }
    val songs = Pager(viewModelScope, 100) { offset, size -> app.api.songs(offset, size) }

    val artists = object : LoadViewModel<List<Artist>>(app) {
        override suspend fun load() = app.api.artists()
    }
    val favourites = object : LoadViewModel<List<Song>>(app) {
        override suspend fun load() = app.api.starred().song
    }

    init {
        albums.reset(); songs.reset(); artists.reload(); favourites.reload()
        viewModelScope.launch {
            app.settings.settings.map { it.selectedFolders }.distinctUntilChanged().drop(1).collect {
                albums.reset(); songs.reset(); artists.reload(); favourites.reload()
            }
        }
    }

    fun setSort(s: AlbumSort) {
        if (sort.value == s) return
        sort.value = s
        albums.reset()
    }
}

// ---------------------------------------------------------------------------- UI

@Composable
fun LibraryChip(modifier: Modifier = Modifier) {
    val app = LocalContext.current.container
    val settings by app.settings.settings.collectAsState()
    var open by remember { mutableStateOf(false) }
    val selected = settings.selectedFolders
    val names by androidx.compose.runtime.produceState(emptyMap<String, String>(), settings.credentials) {
        value = runCatching { app.api.musicFolders().associate { it.id to (it.name ?: it.id) } }.getOrDefault(emptyMap())
    }
    AssistChip(
        onClick = { open = true },
        label = {
            Text(
                if (selected.isEmpty()) stringResource(R.string.libraries_all)
                else if (selected.size == 1) names[selected.first()] ?: (stringResource(R.string.libraries) + " · 1")
                else stringResource(R.string.libraries_n, selected.size)
            )
        },
        leadingIcon = { Icon(Icons.Rounded.LibraryMusic, null, Modifier.size(18.dp)) },
        trailingIcon = { Icon(Icons.Rounded.ExpandMore, null, Modifier.size(18.dp)) },
        shape = MaterialTheme.shapes.large,
        colors = AssistChipDefaults.assistChipColors(
            containerColor = if (selected.isEmpty()) Color.Transparent else MaterialTheme.colorScheme.secondaryContainer,
            leadingIconContentColor = MaterialTheme.colorScheme.primary,
        ),
        modifier = modifier,
    )
    if (open) LibraryPickerSheet(onDismiss = { open = false })
}

@Composable
fun LibraryScreen(contentPadding: PaddingValues) {
    val vm = appViewModel { LibraryViewModel(it) }
    var tab by rememberSaveable { mutableStateOf(0) }
    val tabs = listOf(R.string.tab_albums, R.string.tab_artists, R.string.tab_songs, R.string.tab_favourites)
    val bottom = contentPadding.calculateBottomPadding()

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.statusBarsPadding().padding(start = 20.dp, end = 12.dp, top = 12.dp).fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(stringResource(R.string.nav_library), style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
            LibraryChip()
        }
        PrimaryScrollableTabRow(
            selectedTabIndex = tab,
            edgePadding = 12.dp,
            containerColor = Color.Transparent,
            divider = {},
        ) {
            tabs.forEachIndexed { i, label ->
                Tab(
                    selected = tab == i,
                    onClick = { tab = i },
                    text = { Text(stringResource(label)) },
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> AlbumsTab(vm, bottom)
                1 -> ArtistsTab(vm, bottom)
                2 -> SongsTab(vm, bottom)
                else -> FavouritesTab(vm, bottom)
            }
        }
    }
}

@Composable
private fun AlbumsTab(vm: LibraryViewModel, bottom: androidx.compose.ui.unit.Dp) {
    val state by vm.albums.state.collectAsState()
    val sort by vm.sort.collectAsState()
    val nav = LocalNavActions.current
    val grid = rememberLazyGridState()
    var menu by remember { mutableStateOf(false) }

    val shouldLoad by remember {
        derivedStateOf {
            val last = grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= grid.layoutInfo.totalItemsCount - 12
        }
    }
    LaunchedEffect(shouldLoad, state.items.size) { if (shouldLoad) vm.albums.loadMore() }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        state = grid,
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottom + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Spacer(Modifier.weight(1f))
                Box {
                    androidx.compose.material3.TextButton(onClick = { menu = true }) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(sort.label))
                    }
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        AlbumSort.entries.forEach { s ->
                            DropdownMenuItem(
                                text = { Text(stringResource(s.label)) },
                                onClick = { menu = false; vm.setSort(s) },
                            )
                        }
                    }
                }
            }
        }
        itemsIndexed(state.items, key = { i, a -> "${a.id}_$i" }) { _, album ->
            AlbumCard(album, onClick = { nav.openAlbum(album.id) }, width = null)
        }
        footer(state.loading, state.items.isEmpty() && state.endReached, state.error, vm.albums::loadMore)
    }
}

private fun androidx.compose.foundation.lazy.grid.LazyGridScope.footer(
    loading: Boolean, empty: Boolean, error: String?, retry: () -> Unit,
) {
    item(span = { GridItemSpan(maxLineSpan) }) {
        when {
            loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            }
            error != null -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) {
                androidx.compose.material3.TextButton(onClick = retry) { Text(stringResource(R.string.retry)) }
            }
            empty -> MessageBox(stringResource(R.string.empty), modifier = Modifier.height(300.dp))
        }
    }
}

@Composable
private fun ArtistsTab(vm: LibraryViewModel, bottom: androidx.compose.ui.unit.Dp) {
    val state by vm.artists.state.collectAsState()
    val nav = LocalNavActions.current
    LoadableContent(state, onRetry = { vm.artists.reload() }) { artists ->
        if (artists.isEmpty()) MessageBox(stringResource(R.string.empty))
        else LazyColumn(contentPadding = PaddingValues(bottom = bottom + 16.dp)) {
            items(artists, key = { it.id }) { ArtistRow(it) { nav.openArtist(it.id) } }
        }
    }
}

@Composable
private fun PlayShuffleRow(onPlay: () -> Unit, onShuffle: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        FilledTonalButton(onClick = onPlay, modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.medium) {
            Icon(Icons.Rounded.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.play))
        }
        FilledTonalButton(onClick = onShuffle, modifier = Modifier.weight(1f), shape = MaterialTheme.shapes.medium) {
            Icon(Icons.Rounded.Shuffle, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.shuffle))
        }
    }
}

@Composable
private fun SongsTab(vm: LibraryViewModel, bottom: androidx.compose.ui.unit.Dp) {
    val state by vm.songs.state.collectAsState()
    val player = LocalContext.current.container.player
    val list = rememberLazyListState()
    val shouldLoad by remember {
        derivedStateOf {
            val last = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= list.layoutInfo.totalItemsCount - 20
        }
    }
    LaunchedEffect(shouldLoad, state.items.size) { if (shouldLoad) vm.songs.loadMore() }

    if (state.items.isEmpty() && state.loading) { CenteredLoading(); return }
    if (state.items.isEmpty() && state.endReached) { MessageBox(stringResource(R.string.empty)); return }

    LazyColumn(state = list, contentPadding = PaddingValues(bottom = bottom + 16.dp)) {
        item {
            PlayShuffleRow(
                onPlay = { player.playSongs(state.items) },
                onShuffle = { player.playSongs(state.items, shuffle = true) },
            )
        }
        itemsIndexed(state.items, key = { i, s -> "${s.id}_$i" }) { i, song ->
            SongRow(song, onClick = { player.playSongs(state.items, i) })
        }
        if (state.loading) item {
            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
            }
        }
    }
}

@Composable
private fun FavouritesTab(vm: LibraryViewModel, bottom: androidx.compose.ui.unit.Dp) {
    val state by vm.favourites.state.collectAsState()
    val player = LocalContext.current.container.player
    LoadableContent(state, onRetry = { vm.favourites.reload() }) { songs ->
        if (songs.isEmpty()) MessageBox(stringResource(R.string.empty), Icons.Rounded.FavoriteBorder)
        else LazyColumn(contentPadding = PaddingValues(bottom = bottom + 16.dp)) {
            item {
                PlayShuffleRow(
                    onPlay = { player.playSongs(songs) },
                    onShuffle = { player.playSongs(songs, shuffle = true) },
                )
            }
            itemsIndexed(songs, key = { i, s -> "${s.id}_$i" }) { i, song ->
                SongRow(song, onClick = { player.playSongs(songs, i) })
            }
        }
    }
}

