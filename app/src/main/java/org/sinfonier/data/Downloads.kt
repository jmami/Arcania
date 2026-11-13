package org.sinfonier.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.sinfonier.R
import org.sinfonier.container
import org.sinfonier.data.api.Song
import org.sinfonier.data.api.SubsonicClient
import org.sinfonier.data.db.DownloadEntity
import org.sinfonier.data.db.DownloadState
import org.sinfonier.data.db.SinfonierDatabase
import org.sinfonier.data.db.toEntity
import java.io.File

/**
 * Offline downloads. Files live in app-private storage (`files/music`), their
 * state in the `downloads` table, and a single WorkManager job works through
 * the queue so downloads survive the app being closed.
 */
class Downloads(
    private val context: Context,
    private val db: SinfonierDatabase,
    private val scope: CoroutineScope,
) {
    val dir: File = File(context.filesDir, "music").apply { mkdirs() }

    val states: StateFlow<Map<String, DownloadEntity>> = db.downloads().all()
        .map { list -> list.associateBy { it.songId } }
        .stateIn(scope, SharingStarted.Eagerly, emptyMap())

    val totalBytes = db.downloads().totalBytes()

    /** Path of a finished download, read by the player on its loader thread. */
    fun localPath(songId: String): String? {
        val d = states.value[songId] ?: return null
        return if (d.state == DownloadState.DONE) d.path?.takeIf { File(it).exists() } else null
    }

    fun download(songs: List<Song>) {
        if (songs.isEmpty()) return
        scope.launch {
            ensureSongsKnown(songs)
            val existing = db.downloads().byIds(songs.map { it.id }).associateBy { it.songId }
            songs.forEach { s ->
                val d = existing[s.id]
                if (d == null) db.downloads().upsert(DownloadEntity(s.id, DownloadState.QUEUED))
                else if (d.state == DownloadState.FAILED) db.downloads().setState(s.id, DownloadState.QUEUED)
            }
            startWorker()
        }
    }

    /** Songs downloaded from screens backed by the server must exist locally for offline browsing. */
    private suspend fun ensureSongsKnown(songs: List<Song>) {
        val known = db.songs().byIds(songs.map { it.id }).map { it.id }.toSet()
        val missing = songs.filter { it.id !in known }
        if (missing.isNotEmpty()) db.songs().upsertAll(missing.map { it.toEntity(null, System.currentTimeMillis()) })
    }

    fun remove(songIds: Collection<String>) {
        if (songIds.isEmpty()) return
        scope.launch { removeNow(songIds) }
    }

    suspend fun removeNow(songIds: Collection<String>) = withContext(Dispatchers.IO) {
        db.downloads().byIds(songIds.toList()).forEach { d -> d.path?.let { File(it).delete() } }
        db.downloads().delete(songIds.toList())
    }

    suspend fun removeAll() = withContext(Dispatchers.IO) {
        val all = states.value.keys
        dir.listFiles()?.forEach { it.delete() }
        db.downloads().delete(all.toList())
        db.playlists().clearOffline()
    }

    fun startWorker() {
        val request = OneTimeWorkRequestBuilder<DownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    companion object {
        const val WORK_NAME = "downloads"
        const val CHANNEL = "downloads"
    }
}

class DownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val app = context.container
    private val dao = app.db.downloads()

    override suspend fun doWork(): Result {
        createChannel()
        // Anything left "downloading" by a killed worker goes back to the queue.
        dao.requeueInterrupted()
        runCatching { setForeground(foregroundInfo(null, dao.pendingCount())) }
        while (true) {
            val next = dao.nextQueued() ?: break
            val song = app.db.songs().get(next.songId)
            runCatching { setForeground(foregroundInfo(song?.title, dao.pendingCount())) }
            val ok = download(next.songId, song?.suffix ?: "mp3", app.http, app.api)
            if (!ok && isStopped) return Result.retry()
        }
        return Result.success()
    }

    private suspend fun download(id: String, suffix: String, http: OkHttpClient, api: SubsonicClient): Boolean =
        withContext(Dispatchers.IO) {
            dao.setState(id, DownloadState.DOWNLOADING)
            val dir = app.downloads.dir
            val tmp = File(dir, "$id.part")
            val target = File(dir, "$id.$suffix")
            val result = runCatching {
                val url = api.downloadUrl(id) ?: error("Not logged in")
                http.newCall(Request.Builder().url(url).build()).execute().use { response ->
                    if (!response.isSuccessful) error("HTTP ${response.code}")
                    val body = response.body
                    val total = body.contentLength()
                    var read = 0L
                    var lastReport = 0L
                    body.byteStream().use { input ->
                        tmp.outputStream().use { output ->
                            val buffer = ByteArray(64 * 1024)
                            while (true) {
                                if (isStopped) error("stopped")
                                val n = input.read(buffer)
                                if (n < 0) break
                                output.write(buffer, 0, n)
                                read += n
                                if (total > 0 && read - lastReport > 512 * 1024) {
                                    lastReport = read
                                    dao.setState(id, DownloadState.DOWNLOADING, read.toFloat() / total)
                                }
                            }
                        }
                    }
                    if (!tmp.renameTo(target)) error("rename failed")
                    read
                }
            }
            result.onSuccess { bytes ->
                dao.upsert(DownloadEntity(id, DownloadState.DONE, target.absolutePath, bytes, 1f))
            }.onFailure {
                tmp.delete()
                dao.setState(id, if (isStopped) DownloadState.QUEUED else DownloadState.FAILED)
            }
            result.isSuccess
        }

    private fun createChannel() {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(Downloads.CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(
                    Downloads.CHANNEL,
                    applicationContext.getString(R.string.downloads),
                    NotificationManager.IMPORTANCE_LOW,
                )
            )
        }
    }

    private fun foregroundInfo(title: String?, pending: Int): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, Downloads.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(applicationContext.getString(R.string.downloading_n, pending))
            .setContentText(title)
            .setOngoing(true)
            .setSilent(true)
            .setProgress(0, 0, true)
            .build()
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else ForegroundInfo(NOTIFICATION_ID, notification)
    }

    override suspend fun getForegroundInfo(): ForegroundInfo = foregroundInfo(null, dao.pendingCount())

    private companion object { const val NOTIFICATION_ID = 4210 }
}
