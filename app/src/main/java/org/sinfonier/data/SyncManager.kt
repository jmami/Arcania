package org.sinfonier.data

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
import org.sinfonier.container
import org.sinfonier.data.api.SubsonicClient
import org.sinfonier.data.db.ArtistFolderEntity
import org.sinfonier.data.db.FolderEntity
import org.sinfonier.data.db.SinfonierDatabase
import org.sinfonier.data.db.toEntity
import org.sinfonier.data.db.toSong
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
    private val db: SinfonierDatabase,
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

    suspend fun sync(): Result<Unit> {
        if (mutex.isLocked) return Result.success(Unit)
        return mutex.withLock {
            runCatching { doSync() }
                .onSuccess { _state.value = SyncState() }
                .onFailure { _state.value = SyncState(error = it.message ?: it.javaClass.simpleName) }
        }
    }

    private suspend fun doSync() {
        if (settings.current.credentials == null) return
        val stamp = System.currentTimeMillis()
        library.flushPending()

        report(SyncStep.LIBRARIES)
        val folders = api.musicFolders()
        db.folders().upsertAll(folders.map { FolderEntity(it.id, it.name ?: it.id) })
        db.folders().deleteOthers(folders.map { it.id })

        var albums = 0
        for (f in folders) {
            var offset = 0
            while (true) {
                val page = api.albumPage(f.id, offset, PAGE)
                db.albums().upsertAll(page.map { it.toEntity(f.id, stamp) })
                albums += page.size; offset += page.size
                report(SyncStep.ALBUMS, albums)
                if (page.size < PAGE) break
            }
        }

        var songs = 0
        for (f in folders) {
            var offset = 0
            while (true) {
                val page = api.songPage(f.id, offset, PAGE)
                db.songs().upsertAll(page.map { it.toEntity(f.id, stamp) })
                songs += page.size; offset += page.size
                report(SyncStep.SONGS, songs)
                if (page.size < PAGE) break
            }
        }

        report(SyncStep.ARTISTS)
        db.artists().clearFolders()
        var artists = 0
        for (f in folders) {
            val list = api.artistsIn(f.id)
            db.artists().upsertAll(list.map { it.toEntity(stamp) })
            db.artists().insertFolders(list.map { ArtistFolderEntity(it.id, f.id) })
            artists += list.size
            report(SyncStep.ARTISTS, artists)
        }

        syncPlaylists(stamp)
        radios.sync()

        report(SyncStep.CLEANUP)
        // Only prune when the server actually answered with content.
        if (songs > 0 || albums > 0) {
            downloads.removeNow(db.songs().staleIds(stamp))
            db.songs().deleteStale(stamp)
            db.albums().deleteStale(stamp)
            db.artists().deleteStale(stamp)
        }

        // Offline playlists: download whatever was added on the server.
        val offlineSongs = db.playlists().offline().flatMap { db.playlists().songIds(it.id) }.distinct()
        if (offlineSongs.isNotEmpty()) {
            downloads.download(db.songs().byIds(offlineSongs).map { it.toSong() })
        }
        settings.setLastSync(System.currentTimeMillis())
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

