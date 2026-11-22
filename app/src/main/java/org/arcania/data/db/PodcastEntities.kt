package org.arcania.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/*
 * Podcasts live only on this device: they never touch Navidrome, survive a
 * logout and are refreshed straight from their RSS feeds.
 */

@Entity(tableName = "podcasts", indices = [Index(value = ["feedUrl"], unique = true), Index("subscribed")])
data class PodcastEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val feedUrl: String,
    val title: String,
    val author: String?,
    val description: String?,
    val imageUrl: String?,
    val link: String?,
    /** False for a podcast only previewed from an online search. */
    val subscribed: Boolean,
    val subscribedAt: Long,
    val lastRefresh: Long,
    val lastError: String? = null,
    val search: String,
)

object EpisodeDownload {
    const val NONE = -1
    const val QUEUED = 0
    const val DOWNLOADING = 1
    const val DONE = 2
    const val FAILED = 3
}

@Entity(
    tableName = "podcast_episodes",
    indices = [
        Index(value = ["podcastId", "guid"], unique = true),
        Index("pubDate"),
        Index("downloadState"),
    ],
)
data class EpisodeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val podcastId: Long,
    /** Feed GUID (or enclosure URL when the feed has none): identifies the episode across refreshes. */
    val guid: String,
    val title: String,
    val description: String?,
    val audioUrl: String,
    val mimeType: String?,
    val sizeBytes: Long,
    val durationSec: Int,
    val pubDate: Long,
    val imageUrl: String?,
    val link: String?,
    /** Where playback stopped; 0 = not started. */
    val positionMs: Long = 0,
    val played: Boolean = false,
    val lastPlayedAt: Long = 0,
    val downloadState: Int = EpisodeDownload.NONE,
    val downloadProgress: Float = 0f,
    val downloadPath: String? = null,
    val downloadBytes: Long = 0,
    val downloadQueuedAt: Long = 0,
    val search: String,
)

/** An episode together with the podcast it belongs to (for lists mixing several podcasts). */
data class EpisodeWithPodcast(
    @androidx.room.Embedded val episode: EpisodeEntity,
    @androidx.room.ColumnInfo(name = "p_title") val podcastTitle: String,
    @androidx.room.ColumnInfo(name = "p_image") val podcastImage: String?,
)

data class PodcastWithCounts(
    @androidx.room.Embedded val podcast: PodcastEntity,
    val unplayed: Int,
    val latest: Long,
)

private const val WITH_PODCAST = "SELECT e.*, p.title AS p_title, p.imageUrl AS p_image FROM podcast_episodes e JOIN podcasts p ON p.id = e.podcastId"

@Dao
interface PodcastDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(item: PodcastEntity): Long
    @Update suspend fun update(item: PodcastEntity)
    @Query("SELECT * FROM podcasts WHERE id = :id") suspend fun get(id: Long): PodcastEntity?
    @Query("SELECT * FROM podcasts WHERE id = :id") fun observe(id: Long): Flow<PodcastEntity?>
    @Query("SELECT * FROM podcasts WHERE feedUrl = :url") suspend fun byFeed(url: String): PodcastEntity?
    @Query("SELECT * FROM podcasts WHERE subscribed") suspend fun subscribedNow(): List<PodcastEntity>
    @Query("SELECT feedUrl FROM podcasts WHERE subscribed") fun subscribedFeeds(): Flow<List<String>>

    @Query(
        "SELECT p.*, " +
            "(SELECT COUNT(*) FROM podcast_episodes e WHERE e.podcastId = p.id AND NOT e.played) AS unplayed, " +
            "(SELECT COALESCE(MAX(pubDate), 0) FROM podcast_episodes e WHERE e.podcastId = p.id) AS latest " +
            "FROM podcasts p WHERE p.subscribed ORDER BY latest DESC"
    )
    fun subscriptions(): Flow<List<PodcastWithCounts>>

    @Query("UPDATE podcasts SET subscribed = :subscribed, subscribedAt = :time WHERE id = :id")
    suspend fun setSubscribed(id: Long, subscribed: Boolean, time: Long)

    @Query("DELETE FROM podcasts WHERE id = :id") suspend fun delete(id: Long)

    /** Podcasts only previewed (never subscribed) whose episodes were not used. */
    @Query(
        "SELECT id FROM podcasts WHERE NOT subscribed AND lastRefresh < :before AND id NOT IN " +
            "(SELECT podcastId FROM podcast_episodes WHERE positionMs > 0 OR played OR downloadState != -1)"
    )
    suspend fun stalePreviews(before: Long): List<Long>

    @Query("SELECT * FROM podcasts p WHERE p.subscribed AND p.search LIKE '%' || :q || '%' ORDER BY title COLLATE NOCASE")
    fun search(q: String): Flow<List<PodcastEntity>>
}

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

    @Query("$WITH_PODCAST WHERE p.subscribed AND NOT e.played AND e.positionMs > 0 ORDER BY e.lastPlayedAt DESC")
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

    @Query("UPDATE podcast_episodes SET durationSec = :durationSec WHERE id = :id AND durationSec != :durationSec")
    suspend fun setDuration(id: Long, durationSec: Int)

    @Query("UPDATE podcast_episodes SET played = :played, positionMs = 0, lastPlayedAt = :time WHERE id IN (:ids)")
    suspend fun setPlayed(ids: List<Long>, played: Boolean, time: Long)

    @Query("UPDATE podcast_episodes SET played = 1, positionMs = 0 WHERE podcastId = :podcastId")
    suspend fun markAllPlayed(podcastId: Long)

    @Query("DELETE FROM podcast_episodes WHERE podcastId = :podcastId") suspend fun deleteOf(podcastId: Long)
}

data class EpisodeDownloadInfo(val id: Long, val downloadState: Int, val downloadPath: String?)
