package org.arcania.ui.library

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
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.material.icons.rounded.Search
import org.arcania.data.db.normalizeSearch
import org.arcania.ui.components.FastScroller
import org.arcania.ui.components.PullSearchField
import org.arcania.ui.components.coverGridColumns
import org.arcania.ui.components.rememberPullToSearch
import org.arcania.ui.components.sectionLetter
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.runtime.mutableIntStateOf
import kotlinx.coroutines.launch
import org.arcania.AppContainer
import org.arcania.R
import org.arcania.container
import org.arcania.data.api.Album
import org.arcania.data.AlbumOrder
import org.arcania.data.api.Artist
import org.arcania.data.api.Song
import org.arcania.ui.common.LoadViewModel
import org.arcania.ui.common.LocalNavActions
import org.arcania.ui.common.appViewModel
import org.arcania.ui.components.AlbumCard
import org.arcania.ui.components.ArtistGridItem
import org.arcania.ui.components.CenteredLoading
import org.arcania.ui.components.LibraryPickerSheet
import org.arcania.ui.components.LoadableContent
import org.arcania.ui.components.MessageBox
import org.arcania.ui.components.SongRow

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
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class, kotlinx.coroutines.FlowPreview::class)
class LibraryViewModel(private val app: AppContainer) : ViewModel() {
    private val repo = app.library
    val sort = MutableStateFlow(AlbumSort.NAME)
    private val songLimit = MutableStateFlow(SONG_PAGE)

    /** Text of the pull-down search field of the current tab. */
    val query = MutableStateFlow("")

    val albums: StateFlow<List<Album>?> = sort.flatMapLatest { repo.albums(it.order) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val artists: StateFlow<List<Artist>?> = repo.artists().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val songs: StateFlow<List<Song>?> = songLimit.flatMapLatest { repo.songs(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    /** Every title (songs only load a page at a time), for the fast scroller. */
    val songTitles: StateFlow<List<String>?> = repo.songTitles().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)
    val favourites: StateFlow<List<Song>?> = repo.starredSongs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    /** Songs are searched in the database: the tab only holds a page of them. */
    val songResults: StateFlow<List<Song>?> = query.debounce(200).map { it.trim() }.distinctUntilChanged()
        .flatMapLatest { q -> if (q.isEmpty()) flowOf(null) else repo.searchSongs(q, 500) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun setSort(s: AlbumSort) { sort.value = s }
    fun loadMoreSongs() { if ((songs.value?.size ?: 0) >= songLimit.value) songLimit.value += SONG_PAGE }

    /** Loads songs up to [index] (plus a page) and waits until they are there. */
    suspend fun ensureSongs(index: Int) {
        val needed = (index / SONG_PAGE + 2) * SONG_PAGE
        if (songLimit.value < needed) songLimit.value = needed
        songs.first { (it?.size ?: 0) > index }
    }

    private companion object { const val SONG_PAGE = 200 }
}

/** Accent-free match of [needle] (already normalised) against any of [fields]. */
private fun matches(needle: String, vararg fields: String?) =
    needle.isEmpty() || fields.any { it != null && normalizeSearch(it).contains(needle) }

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
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf(R.string.tab_albums, R.string.tab_artists, R.string.tab_songs, R.string.tab_favourites, R.string.tab_radio)
    val bottom = contentPadding.calculateBottomPadding()
    val query by vm.query.collectAsState()
    val showSearch = rememberSaveable { mutableStateOf(false) }
    fun closeSearch() { vm.query.value = ""; showSearch.value = false }
    androidx.activity.compose.BackHandler(enabled = showSearch.value) { closeSearch() }
    // The radio tab has its own list and actions.
    val pullToSearch = rememberPullToSearch(showSearch, enabled = tab != 4)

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
                    onClick = { if (tab != i) closeSearch(); tab = i },
                    text = { Text(stringResource(label)) },
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val placeholder = when (tab) {
            0 -> R.string.search_albums
            1 -> R.string.search_artists
            2 -> R.string.search_songs
            else -> R.string.search_favourites
        }
        PullSearchField(showSearch.value && tab != 4, query, { vm.query.value = it }, stringResource(placeholder), ::closeSearch)
        val needle = normalizeSearch(query.trim())
        Box(Modifier.weight(1f)) {
            when (tab) {
                0 -> AlbumsTab(vm, bottom, needle, pullToSearch)
                1 -> ArtistsTab(vm, bottom, needle, pullToSearch)
                2 -> SongsTab(vm, bottom, needle, pullToSearch)
                3 -> FavouritesTab(vm, bottom, needle, pullToSearch)
                else -> RadioTab(bottom)
            }
        }
    }
}

@Composable
private fun NoResults() = MessageBox(text = stringResource(R.string.no_results), icon = Icons.Rounded.Search)

/** Fast scroller over a grid or list whose first [headers] items are not part of the indexed list. */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.GridScroller(
    state: LazyGridState, count: Int, headers: Int, bottom: androidx.compose.ui.unit.Dp, label: (Int) -> String,
) {
    val first by remember { derivedStateOf { (state.firstVisibleItemIndex - headers).coerceAtLeast(0) } }
    FastScroller(
        itemCount = count, firstVisible = first, scrolling = state.isScrollInProgress, label = label,
        onJump = { state.scrollToItem(it + headers) },
        modifier = Modifier.align(Alignment.TopEnd), bottomPadding = bottom + 16.dp,
    )
}

@Composable
private fun androidx.compose.foundation.layout.BoxScope.ListScroller(
    state: LazyListState, count: Int, headers: Int, bottom: androidx.compose.ui.unit.Dp,
    label: (Int) -> String, beforeJump: suspend (Int) -> Unit = {},
) {
    val first by remember { derivedStateOf { (state.firstVisibleItemIndex - headers).coerceAtLeast(0) } }
    FastScroller(
        itemCount = count, firstVisible = first, scrolling = state.isScrollInProgress, label = label,
        onJump = { i ->
            beforeJump(i)
            // Items loaded by beforeJump appear after the next composition; scrolling earlier would stop at the old end.
            kotlinx.coroutines.withTimeoutOrNull(2000) {
                androidx.compose.runtime.snapshotFlow { state.layoutInfo.totalItemsCount }.first { it > i + headers }
            }
            state.scrollToItem(i + headers)
        },
        modifier = Modifier.align(Alignment.TopEnd), bottomPadding = bottom + 16.dp,
    )
}

@Composable
private fun AlbumsTab(vm: LibraryViewModel, bottom: androidx.compose.ui.unit.Dp, needle: String, pull: NestedScrollConnection) {
    val albums by vm.albums.collectAsState()
    val sort by vm.sort.collectAsState()
    val settings by LocalContext.current.container.settings.settings.collectAsState()
    val nav = LocalNavActions.current
    var menu by remember { mutableStateOf(false) }
    val all = albums ?: run { CenteredLoading(); return }
    val list = remember(all, needle) { if (needle.isEmpty()) all else all.filter { matches(needle, it.name, it.artist) } }
    val state = rememberLazyGridState()
    LaunchedEffect(needle, sort) { state.scrollToItem(0) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(coverGridColumns(maxWidth, settings.playlistColumns)),
            state = state,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottom + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize().nestedScroll(pull),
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
                item(span = { GridItemSpan(maxLineSpan) }) {
                    if (needle.isEmpty()) EmptyLibrary(Modifier.height(320.dp)) else NoResults()
                }
            }
            items(list.size, key = { list[it].id }) { i ->
                val album = list[i]
                AlbumCard(album, onClick = { nav.openAlbum(album.id) }, width = null)
            }
        }
        // Letters only mean something when sorted by a name; by year the bubble shows the year.
        val label: ((Int) -> String)? = when (sort) {
            AlbumSort.NAME -> { i -> sectionLetter(list[i].name) }
            AlbumSort.ARTIST -> { i -> sectionLetter(list[i].artist) }
            AlbumSort.YEAR -> { i -> list[i].year?.takeIf { it > 0 }?.toString() ?: "#" }
            else -> null
        }
        if (label != null) GridScroller(state, list.size, headers = 1, bottom = bottom, label = label)
    }
}

@Composable
private fun EmptyLibrary(modifier: Modifier = Modifier) {
    val filter by LocalContext.current.container.library.filter.collectAsState()
    MessageBox(
        modifier,
        stringResource(if (filter.offline) R.string.nothing_offline else R.string.empty),
        if (filter.offline) Icons.Rounded.CloudOff else Icons.Rounded.LibraryMusic,

    )
}

@Composable
private fun ArtistsTab(vm: LibraryViewModel, bottom: androidx.compose.ui.unit.Dp, needle: String, pull: NestedScrollConnection) {
    val artists by vm.artists.collectAsState()
    val nav = LocalNavActions.current
    val all = artists ?: run { CenteredLoading(); return }
    if (all.isEmpty()) { EmptyLibrary(); return }
    val list = remember(all, needle) { if (needle.isEmpty()) all else all.filter { matches(needle, it.name) } }
    if (list.isEmpty()) { NoResults(); return }
    val state = rememberLazyGridState()
    LaunchedEffect(needle) { state.scrollToItem(0) }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Three round portraits per row in portrait, more when there is room.
        LazyVerticalGrid(
            columns = GridCells.Fixed(coverGridColumns(maxWidth, 3)),
            state = state,
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottom + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize().nestedScroll(pull),
        ) {
            items(list.size, key = { list[it].id }) { i ->
                val artist = list[i]
                ArtistGridItem(artist) { nav.openArtist(artist.id) }
            }
        }
        GridScroller(state, list.size, headers = 0, bottom = bottom, label = { sectionLetter(list[it].name) })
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
private fun SongsTab(vm: LibraryViewModel, bottom: androidx.compose.ui.unit.Dp, needle: String, pull: NestedScrollConnection) {
    if (needle.isNotEmpty()) { SongResults(vm, bottom, pull); return }
    val songs by vm.songs.collectAsState()
    val titles by vm.songTitles.collectAsState()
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

    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = list, contentPadding = PaddingValues(bottom = bottom + 16.dp), modifier = Modifier.fillMaxSize().nestedScroll(pull)) {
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
        // Songs load a page at a time: the titles place the letters, a jump loads up to its target first.
        titles?.let { t ->
            ListScroller(
                list, t.size, headers = 1, bottom = bottom,
                label = { sectionLetter(t.getOrNull(it)) },
                beforeJump = { vm.ensureSongs(it.coerceAtMost(t.size - 1)) },
            )
        }
    }
}

@Composable
private fun SongResults(vm: LibraryViewModel, bottom: androidx.compose.ui.unit.Dp, pull: NestedScrollConnection) {
    val results by vm.songResults.collectAsState()
    val player = LocalContext.current.container.player
    val songs = results ?: run { CenteredLoading(); return }
    if (songs.isEmpty()) { NoResults(); return }
    LazyColumn(contentPadding = PaddingValues(bottom = bottom + 16.dp), modifier = Modifier.fillMaxSize().nestedScroll(pull)) {
        itemsIndexed(songs, key = { i, s -> "${s.id}_$i" }) { i, song ->
            SongRow(song, onClick = { player.playSongs(songs, i) })
        }
    }
}

@Composable
private fun FavouritesTab(vm: LibraryViewModel, bottom: androidx.compose.ui.unit.Dp, needle: String, pull: NestedScrollConnection) {
    val favourites by vm.favourites.collectAsState()
    val player = LocalContext.current.container.player
    val all = favourites ?: run { CenteredLoading(); return }
    if (all.isEmpty()) { MessageBox(text = stringResource(R.string.empty), icon =  Icons.Rounded.FavoriteBorder); return }
    val songs = remember(all, needle) { if (needle.isEmpty()) all else all.filter { matches(needle, it.title, it.artist, it.album) } }
    if (songs.isEmpty()) { NoResults(); return }
    val state = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(state = state, contentPadding = PaddingValues(bottom = bottom + 16.dp), modifier = Modifier.fillMaxSize().nestedScroll(pull)) {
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
        ListScroller(state, songs.size, headers = 1, bottom = bottom, label = { sectionLetter(songs[it].title) })
    }
}
