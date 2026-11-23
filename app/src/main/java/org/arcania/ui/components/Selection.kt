package org.arcania.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import org.arcania.R
import org.arcania.container
import org.arcania.ui.common.SongSelection

/** Top bar while selecting songs: close and how many are picked. */
@Composable
fun SelectionTopBar(selection: SongSelection) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 4.dp) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = selection::clear) { Icon(Icons.Rounded.Close, stringResource(R.string.cancel)) }
            Text(
                stringResource(R.string.n_selected, selection.songs.size),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

/**
 * Bulk actions for the selected songs. The mixes toggle shows the shared state;
 * when the songs disagree it looks dimmed ("mixed") and a tap includes them all.
 */
@Composable
fun SelectionActionBar(selection: SongSelection) {
    val app = LocalContext.current.container
    val songs = selection.songs.toList()
    val exclusions by app.library.mixExclusions.collectAsState()
    val excludedCount = songs.count { it.id in exclusions }
    val allIncluded = excludedCount == 0
    val mixed = excludedCount in 1 until songs.size
    var addToPlaylist by remember { mutableStateOf<List<org.arcania.data.api.Song>?>(null) }
    val playNextMsg = stringResource(R.string.will_play_next)
    val queuedMsg = stringResource(R.string.added_to_queue)
    val downloadMsg = stringResource(R.string.download_queued)

    Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, shadowElevation = 8.dp) {
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 4.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            Action(Icons.AutoMirrored.Rounded.PlaylistPlay, stringResource(R.string.play_next)) {
                app.player.playNext(songs); app.toast(playNextMsg); selection.clear()
            }
            Action(Icons.AutoMirrored.Rounded.QueueMusic, stringResource(R.string.add_to_queue)) {
                app.player.addToQueue(songs); app.toast(queuedMsg); selection.clear()
            }
            Action(Icons.AutoMirrored.Rounded.PlaylistAdd, stringResource(R.string.add_to_playlist)) {
                addToPlaylist = songs
            }
            Action(Icons.Rounded.Download, stringResource(R.string.download)) {
                app.downloads.download(songs); app.toast(downloadMsg); selection.clear()
            }
            Action(
                Icons.Rounded.Shuffle,
                stringResource(
                    when {
                        mixed -> R.string.mixed_state
                        allIncluded -> R.string.included_in_mixes
                        else -> R.string.excluded_from_mixes
                    }
                ),
                dimmed = mixed,
                highlighted = allIncluded,
            ) {
                // Mixed or all excluded -> include all; all included -> exclude all.
                val include = mixed || !allIncluded
                app.appScope.launch { songs.forEach { app.library.setIncludedInMixes(it.id, include) } }
            }
        }
    }

    addToPlaylist?.let { list ->
        AddToPlaylistDialog(list) { addToPlaylist = null; selection.clear() }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Action(
    icon: ImageVector,
    label: String,
    dimmed: Boolean = false,
    highlighted: Boolean = false,
    onClick: () -> Unit,
) {
    Column(
        Modifier
            .weight(1f)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp)
            .alpha(if (dimmed) 0.45f else 1f),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            icon, null, Modifier.size(24.dp),
            tint = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}
