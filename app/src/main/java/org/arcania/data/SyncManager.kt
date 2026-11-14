package org.arcania.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import androidx.room.withTransaction
import org.arcania.data.api.AlbumListType
import org.arcania.container
import org.arcania.data.api.SubsonicClient
import org.arcania.data.db.ArtistFolderEntity
import org.arcania.data.db.FolderEntity
import org.arcania.data.db.ArcaniaDatabase
import org.arcania.data.db.toEntity
import org.arcania.data.db.toSong
import java.util.concurrent.TimeUnit

data class SyncState(
    val running: Boolean = false,
    /** Human readable step, e.g. "Albums · 1200". */
    val step: SyncStep? = null,
    val count: Int = 0,
    val error: String? = null,
)

enum class SyncStep { LIBRARIES, ALBUMS, SONGS, ARTISTS, PLAYLISTS, CLEANUP }

/**
 * Mirrors the server library into the local database, Symfonium style:
 * a full pass per library (music folder) that upserts everything it sees and
 * then prunes rows the server no longer has. Navidrome returns every song for
 * an empty `search3` query, which makes the song pass cheap (500 per request).
 */
class SyncManager(
    private val db: ArcaniaDatabase,
    private val api: SubsonicClient,
    private val settings: SettingsRepository,
    private val library: LibraryRepository,
    private val downloads: Downloads,
    private val radios: RadioRepository,
) {
    private val mutex = Mutex()
    private val _state = MutableStateFlow(SyncState())
    val state: StateFlow<SyncState> = _state.asStateFlow()

    private fun report(step: SyncStep, count: Int = 0) {
        _state.value = SyncState(running = true, step = step, count = count)
    }

    /**
     * @param full download the whole library even if the server reports no
     * new scan (the manual "Sync now" button).
     */
    suspend fun sync(full: Boolean = false): Result<Unit> {
        if (mutex.isLocked) return Result.success(Unit)
        return mutex.withLock {
            runCatching { doSync(full) }
                .onSuccess { _state.value = SyncState() }
                .onFailure { _state.value = SyncState(error = it.message ?: it.javaClass.simpleName) }
        }
    }

    private suspend fun doSync(force: Boolean) {
        val current = settings.current
        if (current.credentials == null) return
        val stamp = System.currentTimeMillis()
        library.flushPending()

        report(SyncStep.LIBRARIES)
        val folders = api.musicFolders()
        // The library only changes when the server scans. Navidrome reports when
        // that happened, so an unchanged stamp means a light pass is enough.
        val scan = api.scanStatus()
        val fingerprint = scan?.takeIf { !it.scanning && it.lastScan != null }
            ?.let { "${it.lastScan}|${it.count}|${folders.joinToString(",") { f -> f.id }}" }
        val stale = stamp - current.lastFullSync > FULL_EVERY
        // Mid-scan the library is half written: wait for the scan to finish.
        val scanning = scan?.scanning == true
        val needFull = force || stale || (!scanning && (fingerprint == null || fingerprint != current.libraryFingerprint))

        if (needFull) fullLibrary(folders, stamp) else lightLibrary(folders, stamp)
        android.util.Log.i("ArcaniaSync", "${if (needFull) "full" else "light"} library pass in ${System.currentTimeMillis() - stamp} ms")

        syncPlaylists(stamp)
        radios.sync()

        // Offline playlists: download whatever was added on the server.
        val offlineSongs = db.playlists().offline().flatMap { db.playlists().songIds(it.id) }.distinct()
        if (offlineSongs.isNotEmpty()) {
            downloads.download(db.songs().byIds(offlineSongs).map { it.toSong() })
        }
        if (needFull) settings.setFullSync(fingerprint.orEmpty(), stamp)
        settings.setLastSync(System.currentTimeMillis())
    }

    /**
     * Downloads everything into memory first and writes it in one transaction,
     * so lists like "Recently added" change once, at the end, instead of
     * filling up page by page while the sync runs.
     */
    private suspend fun fullLibrary(folders: List<org.arcania.data.api.MusicFolder>, stamp: Long) {
        val albums = ArrayList<org.arcania.data.db.AlbumEntity>()
        for (f in folders) {
            var offset = 0
            while (true) {
                val page = api.albumPage(f.id, offset, PAGE)
                page.mapTo(albums) { it.toEntity(f.id, stamp) }
                offset += page.size
                report(SyncStep.ALBUMS, albums.size)
                if (page.size < PAGE) break
            }
        }

        val songs = ArrayList<org.arcania.data.db.SongEntity>()
        for (f in folders) {
            var offset = 0
            while (true) {
                val page = api.songPage(f.id, offset, PAGE)
                page.mapTo(songs) { it.toEntity(f.id, stamp) }
                offset += page.size
                report(SyncStep.SONGS, songs.size)
                if (page.size < PAGE) break
            }
        }

        report(SyncStep.ARTISTS)
        val artists = LinkedHashMap<String, org.arcania.data.db.ArtistEntity>()
        val artistFolders = ArrayList<ArtistFolderEntity>()
        for (f in folders) {
            val list = api.artistsIn(f.id)
            list.forEach { artists[it.id] = it.toEntity(stamp) }
            list.mapTo(artistFolders) { ArtistFolderEntity(it.id, f.id) }
            report(SyncStep.ARTISTS, artists.size)
        }

        report(SyncStep.CLEANUP)
        // Only prune when the server actually answered with content.
        val prune = songs.isNotEmpty() || albums.isNotEmpty()
        val gone = if (prune) {
            val seen = songs.mapTo(HashSet()) { it.id }
            db.songs().staleIds(stamp).filter { it !in seen }
        } else emptyList()
        db.withTransaction {
            db.folders().upsertAll(folders.map { FolderEntity(it.id, it.name ?: it.id) })
            db.folders().deleteOthers(folders.map { it.id })
            songs.chunked(CHUNK).forEach { db.songs().upsertAll(it) }
            albums.chunked(CHUNK).forEach { db.albums().upsertAll(it) }
            db.artists().clearFolders()
            artists.values.chunked(CHUNK).forEach { db.artists().upsertAll(it) }
            artistFolders.chunked(CHUNK).forEach { db.artists().insertFolders(it) }
            if (prune) {
                db.songs().deleteStale(stamp)
                db.albums().deleteStale(stamp)
                db.artists().deleteStale(stamp)
            }
        }
        if (gone.isNotEmpty()) downloads.removeNow(gone)
    }

    /**
     * No new scan on the server: only refresh what changes without one, i.e.
     * favourites and what was played recently (possibly from another client).
     */
    private suspend fun lightLibrary(folders: List<org.arcania.data.api.MusicFolder>, stamp: Long) {
        report(SyncStep.ALBUMS)
        val albums = folders.flatMap { f ->
            (api.albumListIn(f.id, AlbumListType.RECENT, ACTIVITY) + api.albumListIn(f.id, AlbumListType.FREQUENT, ACTIVITY))
                .map { it.toEntity(f.id, stamp) }
        }.distinctBy { it.id }
        val starred = api.starredAll()
        // Only touch albums the database already has; new ones need a scan anyway.
        val known = db.albums().existingIds(albums.map { it.id }).toSet()
        db.withTransaction {
            albums.filter { it.id in known }.chunked(CHUNK).forEach { db.albums().upsertAll(it) }
            db.songs().clearStarred(); starred.song.map { it.id }.chunked(CHUNK).forEach { db.songs().markStarred(it) }
            db.albums().clearStarred(); starred.album.map { it.id }.chunked(CHUNK).forEach { db.albums().markStarred(it) }
            db.artists().clearStarred(); starred.artist.map { it.id }.chunked(CHUNK).forEach { db.artists().markStarred(it) }
        }
    }

    /** Playlists only: cheap enough to run after every playlist edit. */
    suspend fun refreshPlaylists() = runCatching { syncPlaylists(System.currentTimeMillis(), quiet = true) }

    private suspend fun syncPlaylists(stamp: Long, quiet: Boolean = false) {
        if (!quiet) report(SyncStep.PLAYLISTS)
        val local = db.playlists().allNow().associateBy { it.id }
        val remote = api.playlists()
        remote.forEachIndexed { i, p ->
            val old = local[p.id]
            db.playlists().upsert(p.toEntity(offline = old?.offline ?: false, stamp = stamp))
            val needsEntries = old == null || old.changed != p.changed || db.playlists().songIds(p.id).size != p.songCount
            if (needsEntries) {
                val full = api.playlist(p.id)
                // Songs only known through a playlist still need a row so the join works.
                val known = db.songs().byIds(full.entry.map { it.id }).map { it.id }.toSet()
                db.songs().upsertAll(full.entry.filter { it.id !in known }.map { it.toEntity(null, stamp) })
                db.playlists().replaceEntries(p.id, full.entry.map { it.id })
            }
            if (!quiet) report(SyncStep.PLAYLISTS, i + 1)
        }

        db.playlists().deleteStale(stamp)
        db.playlists().deleteOrphanEntries()
    }

    companion object {
        private const val PAGE = 500
        private const val CHUNK = 500
        private const val ACTIVITY = 60
        /** Safety net: a full pass at least once a week even without new scans. */
        private const val FULL_EVERY = 7L * 24 * 3600 * 1000
        private const val PERIODIC = "library-sync"
        private const val ONCE = "library-sync-now"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<SyncWorker>(6, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<SyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(ONCE, ExistingWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
            WorkManager.getInstance(context).cancelUniqueWork(ONCE)
        }
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (applicationContext.container.sync.sync().isSuccess) Result.success() else Result.retry()
}

