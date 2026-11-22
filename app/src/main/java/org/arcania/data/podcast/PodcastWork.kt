package org.arcania.data.podcast

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.arcania.R
import org.arcania.container
import org.arcania.data.Downloads
import org.arcania.data.db.EpisodeDownload
import org.arcania.data.db.EpisodeEntity
import java.io.File
import java.util.concurrent.TimeUnit

object PodcastWork {
    private const val DOWNLOADS = "podcast-downloads"
    private const val REFRESH = "podcast-refresh"

    fun startDownloads(context: Context, wifiOnly: Boolean) {
        val request = OneTimeWorkRequestBuilder<EpisodeDownloadWorker>()
            .setConstraints(
                Constraints.Builder()
                    .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
                    .build()
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(DOWNLOADS, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    fun cancelDownloads(context: Context) = WorkManager.getInstance(context).cancelUniqueWork(DOWNLOADS)

    /** (Re)schedules the periodic feed refresh; 0 hours turns it off. */
    fun scheduleRefresh(context: Context, hours: Int) {
        val wm = WorkManager.getInstance(context)
        if (hours <= 0) { wm.cancelUniqueWork(REFRESH); return }
        val request = PeriodicWorkRequestBuilder<PodcastRefreshWorker>(hours.toLong(), TimeUnit.HOURS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInitialDelay(hours.toLong(), TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork(REFRESH, ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

class PodcastRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        applicationContext.container.podcasts.refreshAll()
        return Result.success()
    }
}

/** Works through the queued episode downloads, one at a time, as a foreground job. */
class EpisodeDownloadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val app = context.container
    private val dao = app.db.episodes()

    override suspend fun doWork(): Result {
        createChannel()
        dao.requeueInterrupted()
        runCatching { setForeground(foregroundInfo(null, dao.pendingCount())) }
        while (true) {
            val next = dao.nextQueued() ?: break
            runCatching { setForeground(foregroundInfo(next.title, dao.pendingCount())) }
            val ok = download(next)
            if (!ok && isStopped) return Result.retry()
        }
        return Result.success()
    }

    private fun extension(e: EpisodeEntity): String {
        val fromUrl = e.audioUrl.substringBefore('?').substringAfterLast('/').substringAfterLast('.', "")
            .lowercase().takeIf { it.length in 2..4 && it.all(Char::isLetterOrDigit) }
        return fromUrl ?: when {
            e.mimeType?.contains("mp4") == true || e.mimeType?.contains("m4a") == true -> "m4a"
            e.mimeType?.contains("ogg") == true -> "ogg"
            e.mimeType?.contains("opus") == true -> "opus"
            else -> "mp3"
        }
    }

    private suspend fun download(e: EpisodeEntity): Boolean = withContext(Dispatchers.IO) {
        dao.setDownloadState(e.id, EpisodeDownload.DOWNLOADING)
        val dir = app.podcasts.dir
        val tmp = File(dir, "${e.id}.part")
        val target = File(dir, "${e.id}.${extension(e)}")
        val result = runCatching {
            val request = Request.Builder().url(e.audioUrl).header("User-Agent", "Arcania/1.0 (Android podcast client)").build()
            app.http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) error("HTTP ${response.code}")
                val body = response.body
                val total = body.contentLength().takeIf { it > 0 } ?: e.sizeBytes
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
                            if (total > 0 && read - lastReport > 1024 * 1024) {
                                lastReport = read
                                dao.setDownloadState(e.id, EpisodeDownload.DOWNLOADING, (read.toFloat() / total).coerceAtMost(0.99f))
                            }
                        }
                    }
                }
                if (!tmp.renameTo(target)) error("rename failed")
                read
            }
        }
        // Removed while downloading: drop the file.
        val stillWanted = dao.get(e.id)?.downloadState == EpisodeDownload.DOWNLOADING
        result.onSuccess { bytes ->
            if (stillWanted) dao.setDownloaded(e.id, target.absolutePath, bytes) else target.delete()
        }.onFailure {
            tmp.delete()
            if (stillWanted) dao.setDownloadState(e.id, if (isStopped) EpisodeDownload.QUEUED else EpisodeDownload.FAILED)
        }
        result.isSuccess
    }

    private fun createChannel() {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(Downloads.CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(Downloads.CHANNEL, applicationContext.getString(R.string.downloads), NotificationManager.IMPORTANCE_LOW)
            )
        }
    }

    private fun foregroundInfo(title: String?, pending: Int): ForegroundInfo {
        val notification = NotificationCompat.Builder(applicationContext, Downloads.CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(applicationContext.getString(R.string.podcast_downloading_n, pending))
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

    private companion object { const val NOTIFICATION_ID = 4211 }
}
