package org.arcania.ui.search

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.CancellationException
import org.arcania.data.youtube.YouTubeVideo
import org.arcania.ui.common.Loadable
import org.arcania.ui.common.formatDuration
import org.arcania.ui.components.CoverArt
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import org.arcania.AppContainer
import org.arcania.R
import org.arcania.container
import org.arcania.data.api.SearchResult
import org.arcania.ui.common.LocalNavActions
import org.arcania.ui.common.appViewModel
import org.arcania.ui.components.AlbumCard
import org.arcania.ui.components.ArtistBubble
import org.arcania.ui.components.MessageBox
import org.arcania.ui.components.SectionHeader
import org.arcania.ui.components.SongRow

data class SearchState(val loading: Boolean = false, val result: SearchResult? = null, val error: String? = null)

/** Searches the local database: instant results, also offline. */
@OptIn(FlowPreview::class, kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class SearchViewModel(private val app: AppContainer) : ViewModel() {
    val query = MutableStateFlow("")
    val state: StateFlow<SearchState> = query.debounce(150).map { it.trim() }.distinctUntilChanged().flatMapLatest { q ->
        if (q.isEmpty()) flowOf(SearchState())
        else combine(app.library.searchArtists(q), app.library.searchAlbums(q), app.library.searchSongs(q)) { ar, al, so ->
            SearchState(result = SearchResult(ar, al, so))
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SearchState())

    /** Search YouTube instead of the library (audio only; works without the server). */
    val youtube = MutableStateFlow(false)

    val youtubeResults: StateFlow<Loadable<List<YouTubeVideo>>> =
        combine(query.debounce(500).map { it.trim() }.distinctUntilChanged(), youtube) { q, on -> q to on }
            .flatMapLatest { (q, on) ->
                if (!on || q.isEmpty()) flowOf(Loadable.Ready(emptyList()))
                else kotlinx.coroutines.flow.flow {
                    emit(Loadable.Loading)
                    emit(
                        try {
                            Loadable.Ready(app.youtube.search(q))
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            Loadable.Failed(e.message ?: e.javaClass.simpleName)
                        }
                    )
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), Loadable.Ready(emptyList()))
}

@Composable
fun SearchScreen(contentPadding: PaddingValues) {
    val vm = appViewModel { SearchViewModel(it) }
    val query by vm.query.collectAsState()
    val state by vm.state.collectAsState()
    val youtube by vm.youtube.collectAsState()
    val nav = LocalNavActions.current
    val player = LocalContext.current.container.player
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }

    Column(Modifier.fillMaxSize().imePadding()) {
        TextField(
            value = query,
            onValueChange = { vm.query.value = it },
            placeholder = { Text(stringResource(if (youtube) R.string.search_youtube_hint else R.string.search_hint)) },
            leadingIcon = { Icon(if (youtube) Icons.Rounded.SmartDisplay else Icons.Rounded.Search, null) },
            trailingIcon = {
                if (query.isNotEmpty()) IconButton(onClick = { vm.query.value = "" }) { Icon(Icons.Rounded.Close, null) }
            },
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
            shape = MaterialTheme.shapes.extraLarge,
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            ),
            modifier = Modifier
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .fillMaxWidth()
                .focusRequester(focus),
        )
        // Library or YouTube.
        Row(
            Modifier
                .fillMaxWidth()
                .clickable { vm.youtube.value = !youtube }
                .padding(horizontal = 20.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Rounded.SmartDisplay, null, tint = if (youtube) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Text(stringResource(R.string.search_youtube), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Switch(youtube, { vm.youtube.value = it })
        }
        if (youtube) {
            YouTubeResults(vm, query, contentPadding.calculateBottomPadding())
            return@Column
        }
        // The library filter also applies to search: make it visible here.
        val app = LocalContext.current.container
        val filter by app.library.filter.collectAsState()
        if (!filter.all) {
            org.arcania.ui.library.LibraryChip(Modifier.padding(start = 16.dp, bottom = 4.dp))
        }
        if (state.loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp))

        val result = state.result
        when {
            query.isBlank() -> MessageBox(text = stringResource(R.string.search_empty), icon = Icons.Rounded.Search)
            result == null -> Unit
            result.song.isEmpty() && result.album.isEmpty() && result.artist.isEmpty() ->
                MessageBox(
                    text = stringResource(if (filter.all) R.string.no_results else R.string.no_results_filtered),
                    icon = Icons.Rounded.SearchOff,
                ) {
                    if (!filter.all) {
                        androidx.compose.material3.FilledTonalButton(onClick = {
                            app.appScope.launch { app.settings.setSelectedFolders(emptySet()) }
                        }) { Text(stringResource(R.string.search_all_libraries)) }
                    } else {
                        FilledTonalButton(onClick = { vm.youtube.value = true }) { Text(stringResource(R.string.search_youtube_hint)) }
                    }
                }
            else -> LazyColumn(contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp)) {
                if (result.artist.isNotEmpty()) {
                    item { SectionHeader(stringResource(R.string.artists)) }
                    item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 12.dp)) {
                            items(result.artist, key = { it.id }) { ArtistBubble(it) { nav.openArtist(it.id) } }
                        }
                    }
                }
                if (result.album.isNotEmpty()) {
                    item { SectionHeader(stringResource(R.string.albums)) }
                    item {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            items(result.album, key = { it.id }) { AlbumCard(it, onClick = { nav.openAlbum(it.id) }, width = 140.dp) }
                        }
                    }
                }
                if (result.song.isNotEmpty()) {
                    item { SectionHeader(stringResource(R.string.songs)) }
                    itemsIndexed(result.song, key = { i, s -> "${s.id}_$i" }) { i, song ->
                        SongRow(song, onClick = { player.playSongs(result.song, i) })
                    }
                }
            }
        }
    }
}

@Composable
private fun YouTubeResults(vm: SearchViewModel, query: String, bottom: androidx.compose.ui.unit.Dp) {
    val state by vm.youtubeResults.collectAsState()
    val player = LocalContext.current.container.player
    when (val s = state) {
        Loadable.Loading -> LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
        is Loadable.Failed -> MessageBox(text = stringResource(R.string.error_generic) + "\n" + s.message, icon = Icons.Rounded.SearchOff)
        is Loadable.Ready -> when {
            query.isBlank() -> MessageBox(text = stringResource(R.string.search_youtube_empty), icon = Icons.Rounded.SmartDisplay)
            s.value.isEmpty() -> MessageBox(text = stringResource(R.string.no_results), icon = Icons.Rounded.SearchOff)
            else -> LazyColumn(contentPadding = PaddingValues(bottom = bottom + 16.dp)) {
                itemsIndexed(s.value, key = { i, v -> "${v.id}_$i" }) { i, video ->
                    YouTubeRow(video) { player.playYoutube(s.value, i, source = "YouTube") }
                }
            }
        }
    }
}

@Composable
private fun YouTubeRow(video: YouTubeVideo, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArt(null, Modifier.size(width = 96.dp, height = 54.dp), url = video.thumbnailUrl)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(video.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val details = listOfNotNull(video.channel, video.durationSec.takeIf { it > 0 }?.let { formatDuration(it.toLong()) })
            if (details.isNotEmpty()) Text(
                details.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
