package org.sinfonier.playback

import android.os.Bundle
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import org.sinfonier.data.api.Song
import org.sinfonier.data.api.SubsonicClient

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

/** Gives items coming from external controllers a queue id if they lack one. */
fun MediaItem.withQid(): MediaItem {
    if (mediaMetadata.extras?.getString(EXTRA_QID) != null) return this
    val extras = android.os.Bundle(mediaMetadata.extras ?: android.os.Bundle()).apply {
        putString(EXTRA_QID, java.util.UUID.randomUUID().toString())
    }
    return buildUpon().setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build()).build()
}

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
