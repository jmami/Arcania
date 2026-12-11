package org.arcania.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.arcania.R
import androidx.compose.material.icons.rounded.Shuffle
import org.arcania.container
import org.arcania.data.api.MusicFolder
import org.arcania.data.api.Playlist
import org.arcania.data.api.Song
import org.arcania.ui.common.LocalNavActions
import org.arcania.ui.common.LocalSongMenu
import org.arcania.ui.common.SongMenuLauncher

@Composable
fun MenuItem(icon: ImageVector, text: String, onClick: () -> Unit) =
    MenuItem({ Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }, text, onClick)

@Composable
fun MenuItem(icon: @Composable () -> Unit, text: String, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.width(20.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * The instant-mix icon, or a small spinner while a mix is being generated
 * (pressing the button then cancels it, see [org.arcania.AppContainer.instantMix]).
 */
@Composable
fun InstantMixIcon(tint: Color = LocalContentColor.current) {
    val mixing = LocalContext.current.container.mixInProgress.collectAsState().value != null
    if (mixing) CircularProgressIndicator(Modifier.size(20.dp), color = tint, strokeWidth = 2.dp)
    else Icon(Icons.Rounded.AutoAwesome, stringResource(R.string.instant_mix), tint = tint)
}

/** Provides [LocalSongMenu] and renders the contextual sheet for a song. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongMenuHost(onNavigate: () -> Unit = {}, content: @Composable () -> Unit) {
    var song by remember { mutableStateOf<Song?>(null) }
    var playlistTarget by remember { mutableStateOf<Song?>(null) }
    val launcher = remember { SongMenuLauncher { song = it } }

    CompositionLocalProvider(LocalSongMenu provides launcher) {
        content()
    }

    song?.let { s ->
        SongMenuSheet(
            song = s,
            onDismiss = { song = null },
            onAddToPlaylist = { playlistTarget = s; song = null },
            onNavigate = onNavigate,
        )
    }
    playlistTarget?.let { s ->
        AddToPlaylistDialog(listOf(s), onDismiss = { playlistTarget = null })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SongMenuSheet(song: Song, onDismiss: () -> Unit, onAddToPlaylist: () -> Unit, onNavigate: () -> Unit) {
    val context = LocalContext.current
    val app = context.container
    val nav = LocalNavActions.current
    val scope = rememberCoroutineScope()
    val overrides by app.starOverrides.collectAsState()
    val starred = overrides[song.id] ?: song.isStarred
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    fun close(block: () -> Unit) {
        block()
        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 8.dp)) {
            Row(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CoverArt(song.coverArt, Modifier.size(56.dp), size = 200)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(song.artist, song.album).joinToString(" · "),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
            val playNextMsg = stringResource(R.string.will_play_next)
            val queuedMsg = stringResource(R.string.added_to_queue)
            val mixing = app.mixInProgress.collectAsState().value != null
            MenuItem(
                { InstantMixIcon(MaterialTheme.colorScheme.onSurfaceVariant) },
                stringResource(if (mixing) R.string.instant_mix_cancel else R.string.instant_mix),
            ) {
                close { app.instantMix(song) }
            }
            MenuItem(org.arcania.ui.components.PlayNextIcon, stringResource(R.string.play_next)) {
                close { app.player.playNext(listOf(song)); app.toast(playNextMsg) }
            }
            MenuItem(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.add_to_queue)) {
                close { app.player.addToQueue(listOf(song)); app.toast(queuedMsg) }
            }
            MenuItem(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.add_to_playlist)) {
                onAddToPlaylist()
            }
            MenuItem(
                if (starred) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                stringResource(if (starred) R.string.unfavourite else R.string.favourite),
            ) {
                close { app.setStarred(song.id, !starred) }
            }
            // Mixes and the automatic queue continuation skip excluded songs.
            val exclusions by app.library.mixExclusions.collectAsState()
            val included = song.id !in exclusions
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { scope.launch { app.library.setIncludedInMixes(song.id, !included) } }
                    .padding(start = 24.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Shuffle, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(20.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(if (included) R.string.included_in_mixes else R.string.excluded_from_mixes),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        stringResource(R.string.mixes_and_autoplay),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                androidx.compose.material3.Switch(
                    checked = included,
                    onCheckedChange = { scope.launch { app.library.setIncludedInMixes(song.id, it) } },
                )
            }
            val downloadState by app.downloads.states.collectAsState()
            val queuedMsg2 = stringResource(R.string.download_queued)
            if (downloadState[song.id] != null) {
                MenuItem(Icons.Rounded.DeleteOutline, stringResource(R.string.remove_download)) {
                    close { app.downloads.remove(listOf(song.id)) }
                }
            } else {
                MenuItem(Icons.Rounded.Download, stringResource(R.string.download)) {
                    close { app.downloads.download(listOf(song)); app.toast(queuedMsg2) }
                }
            }
            song.albumId?.let { id ->
                MenuItem(Icons.Rounded.Album, stringResource(R.string.go_to_album)) {
                    close { onNavigate(); nav.openAlbum(id) }
                }
            }
            song.artistId?.let { id ->
                MenuItem(Icons.Rounded.Person, stringResource(R.string.go_to_artist)) {
                    close { onNavigate(); nav.openArtist(id) }
                }
            }
        }
    }
}

@Composable
fun AddToPlaylistDialog(songs: List<Song>, onDismiss: () -> Unit) {
    val app = LocalContext.current.container
    var playlists by remember { mutableStateOf<List<Playlist>?>(null) }
    var creating by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    val addedMsg = stringResource(R.string.added_to_playlist, "%s")

    LaunchedEffect(Unit) {
        playlists = runCatching { app.api.playlists() }.getOrDefault(emptyList())
    }

    fun finish(target: String) {
        app.toast(addedMsg.replace("%s", target))
        app.appScope.launch(kotlinx.coroutines.Dispatchers.IO) { app.sync.refreshPlaylists() }
        onDismiss()
    }

    /** Adds [ids] to [p]; on success closes with a toast. */
    fun add(p: Playlist, ids: List<String>) {
        app.appScope.launch {
            runCatching { app.api.addToPlaylist(p.id, ids) }
                .onSuccess { finish(p.name) }
                .onFailure { app.toast(it.message ?: "Error"); onDismiss() }
        }
    }

    // Songs already in the chosen playlist: ask before adding them again.
    var duplicates by remember { mutableStateOf<Pair<Playlist, List<Song>>?>(null) }
    var checking by remember { mutableStateOf<String?>(null) }
    fun pick(p: Playlist) {
        if (checking != null) return
        checking = p.id
        app.appScope.launch {
            val existing = runCatching { app.api.playlist(p.id).entry.map { it.id } }
                .getOrElse { runCatching { app.library.playlistSongIds(p.id) }.getOrDefault(emptyList()) }
                .toSet()
            checking = null
            val dupes = songs.filter { it.id in existing }
            if (dupes.isEmpty()) add(p, songs.map { it.id }) else duplicates = p to dupes
        }
    }

    duplicates?.let { (p, dupes) ->
        val fresh = songs.filter { s -> dupes.none { it.id == s.id } }
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.already_in_playlist_title)) },
            text = {
                Text(
                    if (songs.size == 1) stringResource(R.string.already_in_playlist_one, songs[0].title, p.name)
                    else stringResource(R.string.already_in_playlist_many, dupes.size, songs.size, p.name)
                )
            },
            confirmButton = {
                Row {
                    if (fresh.isNotEmpty()) TextButton(onClick = { add(p, fresh.map { it.id }) }) { Text(stringResource(R.string.add_only_new)) }
                    TextButton(onClick = { add(p, songs.map { it.id }) }) {
                        Text(stringResource(if (songs.size == 1) R.string.add_anyway else R.string.add_all))
                    }
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        )
        return
    }

    if (creating) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(stringResource(R.string.new_playlist)) },
            text = {
                OutlinedTextField(name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.playlist_name)) })
            },
            confirmButton = {
                TextButton(enabled = name.isNotBlank(), onClick = {
                    app.appScope.launch {
                        runCatching { app.api.createPlaylist(name.trim(), songs.map { it.id }) }
                            .onSuccess { finish(name.trim()) }
                            .onFailure { app.toast(it.message ?: "Error"); onDismiss() }
                    }
                }) { Text(stringResource(R.string.create)) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        )
        return
    }

    // With many playlists: a search field and the recently edited ones on top.
    val all = playlists.orEmpty()
    val large = all.size >= MANY_PLAYLISTS
    var query by remember { mutableStateOf("") }
    val needle = org.arcania.data.db.normalizeSearch(query.trim())
    val shown = remember(all, needle) {
        if (needle.isEmpty()) all.sortedBy { it.name.lowercase() }
        else all.filter { org.arcania.data.db.normalizeSearch(it.name).contains(needle) }.sortedBy { it.name.lowercase() }
    }
    val recent = remember(all) {
        all.filter { it.changed != null }.sortedByDescending { org.arcania.data.db.parseDate(it.changed) ?: 0L }.take(3)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_to_playlist)) },
        text = {
            Column {
                if (large) {
                    OutlinedTextField(
                        query, { query = it },
                        singleLine = true,
                        placeholder = { Text(stringResource(R.string.search_playlists)) },
                        leadingIcon = { Icon(Icons.Rounded.Search, null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) androidx.compose.material3.IconButton(onClick = { query = "" }) {
                                Icon(Icons.Rounded.Close, stringResource(R.string.clear))
                            }
                        },
                        shape = MaterialTheme.shapes.extraLarge,
                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                    )
                }
                LazyColumn(Modifier.heightIn(max = 380.dp)) {
                    if (needle.isEmpty()) item {
                        Row(
                            Modifier.fillMaxWidth().clickable { creating = true }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(16.dp))
                            Text(stringResource(R.string.new_playlist), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    if (large && needle.isEmpty() && recent.isNotEmpty()) {
                        item { PickerHeader(stringResource(R.string.recent_playlists)) }
                        items(recent, key = { "recent-" + it.id }) { p -> PlaylistPickRow(p, checking == p.id) { pick(p) } }
                        item { PickerHeader(stringResource(R.string.all_playlists)) }
                    }
                    items(shown, key = { it.id }) { p -> PlaylistPickRow(p, checking == p.id) { pick(p) } }
                    if (needle.isNotEmpty() && shown.isEmpty()) item {
                        Text(
                            stringResource(R.string.no_results),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 16.dp),
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** From this many playlists on, the picker shows a search field and the recent ones. */
private const val MANY_PLAYLISTS = 6

@Composable
private fun PickerHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
    )
}

@Composable
private fun PlaylistPickRow(p: Playlist, checking: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArt(p.coverArt, Modifier.size(40.dp), size = 120)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(p.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                pluralStringResource(R.plurals.n_songs, p.songCount, p.songCount),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (checking) androidx.compose.material3.CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
    }
}

/** Lets the user pick which Navidrome libraries (music folders) to browse. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryPickerSheet(onDismiss: () -> Unit) {
    val app = LocalContext.current.container
    val settings by app.settings.settings.collectAsState()
    val localFolders by app.library.folders.collectAsState(emptyList())
    val folders = localFolders.map { MusicFolder(it.id, it.name) }
    var selected by remember { mutableStateOf(settings.selectedFolders) }

    ModalBottomSheet(
        onDismissRequest = {
            app.appScope.launch { app.settings.setSelectedFolders(selected) }
            onDismiss()
        },
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(Modifier.navigationBarsPadding().padding(bottom = 12.dp)) {
            Row(Modifier.padding(horizontal = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.LibraryMusic, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.libraries), style = MaterialTheme.typography.titleLarge)
            }
            Text(
                stringResource(R.string.libraries_filter_desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
            FolderRow(stringResource(R.string.libraries_all), selected.isEmpty()) { selected = emptySet() }
            folders.forEach { f ->
                FolderRow(f.name ?: f.id, f.id in selected) {
                    selected = if (f.id in selected) selected - f.id else selected + f.id
                    if (folders.size == selected.size) selected = emptySet()
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = {
                    app.appScope.launch { app.settings.setSelectedFolders(selected) }
                    onDismiss()
                }) { Text(stringResource(R.string.done)) }
            }
        }
    }
}

@Composable
private fun FolderRow(name: String, checked: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked, { onClick() })
        Spacer(Modifier.width(8.dp))
        Text(name, style = MaterialTheme.typography.bodyLarge)
    }
}
