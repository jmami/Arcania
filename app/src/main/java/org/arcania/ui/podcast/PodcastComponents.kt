package org.arcania.ui.podcast

import android.content.Intent
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.Notes
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import kotlinx.coroutines.launch
import org.arcania.R
import org.arcania.container
import org.arcania.data.db.EpisodeDownload
import org.arcania.data.db.EpisodeWithPodcast
import org.arcania.playback.episodeId
import org.arcania.ui.common.LocalNavActions
import org.arcania.ui.common.formatTotal
import org.arcania.ui.components.CoverArt
import org.arcania.ui.components.PlayingIndicator

// ---------------------------------------------------------------------------- formatting

@Composable
fun formatEpisodeDate(time: Long): String {
    if (time <= 0) return ""
    val context = LocalContext.current
    val today = stringResource(R.string.today)
    val yesterday = stringResource(R.string.yesterday)
    return remember(time) {
        when {
            DateUtils.isToday(time) -> today
            DateUtils.isToday(time + DateUtils.DAY_IN_MILLIS) -> yesterday
            else -> {
                val sameYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR) ==
                    java.util.Calendar.getInstance().apply { timeInMillis = time }.get(java.util.Calendar.YEAR)
                DateUtils.formatDateTime(
                    context, time,
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_MONTH or if (sameYear) DateUtils.FORMAT_NO_YEAR else DateUtils.FORMAT_SHOW_YEAR,
                )
            }
        }
    }
}

/** Plain text of an HTML description (for one-line previews). */
fun htmlToPlain(html: String?): String =
    html?.let { androidx.core.text.HtmlCompat.fromHtml(it, androidx.core.text.HtmlCompat.FROM_HTML_MODE_COMPACT).toString() }
        ?.replace('￼', ' ')?.replace(Regex("\\s+"), " ")?.trim().orEmpty()

/** Podcast artwork, or a podcast glyph while it loads / when missing. */
@Composable
fun PodcastArt(url: String?, size: Dp, modifier: Modifier = Modifier) {
    CoverArt(null, modifier.size(size), url = url, shape = MaterialTheme.shapes.medium, placeholder = Icons.Rounded.Podcasts)
}

// ---------------------------------------------------------------------------- episode row

/**
 * One episode: tap plays it (resuming where it was left), the trailing buttons
 * download it and open the menu (played state, queue, show notes…).
 */
@Composable
fun EpisodeRow(
    item: EpisodeWithPodcast,
    showPodcast: Boolean,
    onPlay: () -> Unit,
) {
    val app = LocalContext.current.container
    val e = item.episode
    val playerState by app.player.state.collectAsState()
    val isCurrent = playerState.current?.episodeId == e.id
    var menu by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf(false) }
    val primary = MaterialTheme.colorScheme.primary

    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .padding(start = 16.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.alpha(if (e.played && !isCurrent) 0.55f else 1f)) {
            PodcastArt(e.imageUrl ?: item.podcastImage, 56.dp)
            if (isCurrent) {
                Box(
                    Modifier.size(56.dp).clip(MaterialTheme.shapes.medium).background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) { PlayingIndicator(playerState.isPlaying, color = Color.White) }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f).alpha(if (e.played && !isCurrent) 0.6f else 1f)) {
            if (showPodcast) {
                Text(
                    item.podcastTitle, style = MaterialTheme.typography.labelMedium, color = primary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                e.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = if (e.played) FontWeight.Normal else FontWeight.SemiBold,
                color = if (isCurrent) primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (e.played) {
                    Icon(Icons.Rounded.CheckCircle, stringResource(R.string.podcast_played), Modifier.size(14.dp), tint = primary)
                    Spacer(Modifier.width(4.dp))
                }
                if (e.downloadState == EpisodeDownload.DONE) {
                    Icon(Icons.Rounded.DownloadDone, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.width(4.dp))
                }
                val durationSec = e.durationSec.toLong()
                val time = when {
                    e.positionMs > 0 && durationSec > 0 && !e.played ->
                        stringResource(R.string.podcast_left, formatTotal(((durationSec * 1000 - e.positionMs) / 1000).toInt().coerceAtLeast(0)))
                    durationSec > 0 -> formatTotal(durationSec.toInt())
                    else -> null
                }
                Text(
                    listOfNotNull(formatEpisodeDate(e.pubDate).ifEmpty { null }, time).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            if (e.positionMs > 0 && !e.played && e.durationSec > 0) {
                LinearProgressIndicator(
                    progress = { (e.positionMs / (e.durationSec * 1000f)).coerceIn(0f, 1f) },
                    modifier = Modifier.padding(top = 6.dp).fillMaxWidth(0.6f).height(3.dp).clip(CircleShape),
                    drawStopIndicator = {},
                )
            }
        }
        DownloadButton(item)
        Box {
            IconButton(onClick = { menu = true }) { Icon(Icons.Rounded.MoreVert, null) }
            EpisodeMenu(item, menu, onDismiss = { menu = false }, showPodcastLink = showPodcast, onNotes = { notes = true })
        }
    }
    if (notes) ShowNotesSheet(item, onDismiss = { notes = false })
}

/** Compact episode for horizontal rows (summary tab): tap plays, long press opens the menu. */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun EpisodeCard(item: EpisodeWithPodcast, onPlay: () -> Unit, width: Dp = 132.dp) {
    val app = LocalContext.current.container
    val e = item.episode
    val playerState by app.player.state.collectAsState()
    val isCurrent = playerState.current?.episodeId == e.id
    var menu by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf(false) }
    val haptics = androidx.compose.ui.platform.LocalHapticFeedback.current
    val inProgress = e.positionMs > 0 && !e.played && e.durationSec > 0

    Column(
        Modifier
            .width(width)
            .clip(MaterialTheme.shapes.medium)
            .combinedClickable(
                onClick = onPlay,
                onLongClick = { haptics.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress); menu = true },
            )
            .padding(bottom = 6.dp),
    ) {
        Box(Modifier.alpha(if (e.played && !isCurrent) 0.55f else 1f)) {
            PodcastArt(e.imageUrl ?: item.podcastImage, width)
            if (isCurrent) {
                Box(
                    Modifier.size(width).clip(MaterialTheme.shapes.medium).background(Color.Black.copy(alpha = 0.45f)),
                    contentAlignment = Alignment.Center,
                ) { PlayingIndicator(playerState.isPlaying, color = Color.White) }
            }
            if (e.downloadState == EpisodeDownload.DONE) {
                Icon(
                    Icons.Rounded.DownloadDone, null, tint = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(6.dp)
                        .background(Color.Black.copy(alpha = 0.5f), CircleShape).padding(3.dp).size(14.dp),
                )
            }
            if (inProgress) {
                LinearProgressIndicator(
                    progress = { (e.positionMs / (e.durationSec * 1000f)).coerceIn(0f, 1f) },
                    modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 8.dp, vertical = 8.dp)
                        .fillMaxWidth().height(4.dp).clip(CircleShape),
                    trackColor = Color.Black.copy(alpha = 0.45f),
                    drawStopIndicator = {},
                )
            }
            EpisodeMenu(item, menu, onDismiss = { menu = false }, showPodcastLink = true, onNotes = { notes = true })
        }
        Spacer(Modifier.height(8.dp))
        Text(
            e.title, style = MaterialTheme.typography.titleSmall,
            color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp),
        )
        val sub = when {
            inProgress -> stringResource(R.string.podcast_left, formatTotal(((e.durationSec * 1000L - e.positionMs) / 1000).toInt().coerceAtLeast(0)))
            else -> listOfNotNull(item.podcastTitle.ifEmpty { null }, formatEpisodeDate(e.pubDate).ifEmpty { null }).joinToString(" · ")
        }
        Text(
            sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
    if (notes) ShowNotesSheet(item, onDismiss = { notes = false })
}

@Composable
private fun DownloadButton(item: EpisodeWithPodcast) {
    val app = LocalContext.current.container
    val e = item.episode
    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
        when (e.downloadState) {
            EpisodeDownload.QUEUED -> IconButton(onClick = { app.podcasts.removeDownloads(listOf(e.id)) }) {
                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }
            EpisodeDownload.DOWNLOADING -> IconButton(onClick = { app.podcasts.removeDownloads(listOf(e.id)) }) {
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(progress = { e.downloadProgress }, modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                    Icon(Icons.Rounded.Close, stringResource(R.string.podcast_cancel_download), Modifier.size(12.dp))
                }
            }
            EpisodeDownload.DONE -> Icon(
                Icons.Rounded.DownloadDone, null, tint = MaterialTheme.colorScheme.primary,
            )
            EpisodeDownload.FAILED -> IconButton(onClick = { app.appScope.launch { app.podcasts.download(listOf(e.id)) } }) {
                Icon(Icons.Rounded.ErrorOutline, stringResource(R.string.podcast_download), tint = MaterialTheme.colorScheme.error)
            }
            else -> IconButton(onClick = { app.appScope.launch { app.podcasts.download(listOf(e.id)) } }) {
                Icon(Icons.Rounded.Download, stringResource(R.string.podcast_download), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun EpisodeMenu(
    item: EpisodeWithPodcast,
    expanded: Boolean,
    onDismiss: () -> Unit,
    showPodcastLink: Boolean,
    onNotes: () -> Unit,
) {
    val context = LocalContext.current
    val app = context.container
    val nav = LocalNavActions.current
    val e = item.episode
    DropdownMenu(expanded, onDismissRequest = onDismiss) {
        DropdownMenuItem(
            text = { Text(stringResource(if (e.played) R.string.podcast_mark_unplayed else R.string.podcast_mark_played)) },
            leadingIcon = { Icon(if (e.played) Icons.Rounded.RadioButtonUnchecked else Icons.Rounded.CheckCircle, null) },
            onClick = { onDismiss(); app.appScope.launch { app.podcasts.setPlayed(listOf(e.id), !e.played) } },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.play_next)) },
            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistPlay, null) },
            onClick = { onDismiss(); app.player.playEpisodeNext(listOf(item)) },
        )
        DropdownMenuItem(
            text = { Text(stringResource(R.string.add_to_queue)) },
            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
            onClick = { onDismiss(); app.player.queueEpisodes(listOf(item)) },
        )
        if (e.downloadState == EpisodeDownload.NONE || e.downloadState == EpisodeDownload.FAILED) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.podcast_download)) },
                leadingIcon = { Icon(Icons.Rounded.Download, null) },
                onClick = { onDismiss(); app.appScope.launch { app.podcasts.download(listOf(e.id)) } },
            )
        } else {
            DropdownMenuItem(
                text = {
                    Text(stringResource(if (e.downloadState == EpisodeDownload.DONE) R.string.podcast_delete_download else R.string.podcast_cancel_download))
                },
                leadingIcon = { Icon(Icons.Rounded.Delete, null) },
                onClick = { onDismiss(); app.podcasts.removeDownloads(listOf(e.id)) },
            )
        }
        DropdownMenuItem(
            text = { Text(stringResource(R.string.podcast_show_notes)) },
            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.Notes, null) },
            onClick = { onDismiss(); onNotes() },
        )
        if (showPodcastLink) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.podcast_open_podcast)) },
                leadingIcon = { Icon(Icons.Rounded.Podcasts, null) },
                onClick = { onDismiss(); nav.openPodcast(e.podcastId) },
            )
        }
        if (!e.link.isNullOrBlank()) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.podcast_open_website)) },
                leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                onClick = {
                    onDismiss()
                    runCatching {
                        context.startActivity(Intent(Intent.ACTION_VIEW,
                            e.link.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    }
                },
            )
        }
    }
}

/** Episode description rendered from its HTML, with clickable links. */
@Composable
fun EpisodeNotesText(html: String?, color: Color, modifier: Modifier = Modifier) {
    val primary = MaterialTheme.colorScheme.primary
    val text = remember(html, primary) {
        if (html.isNullOrBlank()) AnnotatedString("")
        else {
            // Plain-text descriptions keep their line breaks.
            val source = if ('<' in html) html else html.replace("\n", "<br>")
            AnnotatedString.fromHtml(
                source.replace(Regex("<img[^>]*>", RegexOption.IGNORE_CASE), ""),
                linkStyles = TextLinkStyles(SpanStyle(color = primary)),
            )
        }
    }
    Text(text, style = MaterialTheme.typography.bodyMedium, color = color, modifier = modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShowNotesSheet(item: EpisodeWithPodcast, onDismiss: () -> Unit) {
    val e = item.episode
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PodcastArt(e.imageUrl ?: item.podcastImage, 64.dp)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(item.podcastTitle, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(e.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOfNotNull(formatEpisodeDate(e.pubDate).ifEmpty { null }, e.durationSec.takeIf { it > 0 }?.let { formatTotal(it) }).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            EpisodeNotesText(e.description, MaterialTheme.colorScheme.onSurface)
            Spacer(Modifier.height(16.dp))
        }
    }
}
