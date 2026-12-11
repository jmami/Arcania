package org.arcania.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.border
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.LocalContentColor
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Downloading
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.palette.graphics.Palette
import coil3.compose.AsyncImage
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import coil3.size.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.arcania.R
import org.arcania.container
import org.arcania.data.api.Album
import org.arcania.data.api.Artist
import org.arcania.data.api.Song
import org.arcania.ui.common.LocalSongMenu
import org.arcania.ui.common.Loadable
import org.arcania.ui.common.formatDuration

// ---------------------------------------------------------------------------- artwork

@Composable
fun coverUrl(coverArt: String?, size: Int = 512): String? {
    val api = LocalContext.current.container.api
    return remember(coverArt, size) { api.coverArtUrl(coverArt, size) }
}

@Composable
fun CoverArt(
    coverArt: String?,
    modifier: Modifier = Modifier,
    size: Int = 512,
    shape: Shape = MaterialTheme.shapes.small,
    placeholder: ImageVector? = BeamedNotes,
    url: String? = null,
) {
    val resolved = url ?: coverUrl(coverArt, size)
    Box(
        modifier
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.surfaceContainerHighest,
                        MaterialTheme.colorScheme.surfaceContainerHigh,
                    )
                )
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (placeholder != null) Icon(
            placeholder, null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.fillMaxSize(0.4f),
        )
        if (resolved != null) {
            val context = LocalContext.current
            // A full artwork URL (player, queue…) is shared by views of very different sizes.
            // Coil keys its memory cache by request size, so each one would miss the image the
            // other already has and fetch it again: decode them all at one size instead.
            val model = if (url != null) {
                remember(resolved) {
                    ImageRequest.Builder(context).data(resolved).size(Size(ARTWORK_PX, ARTWORK_PX)).build()
                }
            } else resolved
            AsyncImage(
                model = model,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/** Decode size of every artwork loaded by URL, so all views share one memory-cache entry. */
private const val ARTWORK_PX = 800

/** Extracts a vivid colour from an artwork URL (cached by Coil). */
@Composable
fun rememberArtworkColor(url: String?): Color? {
    val context = LocalContext.current
    var color by remember(url) { mutableStateOf<Color?>(null) }
    LaunchedEffect(url) {
        if (url == null) return@LaunchedEffect
        val request = ImageRequest.Builder(context).data(url).size(160).allowHardware(false).build()
        val bitmap = (context.imageLoader.execute(request) as? SuccessResult)?.image?.toBitmap()
            ?: return@LaunchedEffect
        color = withContext(Dispatchers.Default) {
            val p = Palette.from(bitmap).maximumColorCount(16).generate()
            (p.vibrantSwatch ?: p.lightVibrantSwatch ?: p.mutedSwatch ?: p.dominantSwatch)?.rgb?.let { Color(it) }
        }
    }
    return color
}

// ---------------------------------------------------------------------------- rows & cards

@Composable
fun PlayingIndicator(playing: Boolean, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val transition = rememberInfiniteTransition(label = "eq")
    val bars = listOf(420, 300, 520).map { duration ->
        transition.animateFloat(
            0.25f, 1f, infiniteRepeatable(tween(duration), RepeatMode.Reverse), label = "bar"
        )
    }
    Row(modifier.size(16.dp), horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
        bars.forEach { anim ->
            val h = if (playing) anim.value else 0.3f
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight(h)
                    .clip(RoundedCornerShape(1.dp))
                    .background(color)
            )
        }
    }
}

@Composable
fun SongRow(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingNumber: Int? = null,
    showCover: Boolean = leadingNumber == null,
    showAlbum: Boolean = true,
) {
    val app = LocalContext.current.container
    val playerState by app.player.state.collectAsState()
    val overrides by app.starOverrides.collectAsState()
    val downloads by app.downloads.states.collectAsState()
    val download = downloads[song.id]
    val isCurrent = playerState.current?.mediaId == song.id
    val starred = overrides[song.id] ?: song.isStarred
    val excluded by app.library.mixExclusions.collectAsState()
    val menu = LocalSongMenu.current
    val selection = org.arcania.ui.common.LocalSongSelection.current
    val selecting = selection.active
    val selected = selecting && selection.isSelected(song.id)
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current

    Row(
        modifier
            .fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else Color.Transparent)
            .combinedClickable(
                onClick = { if (selecting) selection.toggle(song) else onClick() },
                onLongClick = {
                    // Long press starts (or extends) a multiple selection.
                    haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    selection.toggle(song)
                },
            )
            .padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        when {
            selecting -> Box(Modifier.size(if (showCover) 48.dp else 32.dp), contentAlignment = Alignment.Center) {
                if (showCover) CoverArt(song.coverArt, Modifier.size(48.dp).alpha(if (selected) 0.45f else 1f), size = 150)
                SelectionMark(selected)
            }
            showCover -> Box(contentAlignment = Alignment.Center) {
                CoverArt(song.coverArt, Modifier.size(48.dp), size = 150)
                if (isCurrent) {
                    Box(
                        Modifier.size(48.dp).clip(MaterialTheme.shapes.small).background(Color.Black.copy(alpha = 0.45f)),
                        contentAlignment = Alignment.Center,
                    ) { PlayingIndicator(playerState.isPlaying, color = Color.White) }
                }
            }
            else -> Box(Modifier.width(32.dp), contentAlignment = Alignment.Center) {
                if (isCurrent) PlayingIndicator(playerState.isPlaying)
                else Text(
                    "${leadingNumber ?: ""}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                song.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            val subtitle = listOfNotNull(
                song.artist,
                song.album.takeIf { showAlbum },
                song.year?.takeIf { it > 0 && showAlbum }?.toString(),
            ).joinToString(" · ")
            Row(verticalAlignment = Alignment.CenterVertically) {
                DownloadBadge(download?.state)
                if (starred) {
                    Icon(Icons.Rounded.Favorite, null, Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(4.dp))
                }
                if (song.id in excluded) {
                    Icon(
                        Icons.Rounded.Block, stringResource(org.arcania.R.string.excluded_from_mixes),
                        Modifier.size(12.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            formatDuration(song.duration.toLong()),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp),
        )
        IconButton(onClick = { menu.open(song) }, enabled = !selecting) {
            Icon(
                Icons.Rounded.MoreVert, null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (selecting) 0.3f else 1f),
            )
        }
    }
}

/** Round check shown on song rows while selecting. */
@Composable
private fun SelectionMark(selected: Boolean) {
    val primary = MaterialTheme.colorScheme.primary
    Box(
        Modifier
            .size(26.dp)
            .clip(CircleShape)
            .background(if (selected) primary else Color.Transparent)
            .border(2.dp, if (selected) primary else MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Rounded.Check, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary)
    }
}

/** Tiny status icon shown next to a song's subtitle. */
@Composable
fun DownloadBadge(state: Int?) {
    val icon = when (state) {
        org.arcania.data.db.DownloadState.DONE -> Icons.Rounded.DownloadDone
        org.arcania.data.db.DownloadState.QUEUED, org.arcania.data.db.DownloadState.DOWNLOADING -> Icons.Rounded.Downloading
        org.arcania.data.db.DownloadState.FAILED -> Icons.Rounded.ErrorOutline
        else -> return
    }
    Icon(
        icon, null, Modifier.size(13.dp),
        tint = if (state == org.arcania.data.db.DownloadState.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
    )
    Spacer(Modifier.width(4.dp))
}

/** Aggregate download state of a group of songs (album, playlist). */
enum class GroupDownload { NONE, PARTIAL, DOWNLOADING, DONE }

@Composable
fun rememberGroupDownload(songIds: List<String>): GroupDownload {
    val states by LocalContext.current.container.downloads.states.collectAsState()
    if (songIds.isEmpty()) return GroupDownload.NONE
    val list = songIds.mapNotNull { states[it] }
    return when {
        list.isEmpty() -> GroupDownload.NONE
        list.any { it.state == org.arcania.data.db.DownloadState.QUEUED || it.state == org.arcania.data.db.DownloadState.DOWNLOADING } -> GroupDownload.DOWNLOADING
        list.size == songIds.size && list.all { it.state == org.arcania.data.db.DownloadState.DONE } -> GroupDownload.DONE
        else -> GroupDownload.PARTIAL
    }
}

@Composable
fun AlbumCard(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    width: Dp? = 150.dp,
    subtitle: String? = album.artist,
) {
    Column(
        (if (width != null) modifier.width(width) else modifier.fillMaxWidth())
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(bottom = 6.dp),
    ) {
        CoverArt(
            album.coverArt,
            Modifier.fillMaxWidth().aspectRatio(1f),
            size = 400,
            shape = MaterialTheme.shapes.medium,
            placeholder = Icons.Rounded.Album,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            album.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
        if (subtitle != null) {
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }
    }
}

@Composable
fun ArtistRow(artist: Artist, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArt(
            artist.coverArt, Modifier.size(52.dp), size = 200,
            shape = CircleShape, placeholder = Icons.Rounded.Person,
        )
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(artist.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (artist.albumCount > 0) {
                Text(
                    pluralStringResource(R.plurals.n_albums, artist.albumCount, artist.albumCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Grid cell for the artists tab: round portrait filling the cell, name underneath. */
@Composable
fun ArtistGridItem(artist: Artist, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CoverArt(
            artist.coverArt, Modifier.fillMaxWidth().aspectRatio(1f), size = 300,
            shape = CircleShape, placeholder = Icons.Rounded.Person,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            artist.name, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center,
            maxLines = 2, overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ArtistBubble(artist: Artist, onClick: () -> Unit) {
    Column(
        Modifier
            .width(104.dp)
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CoverArt(artist.coverArt, Modifier.size(92.dp), size = 300, shape = CircleShape, placeholder = Icons.Rounded.Person)
        Spacer(Modifier.height(6.dp))
        Text(artist.name, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, onMore: (() -> Unit)? = null) {
    Row(
        modifier
            .fillMaxWidth()
            .then(if (onMore != null) Modifier.clickable(onClick = onMore) else Modifier)
            .padding(start = 20.dp, end = 12.dp, top = 20.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (onMore != null) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// ---------------------------------------------------------------------------- states

@Composable
fun CenteredLoading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(strokeWidth = 3.dp)
    }
}

@Composable
fun MessageBox(
    modifier: Modifier = Modifier,
    text: String,
    icon: ImageVector = Icons.Rounded.MusicNote,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier.fillMaxSize().padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(32.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
        Spacer(Modifier.height(16.dp))
        Text(
            text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.widthIn(max = 280.dp),
        )
        if (action != null) { Spacer(Modifier.height(16.dp)); action() }
    }
}

/** Renders the three [Loadable] states with consistent visuals. */
@Composable
fun <T> LoadableContent(
    state: Loadable<T>,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    when (state) {
        Loadable.Loading -> CenteredLoading(modifier)
        is Loadable.Failed -> MessageBox(
            text = stringResource(R.string.error_generic) + "\n" + state.message,
            icon = Icons.Rounded.CloudOff,
            modifier = modifier,
        ) { Button(onClick = onRetry) { Text(stringResource(R.string.retry)) } }
        is Loadable.Ready -> content(state.value)
    }
}

/** Two beamed eighth notes (♫), the placeholder for missing artwork. */
val BeamedNotes: ImageVector by lazy {
    // Each shape is its own path: drawn as one, the overlaps cancel out and look hollow.
    ImageVector.Builder("BeamedNotes", 24.dp, 24.dp, 24f, 24f).apply {
        listOf(
            "M8.5,5.6 L20.5,3 L20.5,15 L19,15 L19,6.6 L10,8.6 L10,17.5 L8.5,17.5 Z", // stems + beam
            "M4,17.5 a3,2.6 0 1,0 6,0 a3,2.6 0 1,0 -6,0 Z", // note heads
            "M14.5,15 a3,2.6 0 1,0 6,0 a3,2.6 0 1,0 -6,0 Z",
        ).forEach { d ->
            addPath(
                androidx.compose.ui.graphics.vector.PathParser().parsePathString(d).toNodes(),
                fill = androidx.compose.ui.graphics.SolidColor(androidx.compose.ui.graphics.Color.Black),
            )
        }
    }.build()
}

/** Shown while Navidrome does not answer; the button pings it again. */
@Composable
fun ServerDownBanner(modifier: Modifier = Modifier) {
    val server = LocalContext.current.container.server
    val checking by server.checking.collectAsState()
    androidx.compose.material3.Surface(
        color = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
        shape = MaterialTheme.shapes.large,
        modifier = modifier,
    ) {
        Row(Modifier.padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.CloudOff, null, Modifier.size(22.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(org.arcania.R.string.server_unreachable), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text(stringResource(org.arcania.R.string.server_unreachable_desc), style = MaterialTheme.typography.bodySmall)
            }
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                if (checking) androidx.compose.material3.CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
                else IconButton(onClick = server::retry) { Icon(Icons.Rounded.Refresh, stringResource(org.arcania.R.string.retry)) }
            }
        }
    }
}
