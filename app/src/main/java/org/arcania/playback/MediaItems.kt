package org.arcania.playback

import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import org.arcania.data.api.Song
import org.arcania.data.api.SubsonicClient

private const val EXTRA_ALBUM_ID = "albumId"
private const val EXTRA_ARTIST_ID = "artistId"
private const val EXTRA_COVER = "coverArt"
private const val EXTRA_STARRED = "starred"
private const val EXTRA_SUFFIX = "suffix"
private const val EXTRA_BITRATE = "bitRate"
private const val EXTRA_DURATION = "duration"
private const val EXTRA_YEAR = "year"
private const val EXTRA_QID = "qid"

/** Unique id of this entry in the queue (the same song can be queued twice). */
val MediaItem.qid: String get() = mediaMetadata.extras?.getString(EXTRA_QID) ?: mediaId

private const val EXTRA_AUTO = "auto"

/** Added automatically by the queue continuation ("keep the music going"). */
val MediaItem.isAuto: Boolean get() = mediaMetadata.extras?.getBoolean(EXTRA_AUTO) == true

fun MediaItem.markedAuto(): MediaItem {
    val extras = Bundle(mediaMetadata.extras ?: Bundle()).apply { putBoolean(EXTRA_AUTO, true) }
    return buildUpon().setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build()).build()
}

/** Gives items coming from external controllers a queue id if they lack one. */
fun MediaItem.withQid(): MediaItem {
    if (mediaMetadata.extras?.getString(EXTRA_QID) != null) return this
    val extras = Bundle(mediaMetadata.extras ?: Bundle()).apply {
        putString(EXTRA_QID, java.util.UUID.randomUUID().toString())
    }
    return buildUpon().setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build()).build()
}

@OptIn(UnstableApi::class)
fun Song.toMediaItem(api: SubsonicClient): MediaItem {
    val extras = Bundle().apply {
        putString(EXTRA_ALBUM_ID, albumId)
        putString(EXTRA_ARTIST_ID, artistId)
        putString(EXTRA_COVER, coverArt)
        putString(EXTRA_STARRED, starred)
        putString(EXTRA_SUFFIX, suffix)
        putInt(EXTRA_BITRATE, bitRate ?: 0)
        putInt(EXTRA_DURATION, duration)
        putInt(EXTRA_YEAR, year ?: 0)
        putString(EXTRA_QID, java.util.UUID.randomUUID().toString())
    }
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(artist)
        .setAlbumTitle(album)
        .setAlbumArtist(artist)
        .setGenre(genre)
        .setTrackNumber(track)
        .setDiscNumber(discNumber)
        .setReleaseYear(year)
        .setDurationMs(duration * 1000L)
        .setArtworkUri(api.coverArtUrl(coverArt, 800)?.toUri())
        .setIsPlayable(true)
        .setIsBrowsable(false)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .setExtras(extras)
        .build()
    return MediaItem.Builder()
        .setMediaId(id)
        .setUri(api.streamUrl(id))
        .setCustomCacheKey(id)
        .setMediaMetadata(metadata)
        .build()
}

/** Rebuilds the Song a MediaItem was created from (used by menus and the lyrics loader). */
fun MediaItem.toSong(): Song {
    val m = mediaMetadata
    val e = m.extras
    return Song(
        id = mediaId,
        title = m.title?.toString().orEmpty(),
        album = m.albumTitle?.toString(),
        albumId = e?.getString(EXTRA_ALBUM_ID),
        artist = m.artist?.toString(),
        artistId = e?.getString(EXTRA_ARTIST_ID),
        track = m.trackNumber,
        discNumber = m.discNumber,
        year = e?.getInt(EXTRA_YEAR)?.takeIf { it > 0 },
        genre = m.genre?.toString(),
        coverArt = e?.getString(EXTRA_COVER),
        duration = e?.getInt(EXTRA_DURATION) ?: ((m.durationMs ?: 0L) / 1000).toInt(),
        bitRate = e?.getInt(EXTRA_BITRATE)?.takeIf { it > 0 },
        suffix = e?.getString(EXTRA_SUFFIX),
        starred = e?.getString(EXTRA_STARRED),
    )
}

// ---------------------------------------------------------------------------- internet radio

const val RADIO_ID_PREFIX = "radio:"
private const val RADIO_PREFIX = RADIO_ID_PREFIX
private const val EXTRA_STREAM = "stream"
private const val EXTRA_STATION = "station"
private const val EXTRA_HOMEPAGE = "homepage"

val MediaItem.isRadio: Boolean get() = mediaId.startsWith(RADIO_PREFIX)
val String.isRadioId: Boolean get() = startsWith(RADIO_PREFIX)

/** Name of the station of a radio item (its title may be the song currently on air). */
val MediaItem.stationName: String? get() = mediaMetadata.extras?.getString(EXTRA_STATION)

/** Stream URL of a radio item, kept in the metadata so it survives crossing the session binder. */
val MediaItem.radioStreamUrl: String? get() = mediaMetadata.extras?.getString(EXTRA_STREAM)

@OptIn(UnstableApi::class)
fun org.arcania.data.api.RadioStation.toMediaItem(): MediaItem {
    val extras = Bundle().apply {
        putString(EXTRA_STREAM, streamUrl)
        putString(EXTRA_STATION, name)
        putString(EXTRA_HOMEPAGE, homePageUrl)
        putString(EXTRA_QID, java.util.UUID.randomUUID().toString())
    }
    val metadata = MediaMetadata.Builder()
        .setTitle(name)
        .setStation(name)
        .setIsPlayable(true)
        .setIsBrowsable(false)
        .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
        .setExtras(extras)
        .build()
    return MediaItem.Builder()
        .setMediaId(RADIO_PREFIX + id)
        .setUri(streamUrl)
        .setCustomCacheKey(RADIO_PREFIX + id)
        .setMediaMetadata(metadata)
        .build()
}

fun MediaItem.toRadioStation(): org.arcania.data.api.RadioStation = org.arcania.data.api.RadioStation(
    id = mediaId.removePrefix(RADIO_PREFIX),
    name = stationName ?: mediaMetadata.title?.toString().orEmpty(),
    streamUrl = radioStreamUrl.orEmpty(),
    homePageUrl = mediaMetadata.extras?.getString(EXTRA_HOMEPAGE),
)

/**
 * The same radio item with "what's on air" from the stream's ICY metadata.
 * "Artist - Title" is split; the station name moves to the subtitle.
 */
fun MediaItem.withStreamTitle(streamTitle: String?): MediaItem {
    val station = stationName ?: return this
    val text = streamTitle?.trim()?.takeIf { it.isNotEmpty() && it != "-" }
    val parts = text?.split(" - ", limit = 2)
    val (artist, title) = when {
        text == null -> null to station
        parts!!.size == 2 && parts[0].isNotBlank() && parts[1].isNotBlank() -> parts[0].trim() to parts[1].trim()
        else -> null to text
    }
    val subtitle = if (text == null) null else listOfNotNull(artist, station).joinToString(" · ")
    if (mediaMetadata.title?.toString() == title && mediaMetadata.artist?.toString() == subtitle) return this
    return buildUpon().setMediaMetadata(
        mediaMetadata.buildUpon().setTitle(title).setArtist(subtitle).build()
    ).build()
}

// ---------------------------------------------------------------------------- podcasts

const val PODCAST_ID_PREFIX = "podcast:"
private const val EXTRA_PODCAST_ID = "podcastId"
private const val EXTRA_PODCAST_TITLE = "podcastTitle"

val MediaItem.isPodcast: Boolean get() = mediaId.startsWith(PODCAST_ID_PREFIX)
val String.isPodcastId: Boolean get() = startsWith(PODCAST_ID_PREFIX)

/** Episode id of a podcast item (null for songs and radio). */
val MediaItem.episodeId: Long? get() = mediaId.episodeId
val String.episodeId: Long? get() = if (isPodcastId) removePrefix(PODCAST_ID_PREFIX).toLongOrNull() else null
val MediaItem.podcastId: Long? get() = mediaMetadata.extras?.getLong(EXTRA_PODCAST_ID, -1L)?.takeIf { it >= 0 }

/** Audio URL of a podcast item, kept in the metadata so it survives crossing the session binder. */
val MediaItem.episodeAudioUrl: String? get() = mediaMetadata.extras?.getString(EXTRA_STREAM)

/** What is needed to rebuild a queued episode after the process was killed. */
@kotlinx.serialization.Serializable
data class SavedEpisode(
    val id: Long,
    val podcastId: Long,
    val title: String,
    val podcastTitle: String,
    val audioUrl: String,
    val imageUrl: String? = null,
    val durationSec: Int = 0,
)

fun org.arcania.data.db.EpisodeWithPodcast.toSaved() = SavedEpisode(
    id = episode.id, podcastId = episode.podcastId, title = episode.title, podcastTitle = podcastTitle,
    audioUrl = episode.audioUrl, imageUrl = episode.imageUrl ?: podcastImage, durationSec = episode.durationSec,
)

fun org.arcania.data.db.EpisodeWithPodcast.toMediaItem(): MediaItem = toSaved().toMediaItem()

@OptIn(UnstableApi::class)
fun SavedEpisode.toMediaItem(): MediaItem {
    val extras = Bundle().apply {
        putString(EXTRA_STREAM, audioUrl)
        putLong(EXTRA_PODCAST_ID, podcastId)
        putString(EXTRA_PODCAST_TITLE, podcastTitle)
        putInt(EXTRA_DURATION, durationSec)
        putString(EXTRA_QID, java.util.UUID.randomUUID().toString())
    }
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(podcastTitle)
        .setAlbumTitle(podcastTitle)
        .setDurationMs(durationSec.takeIf { it > 0 }?.let { it * 1000L })
        .setArtworkUri(imageUrl?.toUri())
        .setIsPlayable(true)
        .setIsBrowsable(false)
        .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
        .setExtras(extras)
        .build()
    return MediaItem.Builder()
        .setMediaId(PODCAST_ID_PREFIX + id)
        .setUri(audioUrl)
        .setCustomCacheKey(PODCAST_ID_PREFIX + id)
        .setMediaMetadata(metadata)
        .build()
}

fun MediaItem.toSavedEpisode(): SavedEpisode? {
    val id = episodeId ?: return null
    val m = mediaMetadata
    return SavedEpisode(
        id = id,
        podcastId = podcastId ?: -1,
        title = m.title?.toString().orEmpty(),
        podcastTitle = m.extras?.getString(EXTRA_PODCAST_TITLE) ?: m.artist?.toString().orEmpty(),
        audioUrl = episodeAudioUrl ?: localConfiguration?.uri?.toString() ?: return null,
        imageUrl = m.artworkUri?.toString(),
        durationSec = ((m.durationMs ?: 0L) / 1000).toInt(),
    )
}

// ---------------------------------------------------------------------------- YouTube (audio only)

const val YOUTUBE_ID_PREFIX = "yt:"

val MediaItem.isYoutube: Boolean get() = mediaId.startsWith(YOUTUBE_ID_PREFIX)
val String.isYoutubeId: Boolean get() = startsWith(YOUTUBE_ID_PREFIX)

/** YouTube video id of an item (null for anything else). */
val String.youtubeVideoId: String? get() = if (isYoutubeId) removePrefix(YOUTUBE_ID_PREFIX) else null

/**
 * The URI is the watch page: the real audio URL expires after a few hours,
 * so the player resolves it when it opens the item.
 */
@OptIn(UnstableApi::class)
fun org.arcania.data.youtube.YouTubeVideo.toMediaItem(): MediaItem {
    val extras = Bundle().apply {
        putInt(EXTRA_DURATION, durationSec)
        putString(EXTRA_QID, java.util.UUID.randomUUID().toString())
    }
    val metadata = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(channel)
        .setDurationMs(durationSec.takeIf { it > 0 }?.let { it * 1000L })
        .setArtworkUri(thumbnailUrl?.toUri())
        .setIsPlayable(true)
        .setIsBrowsable(false)
        .setMediaType(MediaMetadata.MEDIA_TYPE_MUSIC)
        .setExtras(extras)
        .build()
    return MediaItem.Builder()
        .setMediaId(YOUTUBE_ID_PREFIX + id)
        .setUri(org.arcania.data.youtube.YouTubeRepository.watchUrl(id))
        .setCustomCacheKey(YOUTUBE_ID_PREFIX + id)
        .setMediaMetadata(metadata)
        .build()
}

fun MediaItem.toYouTubeVideo(): org.arcania.data.youtube.YouTubeVideo? {
    val id = mediaId.youtubeVideoId ?: return null
    val m = mediaMetadata
    return org.arcania.data.youtube.YouTubeVideo(
        id = id,
        title = m.title?.toString().orEmpty(),
        channel = m.artist?.toString(),
        thumbnailUrl = m.artworkUri?.toString(),
        durationSec = ((m.durationMs ?: 0L) / 1000).toInt(),
    )
}
