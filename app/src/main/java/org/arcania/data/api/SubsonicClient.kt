package org.arcania.data.api

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.arcania.data.ServerCredentials
import java.security.MessageDigest
import java.security.SecureRandom

class SubsonicException(val code: Int, message: String) : Exception(message)

enum class AlbumListType(val apiValue: String) {
    NEWEST("newest"),
    RECENT("recent"),
    FREQUENT("frequent"),
    RANDOM("random"),
    STARRED("starred"),
    BY_NAME("alphabeticalByName"),
    BY_ARTIST("alphabeticalByArtist"),
    BY_YEAR("byYear"),
}

/**
 * Minimal coroutine-based Subsonic client. Every call is authenticated with the
 * token+salt scheme (API >= 1.13), which Navidrome supports.
 */
class SubsonicClient(
    private val http: OkHttpClient,
    private val credentials: () -> ServerCredentials?,
    private val folders: () -> Set<String>,
    private val maxBitRate: () -> Int,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
        explicitNulls = false
    }

    // ---------------------------------------------------------------- URLs

    private fun base(creds: ServerCredentials, method: String): HttpUrl.Builder =
        creds.baseUrl.trimEnd('/').toHttpUrl().newBuilder()
            .addPathSegment("rest")
            .addPathSegment(method)
            .addQueryParameter("u", creds.username)
            .addQueryParameter("t", creds.token)
            .addQueryParameter("s", creds.salt)
            .addQueryParameter("v", API_VERSION)
            .addQueryParameter("c", CLIENT_NAME)
            .addQueryParameter("f", "json")

    fun streamUrl(songId: String): String? {
        val creds = credentials() ?: return null
        return base(creds, "stream").apply {
            addQueryParameter("id", songId)
            val br = maxBitRate()
            if (br > 0) {
                addQueryParameter("maxBitRate", br.toString())
                addQueryParameter("format", "opus")
            }
        }.build().toString()
    }

    /** Original file, used for offline downloads. */
    fun downloadUrl(songId: String): String? {
        val creds = credentials() ?: return null
        return base(creds, "download").addQueryParameter("id", songId).build().toString()
    }

    fun coverArtUrl(coverArtId: String?, size: Int = 512): String? {
        if (coverArtId.isNullOrBlank()) return null
        val creds = credentials() ?: return null
        return base(creds, "getCoverArt")
            .addQueryParameter("id", coverArtId)
            .addQueryParameter("size", size.toString())
            .build().toString()
    }

    // ---------------------------------------------------------------- core

    /** Told whether each request reached the server (false = network-level failure). */
    @Volatile var reachability: ((Boolean) -> Unit)? = null

    private suspend fun call(
        method: String,
        creds: ServerCredentials? = credentials(),
        withFolders: Boolean = false,
        folderOverride: String? = null,
        params: HttpUrl.Builder.() -> Unit = {},
    ): SubsonicResponse = withContext(Dispatchers.IO) {
        creds ?: throw SubsonicException(-1, "Not logged in")
        val url = base(creds, method).apply {
            if (folderOverride != null) addQueryParameter("musicFolderId", folderOverride)
            else if (withFolders) folders().forEach { addQueryParameter("musicFolderId", it) }
            params()
        }.build()
        val response = try {
            http.newCall(Request.Builder().url(url).build()).execute()
        } catch (e: java.io.IOException) {
            reachability?.invoke(false)
            throw e
        }
        reachability?.invoke(true)
        response.use {
            if (!it.isSuccessful) throw SubsonicException(it.code, "HTTP ${it.code}")
            val body = it.body.string()
            val parsed = json.decodeFromString(SubsonicEnvelope.serializer(), body).response
            if (parsed.status != "ok") {
                throw SubsonicException(parsed.error?.code ?: -1, parsed.error?.message ?: "Unknown error")
            }
            parsed
        }
    }

    private fun HttpUrl.Builder.p(name: String, value: Any?) {
        if (value != null) addQueryParameter(name, value.toString())
    }

    // ---------------------------------------------------------------- API

    suspend fun ping(creds: ServerCredentials): SubsonicResponse = call("ping", creds)

    suspend fun musicFolders(): List<MusicFolder> =
        call("getMusicFolders").musicFolders?.musicFolder.orEmpty()

    suspend fun albumList(type: AlbumListType, size: Int = 30, offset: Int = 0): List<Album> =
        call("getAlbumList2", withFolders = true) {
            p("type", type.apiValue); p("size", size); p("offset", offset)
            if (type == AlbumListType.BY_YEAR) { p("fromYear", 3000); p("toYear", 0) }
        }.albumList2?.album.orEmpty()

    suspend fun album(id: String): AlbumWithSongs =
        call("getAlbum") { p("id", id) }.album ?: throw SubsonicException(70, "Album not found")

    suspend fun song(id: String): Song? = call("getSong") { p("id", id) }.song

    suspend fun artists(): List<Artist> =
        call("getArtists", withFolders = true).artists?.index.orEmpty().flatMap { it.artist }

    suspend fun artist(id: String): ArtistWithAlbums =
        call("getArtist") { p("id", id) }.artist ?: throw SubsonicException(70, "Artist not found")

    suspend fun artistInfo(id: String): ArtistInfo? =
        runCatching { call("getArtistInfo2") { p("id", id) }.artistInfo2 }.getOrNull()

    suspend fun topSongs(artistName: String, count: Int = 10): List<Song> =
        runCatching { call("getTopSongs") { p("artist", artistName); p("count", count) }.topSongs?.song.orEmpty() }
            .getOrDefault(emptyList())

    suspend fun playlists(): List<Playlist> = call("getPlaylists").playlists?.playlist.orEmpty()

    suspend fun playlist(id: String): PlaylistWithSongs =
        call("getPlaylist") { p("id", id) }.playlist ?: throw SubsonicException(70, "Playlist not found")

    suspend fun createPlaylist(name: String, songIds: List<String>) {
        call("createPlaylist") { p("name", name); songIds.forEach { p("songId", it) } }
    }

    suspend fun addToPlaylist(playlistId: String, songIds: List<String>) {
        call("updatePlaylist") { p("playlistId", playlistId); songIds.forEach { p("songIdToAdd", it) } }
    }

    // ---------------------------------------------------------------- internet radio

    suspend fun radioStations(): List<RadioStation> =
        call("getInternetRadioStations").internetRadioStations?.internetRadioStation.orEmpty()

    suspend fun createRadioStation(name: String, streamUrl: String, homePageUrl: String?) {
        call("createInternetRadioStation") { p("name", name); p("streamUrl", streamUrl); p("homepageUrl", homePageUrl) }
    }

    suspend fun updateRadioStation(id: String, name: String, streamUrl: String, homePageUrl: String?) {
        call("updateInternetRadioStation") {
            p("id", id); p("name", name); p("streamUrl", streamUrl); p("homepageUrl", homePageUrl)
        }
    }

    suspend fun deleteRadioStation(id: String) {
        call("deleteInternetRadioStation") { p("id", id) }
    }

    /** Whether the logged in user may manage server-wide things like radio stations. */
    suspend fun isAdmin(): Boolean {
        val user = credentials()?.username ?: return false
        return call("getUser") { p("username", user) }.user?.adminRole == true
    }

    suspend fun search(
        query: String,
        artistCount: Int = 10,
        albumCount: Int = 20,
        songCount: Int = 40,
        songOffset: Int = 0,
    ): SearchResult = call("search3", withFolders = true) {
        p("query", query)
        p("artistCount", artistCount); p("albumCount", albumCount)
        p("songCount", songCount); p("songOffset", songOffset)
    }.searchResult3 ?: SearchResult()

    /** Navidrome returns every song for an empty query, which gives us a paged "all songs" list. */
    suspend fun songs(offset: Int, size: Int = 100): List<Song> =
        search("", artistCount = 0, albumCount = 0, songCount = size, songOffset = offset).song

    suspend fun randomSongs(size: Int = 100): List<Song> =
        call("getRandomSongs", withFolders = true) { p("size", size) }.randomSongs?.song.orEmpty()

    /** Starred items across every library (not just the selected ones). */
    suspend fun starredAll(): Starred = call("getStarred2").starred2 ?: Starred()

    suspend fun starred(): Starred = call("getStarred2", withFolders = true).starred2 ?: Starred()

    suspend fun setStarred(id: String, starred: Boolean, kind: StarKind = StarKind.SONG) {
        val param = when (kind) {
            StarKind.SONG -> "id"; StarKind.ALBUM -> "albumId"; StarKind.ARTIST -> "artistId"
        }
        call(if (starred) "star" else "unstar") { p(param, id) }
    }

    // ---- sync helpers: explicit library (music folder) per call

    suspend fun albumPage(folderId: String, offset: Int, size: Int): List<Album> =
        call("getAlbumList2", folderOverride = folderId) {
            p("type", AlbumListType.BY_NAME.apiValue); p("size", size); p("offset", offset)
        }.albumList2?.album.orEmpty()

    suspend fun songPage(folderId: String, offset: Int, size: Int): List<Song> =
        call("search3", folderOverride = folderId) {
            p("query", ""); p("artistCount", 0); p("albumCount", 0)
            p("songCount", size); p("songOffset", offset)
        }.searchResult3?.song.orEmpty()

    suspend fun scanStatus(): ScanStatus? = runCatching { call("getScanStatus").scanStatus }.getOrNull()

    suspend fun albumListIn(folderId: String, type: AlbumListType, size: Int): List<Album> =
        call("getAlbumList2", folderOverride = folderId) { p("type", type.apiValue); p("size", size) }.albumList2?.album.orEmpty()

    suspend fun artistsIn(folderId: String): List<Artist> =
        call("getArtists", folderOverride = folderId).artists?.index.orEmpty().flatMap { it.artist }

    suspend fun similarSongs(id: String, count: Int = 30): List<Song> =
        runCatching { call("getSimilarSongs2") { p("id", id); p("count", count) }.similarSongs2?.song.orEmpty() }
            .getOrDefault(emptyList())

    suspend fun scrobble(id: String, submission: Boolean, time: Long? = null) {
        call("scrobble") { p("id", id); p("submission", submission); p("time", time) }
    }

    /** OpenSubsonic structured lyrics, falling back to the legacy getLyrics endpoint. */
    suspend fun lyrics(song: Song): List<StructuredLyrics> {
        val structured = runCatching {
            call("getLyricsBySongId") { p("id", song.id) }.lyricsList?.structuredLyrics.orEmpty()
        }.getOrDefault(emptyList())
        if (structured.any { it.line.isNotEmpty() }) return structured

        val legacy = runCatching {
            call("getLyrics") { p("artist", song.artist); p("title", song.title) }.lyrics?.value
        }.getOrNull()
        return if (legacy.isNullOrBlank()) emptyList() else listOf(parseLrc(legacy))
    }

    companion object {
        const val API_VERSION = "1.16.1"
        const val CLIENT_NAME = "Arcania"

        fun buildCredentials(baseUrl: String, user: String, password: String): ServerCredentials {
            val saltBytes = ByteArray(8).also { SecureRandom().nextBytes(it) }
            val salt = saltBytes.joinToString("") { "%02x".format(it) }
            val md5 = MessageDigest.getInstance("MD5").digest((password + salt).toByteArray())
            val token = md5.joinToString("") { "%02x".format(it) }
            var url = baseUrl.trim().trimEnd('/')
            if (!url.startsWith("http://") && !url.startsWith("https://")) url = "https://$url"
            return ServerCredentials(url, user.trim(), token, salt)
        }

        private val lrcTime = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

        /** Parses LRC text. If no timestamps are found, returns unsynced lines. */
        fun parseLrc(text: String): StructuredLyrics {
            val lines = mutableListOf<LyricLine>()
            var synced = false
            text.lineSequence().forEach { raw ->
                val matches = lrcTime.findAll(raw).toList()
                if (matches.isEmpty()) {
                    if (!raw.trimStart().startsWith("[")) lines += LyricLine(null, raw.trim())
                } else {
                    synced = true
                    val value = raw.substring(matches.last().range.last + 1).trim()
                    matches.forEach { m ->
                        val min = m.groupValues[1].toLong()
                        val sec = m.groupValues[2].toLong()
                        val frac = m.groupValues[3].let { f ->
                            when (f.length) { 0 -> 0L; 1 -> f.toLong() * 100; 2 -> f.toLong() * 10; else -> f.take(3).toLong() }
                        }
                        lines += LyricLine((min * 60 + sec) * 1000 + frac, value)
                    }
                }
            }
            val result = if (synced) lines.filter { it.start != null }.sortedBy { it.start } else lines
            return StructuredLyrics(synced = synced, line = result)
        }
    }
}

enum class StarKind { SONG, ALBUM, ARTIST }
