package org.arcania.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.arcania.data.api.Album
import org.arcania.data.api.Playlist
import org.arcania.data.api.Song
import org.arcania.data.api.StarKind
import org.arcania.data.api.SubsonicClient
import org.arcania.data.db.PendingActionEntity
import org.arcania.data.db.ArcaniaDatabase
import org.arcania.data.db.toAlbum
import org.arcania.data.db.toArtist
import org.arcania.data.db.toPlaylist
import org.arcania.data.db.toSong

/** What the user is allowed to see right now. */
data class LibraryFilter(val folders: Set<String>, val offline: Boolean) {
    val all get() = folders.isEmpty()
}

/** Years either side of the seed song that count as the same era. */
private const val YEAR_SPAN = 3

enum class AlbumOrder { NAME, ARTIST, NEWEST, YEAR, MOST_PLAYED, RECENT, RANDOM }

/**
 * Single entry point for library data. Browsing is served from the local
 * database (filled by [SyncManager]); writes go to the server and are queued
 * in `pending_actions` when the server can't be reached.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class LibraryRepository(
    private val db: ArcaniaDatabase,
    private val api: SubsonicClient,
    settings: SettingsRepository,
    network: NetworkMonitor,
    scope: CoroutineScope,
) {
    val filter: StateFlow<LibraryFilter> =
        combine(settings.settings, network.online) { s, online ->
            LibraryFilter(s.selectedFolders, s.offlineMode || !online)
        }.distinctUntilChanged().stateIn(scope, SharingStarted.Eagerly, LibraryFilter(emptySet(), false))

    private fun <T> filtered(block: (LibraryFilter) -> Flow<T>): Flow<T> = filter.flatMapLatest(block)

    val songCount: Flow<Int> = db.songs().count()
    val folders = db.folders().all()

    // ------------------------------------------------------------------ albums

    fun albums(order: AlbumOrder): Flow<List<Album>> = filtered { f ->
        val a = db.albums()
        when (order) {
            AlbumOrder.NAME -> a.byName(f.all, f.folders, f.offline)
            AlbumOrder.ARTIST -> a.byArtistName(f.all, f.folders, f.offline)
            AlbumOrder.NEWEST -> a.newest(f.all, f.folders, f.offline, Int.MAX_VALUE)
            AlbumOrder.YEAR -> a.byYear(f.all, f.folders, f.offline)
            AlbumOrder.MOST_PLAYED -> a.mostPlayed(f.all, f.folders, f.offline, Int.MAX_VALUE)
            AlbumOrder.RECENT -> a.recentlyPlayed(f.all, f.folders, f.offline, Int.MAX_VALUE)
            AlbumOrder.RANDOM -> flow { emit(a.random(f.all, f.folders, f.offline, 1000)) }
        }.map { list -> list.map { it.toAlbum() } }
    }

    fun recentlyAddedAlbums(limit: Int = 20) = filtered { f -> db.albums().newest(f.all, f.folders, f.offline, limit) }.map { l -> l.map { it.toAlbum() } }
    fun recentlyPlayedAlbums(limit: Int = 20) = filtered { f -> db.albums().recentlyPlayed(f.all, f.folders, f.offline, limit) }.map { l -> l.map { it.toAlbum() } }
    fun mostPlayedAlbums(limit: Int = 20) = filtered { f -> db.albums().mostPlayed(f.all, f.folders, f.offline, limit) }.map { l -> l.map { it.toAlbum() } }
    fun starredAlbums() = filtered { f -> db.albums().starred(f.all, f.folders, f.offline) }.map { l -> l.map { it.toAlbum() } }

    suspend fun randomAlbums(limit: Int): List<Album> = filter.value.let { f -> db.albums().random(f.all, f.folders, f.offline, limit).map { it.toAlbum() } }

    suspend fun forgottenAlbums(limit: Int): List<Album> = filter.value.let { f ->
        val monthAgo = System.currentTimeMillis() - 60L * 24 * 3600 * 1000
        db.albums().forgotten(monthAgo, f.all, f.folders, f.offline, limit).map { it.toAlbum() }
    }

    fun album(id: String): Flow<Album?> = db.albums().get(id).map { it?.toAlbum() }
    fun albumSongs(id: String): Flow<List<Song>> = db.songs().byAlbum(id).map { l -> l.map { it.toSong() } }

    fun artistAlbums(artistId: String) = filtered { f -> db.albums().byArtist(artistId, f.all, f.folders, f.offline) }.map { l -> l.map { it.toAlbum() } }

    // ------------------------------------------------------------------ artists

    fun artists() = filtered { f -> db.artists().all(f.all, f.folders, f.offline) }.map { l -> l.map { it.toArtist() } }
    fun artist(id: String) = db.artists().get(id).map { it?.toArtist() }
    suspend fun randomArtists(limit: Int) = filter.value.let { f -> db.artists().random(f.all, f.folders, f.offline, limit).map { it.toArtist() } }
    fun starredArtists() = filtered { f -> db.artists().starred(f.all, f.folders, f.offline) }.map { l -> l.map { it.toArtist() } }
    fun artistTopSongs(artistId: String, limit: Int = 10) = filtered { f -> db.songs().topByArtist(artistId, f.all, f.folders, f.offline, limit) }.map { l -> l.map { it.toSong() } }
    suspend fun artistSongs(artistId: String) = filter.value.let { f -> db.songs().allByArtist(artistId, f.all, f.folders, f.offline).map { it.toSong() } }

    // ------------------------------------------------------------------ songs

    fun songs(limit: Int) = filtered { f -> db.songs().all(f.all, f.folders, f.offline, limit) }.map { l -> l.map { it.toSong() } }
    fun songTitles() = filtered { f -> db.songs().titles(f.all, f.folders, f.offline) }
    fun starredSongs() = filtered { f -> db.songs().starred(f.all, f.folders, f.offline) }.map { l -> l.map { it.toSong() } }
    fun recentlyAddedSongs(limit: Int = 20) = filtered { f -> db.songs().recentlyAdded(f.all, f.folders, f.offline, limit) }.map { l -> l.map { it.toSong() } }
    fun decades() = filtered { f -> db.songs().decades(f.all, f.folders, f.offline) }
    fun genres(limit: Int = 12) = filtered { f -> db.songs().genres(f.all, f.folders, f.offline, limit) }

    // ------------------------------------------------------------------ playlists

    val playlists: Flow<List<PlaylistItem>> = db.playlists().all().map { l -> l.map { PlaylistItem(it.toPlaylist(), it.offline) } }
    fun playlist(id: String) = db.playlists().get(id).map { it?.let { e -> PlaylistItem(e.toPlaylist(), e.offline) } }
    fun playlistSongs(id: String) = db.playlists().songs(id).map { l -> l.map { it.toSong() } }
    suspend fun setPlaylistOffline(id: String, offline: Boolean) = db.playlists().setOffline(id, offline)
    suspend fun playlistSongIds(id: String) = db.playlists().songIds(id)

    // ------------------------------------------------------------------ search

    fun searchSongs(q: String, limit: Int = 50) = filtered { f -> db.songs().search(org.arcania.data.db.normalizeSearch(q), f.all, f.folders, f.offline, limit) }.map { l -> l.map { it.toSong() } }
    fun searchAlbums(q: String) = filtered { f -> db.albums().search(org.arcania.data.db.normalizeSearch(q), f.all, f.folders, f.offline, 30) }.map { l -> l.map { it.toAlbum() } }
    fun searchArtists(q: String) = filtered { f -> db.artists().search(org.arcania.data.db.normalizeSearch(q), f.all, f.folders, f.offline, 20) }.map { l -> l.map { it.toArtist() } }

    // ------------------------------------------------------------------ mixes

    /** Ids of songs excluded from mixes and from the queue continuation. */
    val mixExclusions: StateFlow<Set<String>> = db.mixExclusions().ids().map { it.toSet() }
        .stateIn(scope, SharingStarted.Eagerly, emptySet())

    suspend fun setIncludedInMixes(songId: String, included: Boolean) {
        if (included) db.mixExclusions().remove(songId)
        else db.mixExclusions().add(org.arcania.data.db.MixExclusionEntity(songId))
    }

    suspend fun trackMix(size: Int = 100): List<Song> =
        filter.value.let { f -> db.songs().random(f.all, f.folders, f.offline, size).map { it.toSong() } }

    suspend fun favouritesMix(size: Int = 100): List<Song> =
        filter.value.let { f -> db.songs().randomStarred(f.all, f.folders, f.offline, size).map { it.toSong() } }

    suspend fun decadeMix(decade: Int, size: Int = 100): List<Song> =
        filter.value.let { f -> db.songs().randomByYears(decade, decade + 9, f.all, f.folders, f.offline, size).map { it.toSong() } }

    suspend fun genreMix(genre: String, size: Int = 100): List<Song> =
        filter.value.let { f -> db.songs().randomByGenre(genre, f.all, f.folders, f.offline, size).map { it.toSong() } }

    /** A handful of random albums, each played in track order. */
    suspend fun albumMix(albums: Int = 6): List<Song> {
        val f = filter.value
        val downloaded = if (f.offline) db.downloads().done().map { it.songId }.toSet() else null
        return db.albums().random(f.all, f.folders, f.offline, albums).flatMap { a ->
            db.songs().byAlbumNow(a.id).filter { downloaded == null || it.id in downloaded }.map { it.toSong() }
        }.let { songs ->
            val excluded = db.mixExclusions().idsNow().toSet()
            songs.filter { it.id !in excluded }
        }
    }

    /**
     * Songs to keep playing after [seed] once the queue runs out: the server's
     * similar songs (Last.fm powered on Navidrome) blended with local picks from
     * the same artist, genre and decade.
     */
    suspend fun continuation(seed: Song, exclude: Set<String>, count: Int = 20): List<Song> {
        val f = filter.value
        val picks = LinkedHashMap<String, Song>()
        val excluded = db.mixExclusions().idsNow().toSet()
        fun add(list: List<Song>) = list.forEach { if (it.id !in exclude && it.id !in excluded && it.id !in picks) picks[it.id] = it }

        if (!f.offline) {
            val server = (seed.artistId?.let { api.similarSongs(it, 30) }.orEmpty())
            if (f.all) add(server) else {
                val allowed = db.songs().byIds(server.map { it.id }).filter { it.folderId in f.folders }.map { it.id }.toSet()
                add(server.filter { it.id in allowed })
            }
        }
        val s = db.songs()
        seed.artistId?.let { add(s.randomByArtist(it, f.all, f.folders, f.offline, 5).map { e -> e.toSong() }) }
        seed.genre?.takeIf { it.isNotBlank() }?.let { add(s.randomByGenre(it, f.all, f.folders, f.offline, 10).map { e -> e.toSong() }) }
        seed.year?.takeIf { it > 0 }?.let { y ->
            val d = y / 10 * 10
            add(s.randomByYears(d, d + 9, f.all, f.folders, f.offline, 10).map { e -> e.toSong() })
        }
        if (picks.size < count) add(s.random(f.all, f.folders, f.offline, count).map { it.toSong() })
        return picks.values.shuffled().take(count)
    }

    /**
     * Instant mix: songs like [seed] by the chosen [criteria] (same artist, same
     * genre, a year within [YEAR_SPAN], the server's similar songs). Candidates
     * come from each criterion; the more criteria a song matches the likelier it
     * is picked, so with several selected the mix blends them. Never the seed
     * itself and never songs excluded from mixes.
     */
    suspend fun instantMix(seed: Song, criteria: Set<MixCriterion>, size: Int = 50): List<Song> {
        val f = filter.value
        val s = db.songs()
        val excluded = db.mixExclusions().idsNow().toSet()
        val pool = LinkedHashMap<String, Song>()
        fun add(list: List<Song>) = list.forEach { if (it.id != seed.id && it.id !in excluded) pool.putIfAbsent(it.id, it) }

        val similar = HashSet<String>()
        if (MixCriterion.SIMILAR in criteria && !f.offline) {
            val server = runCatching { api.similarSongs(seed.id, 60) }.getOrDefault(emptyList())
            // Keep only songs the local library has (respects the library filter).
            val allowed = s.byIds(server.map { it.id })
                .filter { f.all || it.folderId in f.folders }
                .associateBy { it.id }
            val local = server.mapNotNull { allowed[it.id]?.toSong() }
            local.forEach { similar += it.id }
            add(local)
        }
        val artistId = seed.artistId
        if (MixCriterion.ARTIST in criteria && artistId != null) {
            add(s.randomByArtist(artistId, f.all, f.folders, f.offline, size).map { it.toSong() })
        }
        val genre = seed.genre?.takeIf { it.isNotBlank() }
        if (MixCriterion.GENRE in criteria && genre != null) {
            add(s.randomByGenre(genre, f.all, f.folders, f.offline, size * 2).map { it.toSong() })
        }
        val year = seed.year?.takeIf { it > 0 }
        if (MixCriterion.YEAR in criteria && year != null) {
            add(s.randomByYears(year - YEAR_SPAN, year + YEAR_SPAN, f.all, f.folders, f.offline, size * 2).map { it.toSong() })
        }

        fun score(song: Song): Int {
            var n = 0
            if (MixCriterion.ARTIST in criteria && artistId != null && song.artistId == artistId) n++
            if (MixCriterion.GENRE in criteria && genre != null && song.genre.equals(genre, ignoreCase = true)) n++
            val y = song.year
            if (MixCriterion.YEAR in criteria && year != null && y != null && kotlin.math.abs(y - year) <= YEAR_SPAN) n++
            if (song.id in similar) n++
            return n
        }
        // Weighted random order: weight 1 + 3 per matching criterion.
        val picked = pool.values
            .map { it to -kotlin.math.ln(Math.random()) / (1 + 3 * score(it)) }
            .sortedBy { it.second }
            .map { it.first }
            .take(size)
        // Nothing matched (e.g. no genre or year tags): fall back to random songs.
        if (picked.isEmpty()) {
            return s.random(f.all, f.folders, f.offline, size).map { it.toSong() }.filter { it.id != seed.id && it.id !in excluded }
        }
        return spreadArtists(picked)
    }

    /** Reorders so the same artist rarely plays twice in a row. */
    private fun spreadArtists(songs: List<Song>): List<Song> {
        val left = songs.toMutableList()
        val out = ArrayList<Song>(songs.size)
        while (left.isNotEmpty()) {
            val last = out.lastOrNull()?.artistId
            val i = left.indexOfFirst { it.artistId == null || it.artistId != last }.takeIf { it >= 0 } ?: 0
            out += left.removeAt(i)
        }
        return out
    }

    // ------------------------------------------------------------------ writes

    suspend fun setStarred(id: String, starred: Boolean, kind: StarKind) {
        when (kind) {
            StarKind.SONG -> db.songs().setStarred(id, starred)
            StarKind.ALBUM -> db.albums().setStarred(id, starred)
            StarKind.ARTIST -> db.artists().setStarred(id, starred)
        }
        val ok = filter.value.offline.not() && runCatching { api.setStarred(id, starred, kind) }.isSuccess
        if (!ok) {
            db.pending().insert(
                PendingActionEntity(
                    type = if (starred) PendingActionEntity.STAR else PendingActionEntity.UNSTAR,
                    targetId = id, value = kind.name,
                )
            )
        }
    }

    suspend fun nowPlaying(songId: String) {
        if (!filter.value.offline) runCatching { api.scrobble(songId, submission = false) }
    }

    /** Counts a play locally and on the server (queued if offline). */
    suspend fun recordPlay(songId: String) {
        val now = System.currentTimeMillis()
        db.songs().markPlayed(songId, now)
        db.songs().get(songId)?.albumId?.let { db.albums().markPlayed(it, now) }
        val ok = !filter.value.offline && runCatching { api.scrobble(songId, submission = true, time = now) }.isSuccess
        if (!ok) db.pending().insert(PendingActionEntity(type = PendingActionEntity.SCROBBLE, targetId = songId, value = now.toString()))
    }

    /** Replays queued server writes. Returns how many were sent. */
    suspend fun flushPending(): Int {
        var sent = 0
        for (action in db.pending().all()) {
            val result = runCatching {
                when (action.type) {
                    PendingActionEntity.STAR, PendingActionEntity.UNSTAR -> api.setStarred(
                        action.targetId,
                        action.type == PendingActionEntity.STAR,
                        runCatching { StarKind.valueOf(action.value ?: "SONG") }.getOrDefault(StarKind.SONG),
                    )
                    PendingActionEntity.SCROBBLE -> api.scrobble(action.targetId, true, action.value?.toLongOrNull())
                }
            }
            if (result.isSuccess) { db.pending().delete(action.id); sent++ } else break
        }
        return sent
    }
}

data class PlaylistItem(val playlist: Playlist, val offline: Boolean)

