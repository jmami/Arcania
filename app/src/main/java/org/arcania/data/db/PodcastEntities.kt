package org.arcania.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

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

/** Share of an episode after which it counts as started (shown and listed as in progress). */
const val EPISODE_IN_PROGRESS_AT = 0.05f
/** Share of an episode after which it counts as listened (same defaults as Jellyfin / Emby). */
const val EPISODE_PLAYED_AT = 0.90f

/** Fraction listened, or null when the duration is unknown. */
val EpisodeEntity.progress: Float?
    get() = if (durationSec > 0) (positionMs / (durationSec * 1000f)).coerceIn(0f, 1f) else null

/** Started (past [EPISODE_IN_PROGRESS_AT]) and not finished. */
val EpisodeEntity.inProgress: Boolean
    get() = !played && positionMs > 0 && (progress ?: 1f) >= EPISODE_IN_PROGRESS_AT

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

data class EpisodeDownloadInfo(val id: Long, val downloadState: Int, val downloadPath: String?)
