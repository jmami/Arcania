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
import androidx.compose.ui.res.pluralStringResource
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import androidx.compose.material.icons.rounded.CloudOff
import kotlinx.coroutines.launch
import org.sinfonier.AppContainer
import org.sinfonier.R
import org.sinfonier.container
import org.sinfonier.data.api.Album
import org.sinfonier.data.AlbumOrder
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

// ---------------------------------------------------------------------------- state

enum class AlbumSort(val order: AlbumOrder, val label: Int) {
    NAME(AlbumOrder.NAME, R.string.sort_name),
    ARTIST(AlbumOrder.ARTIST, R.string.sort_artist),
    NEWEST(AlbumOrder.NEWEST, R.string.sort_newest),
    YEAR(AlbumOrder.YEAR, R.string.sort_year),
    FREQUENT(AlbumOrder.MOST_PLAYED, R.string.sort_frequent),
    RECENT(AlbumOrder.RECENT, R.string.sort_recent),
    RANDOM(AlbumOrder.RANDOM, R.string.sort_random),
}

/** Everything comes from the local database, so tabs are instant and work offline. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class LibraryViewModel(private val app: AppContainer) : ViewModel() {
    private val repo = app.library
    val sort = MutableStateFlow(AlbumSort.NAME)
    private val songLimit = MutableStateFlow(200)

    val albums: StateFlow<List<Album>?> = sort.flatMapLatest { repo.albums(it.order) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val artists: StateFlow<List<Artist>?> = repo.artists().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val songs: StateFlow<List<Song>?> = songLimit.flatMapLatest { repo.songs(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val favourites: StateFlow<List<Song>?> = repo.starredSongs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setSort(s: AlbumSort) { sort.value = s }
    fun loadMoreSongs() { if ((songs.value?.size ?: 0) >= songLimit.value) songLimit.value += 200 }
}

// ---------------------------------------------------------------------------- UI

@Composable
fun LibraryChip(modifier: Modifier = Modifier) {
    val app = LocalContext.current.container
    val settings by app.settings.settings.collectAsState()
    var open by remember { mutableStateOf(false) }
    val selected = settings.selectedFolders
    val folders by app.library.folders.collectAsState(emptyList())
    val names = folders.associate { it.id to it.name }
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
    val tabs = listOf(R.string.tab_albums, R.string.tab_artists, R.string.tab_songs, R.string.tab_favourites, R.string.tab_radio)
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
                3 -> FavouritesTab(vm, bottom)
                else -> RadioTab(bottom)
            }
        }
    }
}

@Composable
private fun AlbumsTab(vm: LibraryViewModel, bottom: androidx.compose.ui.unit.Dp) {
    val albums by vm.albums.collectAsState()
    val sort by vm.sort.collectAsState()
    val nav = LocalNavActions.current
    var menu by remember { mutableStateOf(false) }
    val list = albums ?: run { CenteredLoading(); return }

    LazyVerticalGrid(
        columns = GridCells.Adaptive(150.dp),
        state = rememberLazyGridState(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottom + 16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    pluralStringResource(R.plurals.n_albums, list.size, list.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                Box {
                    androidx.compose.material3.TextButton(onClick = { menu = true }) {
                        Icon(Icons.AutoMirrored.Rounded.Sort, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(sort.label))
                    }
                    DropdownMenu(menu, onDismissRequest = { menu = false }) {
                        AlbumSort.entries.forEach { s ->
                            DropdownMenuItem(text = { Text(stringResource(s.label)) }, onClick = { menu = false; vm.setSort(s) })
                        }
                    }
                }
            }
        }
        if (list.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { EmptyLibrary(Modifier.height(320.dp)) }
        }
        items(list.size, key = { list[it].id }) { i ->
            val album = list[i]
            AlbumCard(album, onClick = { nav.openAlbum(album.id) }, width = null)
        }
    }
}

@Composable
private fun EmptyLibrary(modifier: Modifier = Modifier) {
    val filter by LocalContext.current.container.library.filter.collectAsState()
    MessageBox(
        stringResource(if (filter.offline) R.string.nothing_offline else R.string.empty),
        if (filter.offline) Icons.Rounded.CloudOff else Icons.Rounded.LibraryMusic,
        modifier,
    )
}

@Composable
private fun ArtistsTab(vm: LibraryViewModel, bottom: androidx.compose.ui.unit.Dp) {
    val artists by vm.artists.collectAsState()
    val nav = LocalNavActions.current
    val list = artists ?: run { CenteredLoading(); return }
    if (list.isEmpty()) { EmptyLibrary(); return }
    LazyColumn(contentPadding = PaddingValues(bottom = bottom + 16.dp)) {
        items(list, key = { it.id }) { ArtistRow(it) { nav.openArtist(it.id) } }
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
    val songs by vm.songs.collectAsState()
    val app = LocalContext.current.container
    val list = rememberLazyListState()
    val items = songs ?: run { CenteredLoading(); return }
    val shouldLoad by remember {
        derivedStateOf {
            val last = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            last >= list.layoutInfo.totalItemsCount - 30
        }
    }
    LaunchedEffect(shouldLoad, items.size) { if (shouldLoad) vm.loadMoreSongs() }
    if (items.isEmpty()) { EmptyLibrary(); return }

    LazyColumn(state = list, contentPadding = PaddingValues(bottom = bottom + 16.dp)) {
        item {
            PlayShuffleRow(
                onPlay = { app.player.playSongs(items) },
                onShuffle = { app.appScope.launch { app.player.playSongs(app.library.trackMix(500), source = null) } },
            )
        }
        itemsIndexed(items, key = { i, s -> "${s.id}_$i" }) { i, song ->
            SongRow(song, onClick = { app.player.playSongs(items, i) })
        }
    }
}

@Composable
private fun FavouritesTab(vm: LibraryViewModel, bottom: androidx.compose.ui.unit.Dp) {
    val favourites by vm.favourites.collectAsState()
    val player = LocalContext.current.container.player
    val songs = favourites ?: run { CenteredLoading(); return }
    if (songs.isEmpty()) { MessageBox(stringResource(R.string.empty), Icons.Rounded.FavoriteBorder); return }
    LazyColumn(contentPadding = PaddingValues(bottom = bottom + 16.dp)) {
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
