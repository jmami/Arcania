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
import androidx.compose.material3.Icon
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
}

@Composable
fun SearchScreen(contentPadding: PaddingValues) {
    val vm = appViewModel { SearchViewModel(it) }
    val query by vm.query.collectAsState()
    val state by vm.state.collectAsState()
    val nav = LocalNavActions.current
    val player = LocalContext.current.container.player
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current

    LaunchedEffect(Unit) { if (query.isEmpty()) focus.requestFocus() }

    Column(Modifier.fillMaxSize().imePadding()) {
        TextField(
            value = query,
            onValueChange = { vm.query.value = it },
            placeholder = { Text(stringResource(R.string.search_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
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
