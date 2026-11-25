package org.arcania.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import org.arcania.data.db.EpisodeDownloadInfo
import org.arcania.data.db.EpisodeEntity
import org.arcania.data.db.EpisodeWithPodcast

/** Mirrors [org.arcania.data.db.EPISODE_IN_PROGRESS_AT] (Room queries need a literal). */
private const val IN_PROGRESS_SQL = "0.05"
private const val WITH_PODCAST = "SELECT e.*, p.title AS p_title, p.imageUrl AS p_image FROM podcast_episodes e JOIN podcasts p ON p.id = e.podcastId"

@Dao
interface EpisodeDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertIgnore(items: List<EpisodeEntity>): List<Long>

    @Query(
        "UPDATE podcast_episodes SET title = :title, description = :description, audioUrl = :audioUrl, " +
            "mimeType = :mimeType, sizeBytes = :sizeBytes, durationSec = CASE WHEN :durationSec > 0 THEN :durationSec ELSE durationSec END, " +
            "pubDate = :pubDate, imageUrl = :imageUrl, link = :link, search = :search WHERE podcastId = :podcastId AND guid = :guid"
    )
    suspend fun updateMetadata(
        podcastId: Long, guid: String, title: String, description: String?, audioUrl: String, mimeType: String?,
        sizeBytes: Long, durationSec: Int, pubDate: Long, imageUrl: String?, link: String?, search: String,
    )

    @Transaction
    suspend fun merge(items: List<EpisodeEntity>): List<Long> {
        val ids = insertIgnore(items)
        items.forEachIndexed { i, e ->
            if (ids[i] == -1L) updateMetadata(
                e.podcastId, e.guid, e.title, e.description, e.audioUrl, e.mimeType,
                e.sizeBytes, e.durationSec, e.pubDate, e.imageUrl, e.link, e.search,
            )
        }
        return ids.filter { it != -1L }
    }

    @Query("SELECT * FROM podcast_episodes WHERE id = :id") suspend fun get(id: Long): EpisodeEntity?
    @Query("$WITH_PODCAST WHERE e.id = :id") fun observe(id: Long): Flow<EpisodeWithPodcast?>
    @Query("$WITH_PODCAST WHERE e.id = :id") suspend fun withPodcast(id: Long): EpisodeWithPodcast?

    @Query("$WITH_PODCAST WHERE e.podcastId = :podcastId ORDER BY e.pubDate DESC")
    fun byPodcast(podcastId: Long): Flow<List<EpisodeWithPodcast>>

    @Query("$WITH_PODCAST WHERE p.subscribed ORDER BY e.pubDate DESC LIMIT :limit")
    fun latest(limit: Int): Flow<List<EpisodeWithPodcast>>

    @Query("$WITH_PODCAST WHERE p.subscribed AND NOT e.played AND e.positionMs > 0 AND (e.durationSec <= 0 OR e.positionMs >= e.durationSec * 1000 * $IN_PROGRESS_SQL) ORDER BY e.lastPlayedAt DESC")
    fun inProgress(): Flow<List<EpisodeWithPodcast>>

    @Query("$WITH_PODCAST WHERE e.downloadState != -1 ORDER BY e.downloadQueuedAt DESC")
    fun downloads(): Flow<List<EpisodeWithPodcast>>

    @Query("$WITH_PODCAST WHERE p.subscribed AND e.search LIKE '%' || :q || '%' ORDER BY e.pubDate DESC LIMIT 100")
    fun search(q: String): Flow<List<EpisodeWithPodcast>>

    @Query("SELECT id, downloadState, downloadPath FROM podcast_episodes WHERE downloadState != -1")
    fun downloadStates(): Flow<List<EpisodeDownloadInfo>>

    @Query("SELECT * FROM podcast_episodes WHERE downloadState = 0 ORDER BY downloadQueuedAt LIMIT 1") suspend fun nextQueued(): EpisodeEntity?
    @Query("SELECT COUNT(*) FROM podcast_episodes WHERE downloadState IN (0, 1)") suspend fun pendingCount(): Int
    @Query("UPDATE podcast_episodes SET downloadState = 0 WHERE downloadState = 1") suspend fun requeueInterrupted()

    @Query("UPDATE podcast_episodes SET downloadState = :state, downloadProgress = :progress WHERE id = :id")
    suspend fun setDownloadState(id: Long, state: Int, progress: Float = 0f)

    @Query("UPDATE podcast_episodes SET downloadState = 0, downloadProgress = 0, downloadQueuedAt = :time WHERE id IN (:ids) AND downloadState IN (-1, 3)")
    suspend fun queueDownloads(ids: List<Long>, time: Long)

    @Query("UPDATE podcast_episodes SET downloadState = 2, downloadProgress = 1, downloadPath = :path, downloadBytes = :bytes WHERE id = :id")
    suspend fun setDownloaded(id: Long, path: String, bytes: Long)

    @Query("UPDATE podcast_episodes SET downloadState = -1, downloadProgress = 0, downloadPath = NULL, downloadBytes = 0 WHERE id IN (:ids)")
    suspend fun clearDownloads(ids: List<Long>)

    @Query("SELECT downloadPath FROM podcast_episodes WHERE id IN (:ids) AND downloadPath IS NOT NULL")
    suspend fun downloadPaths(ids: List<Long>): List<String>

    @Query("SELECT id FROM podcast_episodes WHERE downloadState != -1") suspend fun allDownloadIds(): List<Long>
    @Query("SELECT id FROM podcast_episodes WHERE podcastId = :podcastId AND downloadState != -1") suspend fun downloadIdsOf(podcastId: Long): List<Long>
    @Query("SELECT COALESCE(SUM(downloadBytes), 0) FROM podcast_episodes WHERE downloadState = 2") fun downloadedBytes(): Flow<Long>

    @Query("UPDATE podcast_episodes SET positionMs = :positionMs, lastPlayedAt = :time WHERE id = :id")
    suspend fun setPosition(id: Long, positionMs: Long, time: Long)

    /** Position saved and the played flag set or cleared, without touching the download. */
    @Query("UPDATE podcast_episodes SET positionMs = :positionMs, played = :played, lastPlayedAt = :time WHERE id = :id")
    suspend fun setPositionAndPlayed(id: Long, positionMs: Long, played: Boolean, time: Long)

    @Query("UPDATE podcast_episodes SET durationSec = :durationSec WHERE id = :id AND durationSec != :durationSec")
    suspend fun setDuration(id: Long, durationSec: Int)

    @Query("UPDATE podcast_episodes SET played = :played, positionMs = 0, lastPlayedAt = :time WHERE id IN (:ids)")
    suspend fun setPlayed(ids: List<Long>, played: Boolean, time: Long)

    @Query("UPDATE podcast_episodes SET played = 1, positionMs = 0 WHERE podcastId = :podcastId")
    suspend fun markAllPlayed(podcastId: Long)

    @Query("DELETE FROM podcast_episodes WHERE podcastId = :podcastId") suspend fun deleteOf(podcastId: Long)
}
