package org.sinfonier.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.sinfonier.AppContainer
import org.sinfonier.R
import org.sinfonier.container
import org.sinfonier.data.api.Album
import org.sinfonier.data.api.AlbumListType
import org.sinfonier.data.api.Artist
import org.sinfonier.ui.common.LoadViewModel
import org.sinfonier.ui.common.Loadable
import org.sinfonier.ui.common.LocalNavActions
import org.sinfonier.ui.common.appViewModel
import org.sinfonier.ui.components.AlbumCard
import org.sinfonier.ui.components.ArtistBubble
import org.sinfonier.ui.components.LoadableContent
import org.sinfonier.ui.components.SectionHeader
import org.sinfonier.ui.library.LibraryChip
import java.util.Calendar

data class HomeData(
    val recentlyAdded: List<Album>,
    val recentlyPlayed: List<Album>,
    val mostPlayed: List<Album>,
    val random: List<Album>,
    val starred: List<Album>,
    val starredArtists: List<Artist>,
)

class HomeViewModel(app: AppContainer) : LoadViewModel<HomeData>(app) {
    init {
        viewModelScope.launch {
            app.settings.settings.map { it.selectedFolders }.distinctUntilChanged().collect { reload(silent = true) }
        }
    }

    override suspend fun load(): HomeData = coroutineScope {
        val api = app.api
        val added = async { api.albumList(AlbumListType.NEWEST, 20) }
        val recent = async { api.albumList(AlbumListType.RECENT, 20) }
        val frequent = async { api.albumList(AlbumListType.FREQUENT, 20) }
        val random = async { api.albumList(AlbumListType.RANDOM, 20) }
        val starred = async { runCatching { api.starred() }.getOrNull() }
        val s = starred.await()
        HomeData(added.await(), recent.await(), frequent.await(), random.await(), s?.album.orEmpty(), s?.artist.orEmpty())
    }

    fun shuffleAll() {
        viewModelScope.launch {
            runCatching { app.api.randomSongs(200) }.onSuccess { app.player.playSongs(it, shuffle = false) }
        }
    }

    fun shuffleFavourites() {
        viewModelScope.launch {
            runCatching { app.api.starred().song }.onSuccess { app.player.playSongs(it, shuffle = true) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(contentPadding: PaddingValues) {
    val vm = appViewModel { HomeViewModel(it) }
    val state by vm.state.collectAsState()
    val nav = LocalNavActions.current
    val user = LocalContext.current.container.settings.current.credentials?.username.orEmpty()
    val greeting = stringResource(
        when (remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }) {
            in 5..12 -> R.string.greeting_morning
            in 13..20 -> R.string.greeting_afternoon
            else -> R.string.greeting_evening
        }
    )
    val primary = MaterialTheme.colorScheme.primary

    PullToRefreshBox(
        isRefreshing = false,
        onRefresh = { vm.reload(silent = true) },
    ) {
        LazyColumn(
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp),
            modifier = Modifier.background(
                Brush.verticalGradient(
                    0f to primary.copy(alpha = 0.22f),
                    0.35f to Color.Transparent,
                )
            ),
        ) {
            item {
                Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 8.dp, top = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(greeting, style = MaterialTheme.typography.headlineLarge)
                            if (user.isNotEmpty()) {
                                Text(user, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        IconButton(onClick = nav::openSettings) { Icon(Icons.Rounded.Settings, null) }
                    }
                    Spacer(Modifier.height(16.dp))
                    LibraryChip()
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(end = 12.dp)) {
                        QuickAction(Icons.Rounded.Shuffle, stringResource(R.string.home_shuffle_all), Modifier.weight(1f), vm::shuffleAll)
                        QuickAction(Icons.Rounded.Favorite, stringResource(R.string.home_shuffle_favs), Modifier.weight(1f), vm::shuffleFavourites)
                    }
                }
            }
            item {
                LoadableContent(state, onRetry = { vm.reload() }, modifier = Modifier.height(320.dp)) { }
            }
            (state as? Loadable.Ready)?.value?.let { data ->
                albumRow(R.string.home_recently_added, data.recentlyAdded, nav::openAlbum)
                albumRow(R.string.home_recently_played, data.recentlyPlayed, nav::openAlbum)
                if (data.starredArtists.isNotEmpty()) {
                    item { SectionHeader(stringResource(R.string.artists)) }
                    item {
                        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            items(data.starredArtists, key = { it.id }) { ArtistBubble(it) { nav.openArtist(it.id) } }
                        }
                    }
                }
                albumRow(R.string.home_most_played, data.mostPlayed, nav::openAlbum)
                albumRow(R.string.home_starred, data.starred, nav::openAlbum)
                albumRow(R.string.home_discover, data.random, nav::openAlbum)
                if (listOf(data.recentlyAdded, data.random).all { it.isEmpty() }) {
                    item {
                        org.sinfonier.ui.components.MessageBox(
                            stringResource(R.string.empty), Icons.Rounded.LibraryMusic, Modifier.height(260.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.albumRow(
    title: Int,
    albums: List<Album>,
    onClick: (String) -> Unit,
) {
    if (albums.isEmpty()) return
    item(key = "h$title") { SectionHeader(stringResource(title)) }
    item(key = "r$title") {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(albums, key = { it.id }) { AlbumCard(it, onClick = { onClick(it.id) }) }
        }
    }
}

@Composable
private fun QuickAction(icon: ImageVector, text: String, modifier: Modifier, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = MaterialTheme.shapes.medium,
        contentPadding = PaddingValues(horizontal = 12.dp),
    ) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(text, maxLines = 1)
    }
}

