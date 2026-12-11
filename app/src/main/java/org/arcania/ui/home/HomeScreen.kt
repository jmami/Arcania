package org.arcania.ui.home

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.togetherWith
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.arcania.AppContainer
import org.arcania.R
import org.arcania.container
import org.arcania.data.SyncStep
import org.arcania.data.api.Album
import org.arcania.data.api.Artist
import org.arcania.data.api.Song
import org.arcania.data.db.GenreCount
import org.arcania.data.db.YearBucket
import org.arcania.ui.common.LocalNavActions
import org.arcania.ui.common.appViewModel
import org.arcania.ui.components.AlbumCard
import org.arcania.ui.components.ArtistBubble
import org.arcania.ui.components.MessageBox
import org.arcania.ui.components.SectionHeader
import org.arcania.ui.components.SongRow
import org.arcania.ui.library.LibraryChip
import java.util.Calendar
import kotlin.time.Duration.Companion.milliseconds

class HomeViewModel(private val app: AppContainer) : ViewModel() {
    private val repo = app.library
    private fun <T> kotlinx.coroutines.flow.Flow<List<T>>.state() = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentAlbums = repo.recentlyAddedAlbums().state()
    val recentSongs = repo.recentlyAddedSongs(16).state()
    val recentlyPlayed = repo.recentlyPlayedAlbums().state()
    val mostPlayed = repo.mostPlayedAlbums().state()
    val starred = repo.starredAlbums().state()
    val decades = repo.decades().state()
    val genres = repo.genres().state()

    private val _randomArtists = MutableStateFlow<List<Artist>>(emptyList())
    val randomArtists: StateFlow<List<Artist>> = _randomArtists
    private val _forgotten = MutableStateFlow<List<Album>>(emptyList())
    val forgotten: StateFlow<List<Album>> = _forgotten

    init {
        // Re-roll the random sections whenever the library content or filter changes.
        viewModelScope.launch {
            combine(repo.filter, repo.songCount) { f, c -> f to c }.collect { refreshRandom() }
        }
    }

    fun refreshRandom() {
        viewModelScope.launch {
            _randomArtists.value = repo.randomArtists(16)
            _forgotten.value = repo.forgottenAlbums(16)
        }
    }

    fun sync() { app.appScope.launch(Dispatchers.IO) { app.sync.sync() } }

    fun play(source: String, songs: suspend () -> List<Song>, shuffle: Boolean = false) {
        viewModelScope.launch {
            val list = songs()
            if (list.isEmpty()) app.toast(app.context.getString(R.string.empty))
            else app.player.playSongs(list, shuffle = shuffle, source = source)
        }
    }
}

private val mixGradients = listOf(
    listOf(Color(0xFF7C5CFF), Color(0xFF3A1FB8)),
    listOf(Color(0xFF14B8A6), Color(0xFF0E5E73)),
    listOf(Color(0xFFF472B6), Color(0xFF9D174D)),
    listOf(Color(0xFFF59E0B), Color(0xFFB45309)),
    listOf(Color(0xFF60A5FA), Color(0xFF1E3A8A)),
    listOf(Color(0xFF34D399), Color(0xFF065F46)),
    listOf(Color(0xFFF87171), Color(0xFF7F1D1D)),
)

@Composable
fun HomeScreen(contentPadding: PaddingValues) {
    val vm = appViewModel { HomeViewModel(it) }
    val app = LocalContext.current.container
    val nav = LocalNavActions.current
    val sync by app.sync.state.collectAsState()
    val songCount by app.library.songCount.collectAsState(-1)
    val filter by app.library.filter.collectAsState()

    val recentAlbums by vm.recentAlbums.collectAsState()
    val recentSongs by vm.recentSongs.collectAsState()
    val recentlyPlayed by vm.recentlyPlayed.collectAsState()
    val mostPlayed by vm.mostPlayed.collectAsState()
    val starred by vm.starred.collectAsState()
    val decades by vm.decades.collectAsState()
    val genres by vm.genres.collectAsState()
    val randomArtists by vm.randomArtists.collectAsState()
    val forgotten by vm.forgotten.collectAsState()

    var pickDecade by remember { mutableStateOf(false) }
    var showGreeting by remember { mutableStateOf(GreetingClock.due()) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    androidx.compose.runtime.DisposableEffect(lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_START && GreetingClock.due()) showGreeting = true
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(showGreeting) {
        if (showGreeting) {
            GreetingClock.shown()
            kotlinx.coroutines.delay(3000.milliseconds)
            showGreeting = false
        }
    }
    val greeting = stringResource(
        when (remember { Calendar.getInstance().get(Calendar.HOUR_OF_DAY) }) {
            in 5..12 -> R.string.greeting_morning
            in 13..20 -> R.string.greeting_afternoon
            else -> R.string.greeting_evening
        }
    )
    val primary = MaterialTheme.colorScheme.primary
    val mixTracks = stringResource(R.string.mix_tracks)
    val mixAlbums = stringResource(R.string.mix_albums)
    val mixFavs = stringResource(R.string.mix_favourites)

    // The sync card already shows progress, so the pull indicator never spins.
    PullToRefreshBox(isRefreshing = false, onRefresh = vm::sync) {
        org.arcania.ui.common.StatusBarColor(primary.copy(alpha = 0.22f).compositeOver(MaterialTheme.colorScheme.background))
        LazyColumn(
            contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding() + 16.dp),
            modifier = Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(0f to primary.copy(alpha = 0.22f), 0.3f to Color.Transparent)),
        ) {
            item {
                Column(Modifier.statusBarsPadding().padding(start = 20.dp, end = 8.dp, top = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // The greeting shows for a few seconds when the app is opened
                        // (or after hours away) and then gives way to the app's name.
                        androidx.compose.animation.AnimatedContent(
                            targetState = showGreeting,
                            transitionSpec = {
                                (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(500)) +
                                    androidx.compose.animation.slideInVertically { it / 3 }) togetherWith
                                    (androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(400)) +
                                        androidx.compose.animation.slideOutVertically { -it / 3 })
                            },
                            label = "greeting",
                            modifier = Modifier.weight(1f),
                        ) { greet ->
                            Text(
                                if (greet) greeting else stringResource(R.string.app_name),
                                style = MaterialTheme.typography.headlineLarge,
                            )
                        }
                        IconButton(onClick = nav::openGame) { Icon(Icons.Rounded.SportsEsports, stringResource(R.string.quiz_title)) }
                        IconButton(onClick = nav::openSettings) { Icon(Icons.Rounded.Settings, null) }
                    }
                    Spacer(Modifier.height(12.dp))
                    LibraryChip()
                }
            }

            if (sync.running) item { SyncProgress(sync.step, sync.count, firstTime = songCount == 0) }

            val nothingVisible = songCount == 0 || (filter.offline && recentAlbums.isEmpty() && decades.isEmpty())
            if (nothingVisible && !sync.running) {
                item {
                    MessageBox(
                        modifier = Modifier.height(360.dp),
                        stringResource(if (filter.offline) R.string.nothing_offline else R.string.empty),
                        if (filter.offline) Icons.Rounded.CloudOff else Icons.Rounded.LibraryMusic,
                    )
                }
                return@LazyColumn
            }

            // ---- mixes
            item { SectionHeader(stringResource(R.string.home_mixes)) }
            item {
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { MixTile(mixTracks, stringResource(R.string.mix_tracks_desc), Icons.Rounded.Shuffle, mixGradients[0]) { vm.play(mixTracks, { app.library.trackMix() }) } }
                    item { MixTile(mixAlbums, stringResource(R.string.mix_albums_desc), Icons.Rounded.Album, mixGradients[1]) { vm.play(mixAlbums, { app.library.albumMix() }) } }
                    item { MixTile(mixFavs, stringResource(R.string.mix_favourites_desc), Icons.Rounded.Favorite, mixGradients[2]) { vm.play(mixFavs, { app.library.favouritesMix() }) } }
                    if (decades.isNotEmpty()) {
                        item { MixTile(stringResource(R.string.mix_decade), stringResource(R.string.mix_decade_desc), Icons.Rounded.History, mixGradients[3]) { pickDecade = true } }
                    }
                }
            }

            if (genres.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.home_genres)) }
                item { GenreRow(genres) { g -> vm.play(g, { app.library.genreMix(g) }) } }
            }

            albumRow(R.string.home_recently_added, recentAlbums, nav::openAlbum)
            if (recentSongs.isNotEmpty()) {
                item { SectionHeader(stringResource(R.string.home_recent_songs)) }
                item { SongColumnsRow(recentSongs) }
            }
            albumRow(R.string.home_recently_played, recentlyPlayed, nav::openAlbum)
            if (randomArtists.isNotEmpty()) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        SectionHeader(stringResource(R.string.home_random_artists), Modifier.weight(1f))
                        IconButton(onClick = vm::refreshRandom, modifier = Modifier.padding(top = 10.dp, end = 8.dp)) {
                            Icon(Icons.Rounded.Refresh, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                item {
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        items(randomArtists, key = { it.id }) { ArtistBubble(it) { nav.openArtist(it.id) } }
                    }
                }
            }
            albumRow(R.string.home_most_played, mostPlayed, nav::openAlbum)
            albumRow(R.string.home_rediscover, forgotten, nav::openAlbum)
            albumRow(R.string.home_starred, starred, nav::openAlbum)
        }
    }

    if (pickDecade) {
        DecadeSheet(decades, onDismiss = { pickDecade = false }) { d, label ->
            pickDecade = false
            vm.play(label, { app.library.decadeMix(d) })
        }
    }
}

@Composable
private fun SyncProgress(step: SyncStep?, count: Int, firstTime: Boolean) {
    val label = when (step) {
        SyncStep.LIBRARIES -> stringResource(R.string.libraries)
        SyncStep.ALBUMS -> stringResource(R.string.albums)
        SyncStep.SONGS -> stringResource(R.string.songs)
        SyncStep.ARTISTS -> stringResource(R.string.artists)
        SyncStep.PLAYLISTS -> stringResource(R.string.nav_playlists)
        SyncStep.CLEANUP -> stringResource(R.string.sync_cleanup)
        null -> ""
    }
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp).fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                stringResource(if (firstTime) R.string.sync_first else R.string.sync_running),
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                if (count > 0) "$label · $count" else label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 10.dp),
            )
            LinearProgressIndicator(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun MixTile(title: String, subtitle: String, icon: ImageVector, colors: List<Color>, onClick: () -> Unit) {
    Box(
        Modifier
            .size(width = 168.dp, height = 116.dp)
            .clip(MaterialTheme.shapes.large)
            .background(Brush.linearGradient(colors))
            .clickable(onClick = onClick)
            .padding(14.dp),
    ) {
        Icon(icon, null, tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(28.dp))
        Column(Modifier.align(Alignment.BottomStart)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Picker for the decade mix, newest decade first. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DecadeSheet(decades: List<YearBucket>, onDismiss: () -> Unit, onPick: (Int, String) -> Unit) {
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Text(
            stringResource(R.string.mix_decade),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 12.dp),
        )
        LazyColumn(Modifier.navigationBarsPadding(), contentPadding = PaddingValues(bottom = 16.dp)) {
            items(decades.sortedByDescending { it.decade }, key = { it.decade }) { d ->
                val label = stringResource(R.string.decade_label, d.decade)
                val colors = mixGradients[(d.decade / 10) % mixGradients.size]
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable { onPick(d.decade, label) }
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier.size(52.dp).clip(MaterialTheme.shapes.medium).background(Brush.linearGradient(colors)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "'" + (d.decade % 100).toString().padStart(2, '0'),
                            style = MaterialTheme.typography.titleMedium, color = Color.White, fontWeight = FontWeight.Bold,
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Icon(Icons.Rounded.PlayArrow, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun GenreRow(genres: List<GenreCount>, onClick: (String) -> Unit) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(genres, key = { it.genre }) { g ->
            Surface(
                onClick = { onClick(g.genre) },
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Shuffle, null, Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(8.dp))
                    Text(g.genre, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** Horizontally paged columns of four songs each (Symfonium style). */
@Composable
private fun SongColumnsRow(songs: List<Song>) {
    val player = LocalContext.current.container.player
    val pages = songs.chunked(4)
    LazyRow(contentPadding = PaddingValues(end = 16.dp)) {
        items(pages.size) { page ->
            Column(Modifier.width(330.dp)) {
                pages[page].forEach { song ->
                    SongRow(song, onClick = { player.playSongs(songs, songs.indexOf(song)) })
                }
            }
        }
    }
}

private fun LazyListScope.albumRow(title: Int, albums: List<Album>, onClick: (String) -> Unit) {
    if (albums.isEmpty()) return
    item(key = "h$title") { SectionHeader(stringResource(title)) }
    item(key = "r$title") {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            items(albums, key = { it.id }) { AlbumCard(it, onClick = { onClick(it.id) }) }
        }
    }
}


/** Remembers when the greeting was last shown (per app process). */
private object GreetingClock {
    private const val EVERY_MS = 4 * 60 * 60 * 1000L
    private var lastShown = 0L
    fun due() = System.currentTimeMillis() - lastShown > EVERY_MS
    fun shown() { lastShown = System.currentTimeMillis() }
}
