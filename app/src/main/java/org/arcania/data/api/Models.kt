package org.arcania.data.api

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.jsonPrimitive

/**
 * Data model for the Subsonic / OpenSubsonic REST API as served by Navidrome.
 * Only the fields the app actually uses are declared; unknown keys are ignored.
 */

@Serializable
data class SubsonicEnvelope(
    @SerialName("subsonic-response") val response: SubsonicResponse,
)

@Serializable
data class SubsonicResponse(
    val status: String,
    val version: String? = null,
    val type: String? = null,
    val serverVersion: String? = null,
    val openSubsonic: Boolean = false,
    val error: SubsonicError? = null,
    val musicFolders: MusicFolders? = null,
    val albumList2: AlbumList? = null,
    val album: AlbumWithSongs? = null,
    val artists: ArtistsIndex? = null,
    val artist: ArtistWithAlbums? = null,
    val artistInfo2: ArtistInfo? = null,
    val topSongs: SongList? = null,
    val playlists: Playlists? = null,
    val playlist: PlaylistWithSongs? = null,
    val searchResult3: SearchResult? = null,
    val randomSongs: SongList? = null,
    val similarSongs2: SongList? = null,
    val starred2: Starred? = null,
    val lyricsList: LyricsList? = null,
    val lyrics: PlainLyrics? = null,
    val internetRadioStations: InternetRadioStations? = null,
    val user: SubsonicUser? = null,
    val song: Song? = null,
    val scanStatus: ScanStatus? = null,
)

@Serializable
data class ScanStatus(
    val scanning: Boolean = false,
    val count: Long = 0,
    val folderCount: Long = 0,
    /** Navidrome extension: when the last scan finished. */
    val lastScan: String? = null,
)

@Serializable
data class InternetRadioStations(val internetRadioStation: List<RadioStation> = emptyList())

@Serializable
data class RadioStation(
    @Serializable(with = FlexibleStringSerializer::class) val id: String,
    val name: String = "",
    val streamUrl: String = "",
    val homePageUrl: String? = null,
)

@Serializable
data class SubsonicUser(val username: String? = null, val adminRole: Boolean = false)

@Serializable
data class SubsonicError(val code: Int = 0, val message: String? = null)

/** Some servers send ids as numbers, others as strings. Accept both. */
object FlexibleStringSerializer : KSerializer<String> {
    override val descriptor = PrimitiveSerialDescriptor("FlexibleString", PrimitiveKind.STRING)
    override fun deserialize(decoder: Decoder): String =
        if (decoder is JsonDecoder) decoder.decodeJsonElement().jsonPrimitive.content
        else decoder.decodeString()

    override fun serialize(encoder: Encoder, value: String) = encoder.encodeString(value)
}

@Serializable
data class MusicFolders(val musicFolder: List<MusicFolder> = emptyList())

@Serializable
data class MusicFolder(
    @Serializable(with = FlexibleStringSerializer::class) val id: String,
    val name: String? = null,
)

@Serializable
data class Song(
    val id: String,
    val title: String = "",
    val album: String? = null,
    val albumId: String? = null,
    val artist: String? = null,
    val artistId: String? = null,
    val track: Int? = null,
    val discNumber: Int? = null,
    val year: Int? = null,
    val genre: String? = null,
    val coverArt: String? = null,
    val duration: Int = 0,
    val bitRate: Int? = null,
    val suffix: String? = null,
    val contentType: String? = null,
    val starred: String? = null,
    val playCount: Long? = null,
    val isDir: Boolean = false,
    val size: Long? = null,
    val created: String? = null,
    val played: String? = null,
    /** OpenSubsonic: every artist credited on the track (may be several). */
    val artists: List<ArtistRef>? = null,
    /** OpenSubsonic: the MusicBrainz recording id, when the file is tagged. */
    val musicBrainzId: String? = null,
) {
    val isStarred get() = starred != null
}

@Serializable
data class ArtistRef(
    @Serializable(with = FlexibleStringSerializer::class) val id: String,
    val name: String = "",
)

@Serializable
data class Album(
    val id: String,
    val name: String = "",
    val artist: String? = null,
    val artistId: String? = null,
    val coverArt: String? = null,
    val songCount: Int = 0,
    val duration: Int = 0,
    val year: Int? = null,
    val genre: String? = null,
    val starred: String? = null,
    val playCount: Long? = null,
    val created: String? = null,
    val played: String? = null,
)

@Serializable
data class AlbumWithSongs(
    val id: String,
    val name: String = "",
    val artist: String? = null,
    val artistId: String? = null,
    val coverArt: String? = null,
    val songCount: Int = 0,
    val duration: Int = 0,
    val year: Int? = null,
    val genre: String? = null,
    val starred: String? = null,
    val song: List<Song> = emptyList(),
) {
    fun toAlbum() = Album(id, name, artist, artistId, coverArt, songCount, duration, year, genre, starred)
}

@Serializable
data class AlbumList(val album: List<Album> = emptyList())

@Serializable
data class Artist(
    val id: String,
    val name: String = "",
    val coverArt: String? = null,
    val albumCount: Int = 0,
    val artistImageUrl: String? = null,
    val starred: String? = null,
)

@Serializable
data class ArtistsIndex(val index: List<ArtistIndexEntry> = emptyList())

@Serializable
data class ArtistIndexEntry(val name: String = "", val artist: List<Artist> = emptyList())

@Serializable
data class ArtistWithAlbums(
    val id: String,
    val name: String = "",
    val coverArt: String? = null,
    val albumCount: Int = 0,
    val artistImageUrl: String? = null,
    val starred: String? = null,
    val album: List<Album> = emptyList(),
)

@Serializable
data class ArtistInfo(
    val biography: String? = null,
    val largeImageUrl: String? = null,
    val mediumImageUrl: String? = null,
)

@Serializable
data class SongList(val song: List<Song> = emptyList())

@Serializable
data class Playlists(val playlist: List<Playlist> = emptyList())

@Serializable
data class Playlist(
    val id: String,
    val name: String = "",
    val comment: String? = null,
    val owner: String? = null,
    val songCount: Int = 0,
    val duration: Int = 0,
    val coverArt: String? = null,
    val changed: String? = null,
)

@Serializable
data class PlaylistWithSongs(
    val id: String,
    val name: String = "",
    val comment: String? = null,
    val owner: String? = null,
    val songCount: Int = 0,
    val duration: Int = 0,
    val coverArt: String? = null,
    val entry: List<Song> = emptyList(),
)

@Serializable
data class SearchResult(
    val artist: List<Artist> = emptyList(),
    val album: List<Album> = emptyList(),
    val song: List<Song> = emptyList(),
)

@Serializable
data class Starred(
    val artist: List<Artist> = emptyList(),
    val album: List<Album> = emptyList(),
    val song: List<Song> = emptyList(),
)

@Serializable
data class LyricsList(val structuredLyrics: List<StructuredLyrics> = emptyList())

@Serializable
data class StructuredLyrics(
    val lang: String? = null,
    val synced: Boolean = false,
    val offset: Long = 0,
    val line: List<LyricLine> = emptyList(),
)

@Serializable
data class LyricLine(val start: Long? = null, val value: String = "")

@Serializable
data class PlainLyrics(val artist: String? = null, val title: String? = null, val value: String? = null)
