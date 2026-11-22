package org.arcania.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.arcania.data.db.PodcastEntity
import org.arcania.data.db.PodcastWithCounts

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
