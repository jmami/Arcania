package org.arcania.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import org.arcania.data.api.Album
import org.arcania.data.api.Artist
import org.arcania.data.api.Playlist
import org.arcania.data.api.Song
import java.time.OffsetDateTime

/*
 * Local mirror of the server library. Every synced row carries the timestamp of
 * the sync that last saw it ([syncStamp]) so rows that disappeared from the
 * server can be pruned at the end of a sync.
 */

@Entity(tableName = "folders")
data class FolderEntity(@PrimaryKey val id: String, val name: String)

@Entity(
    tableName = "songs",
    indices = [Index("albumId"), Index("artistId"), Index("folderId"), Index("created"), Index("year"), Index("genre")],
)
data class SongEntity(
    @PrimaryKey val id: String,
    val title: String,
    val album: String?,
    val albumId: String?,
    val artist: String?,
    val artistId: String?,
    val track: Int?,
    val discNumber: Int?,
    val year: Int?,
    val genre: String?,
    val coverArt: String?,
    val duration: Int,
    val bitRate: Int?,
    val suffix: String?,
    val contentType: String?,
    val size: Long?,
    val starred: Boolean,
    val playCount: Long,
    val played: Long?,
    val created: Long?,
    val folderId: String?,
    val syncStamp: Long,
    /** Lower-case, accent-free "title artist album" used for searching. */
    @ColumnInfo(defaultValue = "") val search: String = "",
    /** MusicBrainz recording id, when the file is tagged (v6). */
    @ColumnInfo(defaultValue = "NULL") val musicBrainzId: String? = null,
)

@Entity(
    tableName = "albums",
    indices = [Index("artistId"), Index("folderId"), Index("created"), Index("played")],
)
data class AlbumEntity(
    @PrimaryKey val id: String,
    val name: String,
    val artist: String?,
    val artistId: String?,
    val coverArt: String?,
    val songCount: Int,
    val duration: Int,
    val year: Int?,
    val genre: String?,
    val starred: Boolean,
    val playCount: Long,
    val played: Long?,
    val created: Long?,
    val folderId: String?,
    val syncStamp: Long,
    @ColumnInfo(defaultValue = "") val search: String = "",
)

@Entity(tableName = "artists")
data class ArtistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val coverArt: String?,
    val albumCount: Int,
    val starred: Boolean,
    val syncStamp: Long,
    @ColumnInfo(defaultValue = "") val search: String = "",
)

@Entity(tableName = "artist_folders", primaryKeys = ["artistId", "folderId"])
data class ArtistFolderEntity(val artistId: String, val folderId: String)

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @PrimaryKey val id: String,
    val name: String,
    val comment: String?,
    val owner: String?,
    val songCount: Int,
    val duration: Int,
    val coverArt: String?,
    val changed: String?,
    /** Keep every song of this playlist downloaded. */
    val offline: Boolean = false,
    val syncStamp: Long,
)

@Entity(tableName = "playlist_songs", primaryKeys = ["playlistId", "position"], indices = [Index("songId")])
data class PlaylistSongEntity(val playlistId: String, val position: Int, val songId: String)

object DownloadState {
    const val QUEUED = 0
    const val DOWNLOADING = 1
    const val DONE = 2
    const val FAILED = 3
}

@Entity(tableName = "downloads", indices = [Index("state")])
data class DownloadEntity(
    @PrimaryKey val songId: String,
    val state: Int,
    val path: String? = null,
    val bytes: Long = 0,
    val progress: Float = 0f,
    val addedAt: Long = System.currentTimeMillis(),
)

/** Server writes made while offline, replayed on the next sync. */
@Entity(tableName = "pending_actions")
data class PendingActionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val targetId: String,
    val value: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
) {
    companion object {
        const val STAR = "star"
        const val UNSTAR = "unstar"
        const val SCROBBLE = "scrobble"
    }
}

/**
 * Songs left out of mixes and of the automatic queue continuation. A table of
 * its own so library syncs never overwrite the choice; device-only.
 */
@Entity(tableName = "mix_exclusions")
data class MixExclusionEntity(@PrimaryKey val songId: String, val createdAt: Long = System.currentTimeMillis())

/**
 * Internet radio stations. Server stations use the server id; stations created
 * on the device get a "local-" id until (and unless) they reach the server.
 */
@Entity(tableName = "radios")
data class RadioEntity(
    @PrimaryKey val id: String,
    val name: String,
    val streamUrl: String,
    val homePageUrl: String?,
    /** [SYNCED], [CREATE], [UPDATE] or [DELETE]: what still has to be pushed to the server. */
    val pending: Int = SYNCED,
    /** Kept on this device only (the user can't manage server stations, or chose so). */
    val localOnly: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
) {
    val isLocal get() = id.startsWith(LOCAL_PREFIX)

    companion object {
        const val SYNCED = 0
        const val CREATE = 1
        const val UPDATE = 2
        const val DELETE = 3
        const val LOCAL_PREFIX = "local-"
    }
}

// ------------------------------------------------------------------ mapping

private val diacritics = Regex("\\p{Mn}+")

/** Lower-case and strip accents so "cancion" matches "Canción". */
fun normalizeSearch(text: String): String =
    java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFD).replace(diacritics, "")

fun parseDate(value: String?): Long? =
    value?.let { runCatching { OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }

private fun Long?.toIso(): String? = this?.let { java.time.Instant.ofEpochMilli(it).toString() }

fun Song.toEntity(folderId: String?, stamp: Long) = SongEntity(
    id, title, album, albumId, artist, artistId, track, discNumber, year, genre, coverArt, duration,
    bitRate, suffix, contentType, size, starred != null, playCount ?: 0, parseDate(played), parseDate(created),
    folderId, stamp, normalizeSearch(listOfNotNull(title, artist, album).joinToString(" ")),
    musicBrainzId = musicBrainzId?.takeIf { it.isNotBlank() },
)

fun SongEntity.toSong() = Song(
    id = id, title = title, album = album, albumId = albumId, artist = artist, artistId = artistId,
    track = track, discNumber = discNumber, year = year, genre = genre, coverArt = coverArt,
    duration = duration, bitRate = bitRate, suffix = suffix, contentType = contentType,
    starred = if (starred) "1" else null, playCount = playCount, size = size,
    created = created.toIso(), played = played.toIso(), musicBrainzId = musicBrainzId,
)

fun Album.toEntity(folderId: String?, stamp: Long) = AlbumEntity(
    id, name, artist, artistId, coverArt, songCount, duration, year, genre, starred != null,
    playCount ?: 0, parseDate(played), parseDate(created), folderId, stamp,
    normalizeSearch(listOfNotNull(name, artist).joinToString(" ")),
)

fun AlbumEntity.toAlbum() = Album(
    id = id, name = name, artist = artist, artistId = artistId, coverArt = coverArt, songCount = songCount,
    duration = duration, year = year, genre = genre, starred = if (starred) "1" else null, playCount = playCount,
    created = created.toIso(), played = played.toIso(),
)

fun Artist.toEntity(stamp: Long) = ArtistEntity(id, name, coverArt, albumCount, starred != null, stamp, normalizeSearch(name))
fun ArtistEntity.toArtist() = Artist(id = id, name = name, coverArt = coverArt, albumCount = albumCount, starred = if (starred) "1" else null)

fun Playlist.toEntity(offline: Boolean, stamp: Long) =
    PlaylistEntity(id, name, comment, owner, songCount, duration, coverArt, changed, offline, stamp)

fun RadioEntity.toStation() = org.arcania.data.api.RadioStation(id, name, streamUrl, homePageUrl)

fun PlaylistEntity.toPlaylist() = Playlist(id, name, comment, owner, songCount, duration, coverArt, changed)

/** Query results. */
data class YearBucket(val decade: Int, val count: Int)
data class GenreCount(val genre: String, val count: Int)
