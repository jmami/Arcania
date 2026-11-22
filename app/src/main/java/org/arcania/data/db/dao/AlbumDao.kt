package org.arcania.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import org.arcania.data.db.AlbumEntity

@Dao
interface AlbumDao {
    @Upsert suspend fun upsertAll(items: List<AlbumEntity>)
    @Query("DELETE FROM albums WHERE syncStamp < :stamp") suspend fun deleteStale(stamp: Long)
    @Query("SELECT id FROM albums WHERE id IN (:ids)") suspend fun existingIds(ids: List<String>): List<String>

    @Query("SELECT * FROM albums WHERE id = :id") fun get(id: String): Flow<AlbumEntity?>
    @Query("SELECT COUNT(*) FROM albums") fun count(): Flow<Int>

    @Query("SELECT * FROM albums a WHERE $ALBUM_FILTER ORDER BY name COLLATE NOCASE")
    fun byName(allFolders: Boolean, folders: Collection<String>, offline: Boolean): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums a WHERE $ALBUM_FILTER ORDER BY artist COLLATE NOCASE, year, name COLLATE NOCASE")
    fun byArtistName(allFolders: Boolean, folders: Collection<String>, offline: Boolean): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums a WHERE $ALBUM_FILTER ORDER BY created DESC LIMIT :limit")
    fun newest(allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums a WHERE $ALBUM_FILTER ORDER BY year DESC, name COLLATE NOCASE")
    fun byYear(allFolders: Boolean, folders: Collection<String>, offline: Boolean): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums a WHERE a.playCount > 0 AND $ALBUM_FILTER ORDER BY playCount DESC LIMIT :limit")
    fun mostPlayed(allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums a WHERE a.played IS NOT NULL AND $ALBUM_FILTER ORDER BY played DESC LIMIT :limit")
    fun recentlyPlayed(allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): Flow<List<AlbumEntity>>

    /** Albums the user liked once but hasn't played in a long time. */
    @Query("SELECT * FROM albums a WHERE a.playCount > 1 AND a.played < :before AND $ALBUM_FILTER ORDER BY RANDOM() LIMIT :limit")
    suspend fun forgotten(before: Long, allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): List<AlbumEntity>

    @Query("SELECT * FROM albums a WHERE a.starred AND $ALBUM_FILTER ORDER BY name COLLATE NOCASE")
    fun starred(allFolders: Boolean, folders: Collection<String>, offline: Boolean): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums a WHERE $ALBUM_FILTER ORDER BY RANDOM() LIMIT :limit")
    suspend fun random(allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): List<AlbumEntity>

    @Query("SELECT * FROM albums a WHERE a.artistId = :artistId AND $ALBUM_FILTER ORDER BY year DESC")
    fun byArtist(artistId: String, allFolders: Boolean, folders: Collection<String>, offline: Boolean): Flow<List<AlbumEntity>>

    @Query("SELECT * FROM albums a WHERE a.search LIKE '%' || :q || '%' AND $ALBUM_FILTER ORDER BY name COLLATE NOCASE LIMIT :limit")
    fun search(q: String, allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): Flow<List<AlbumEntity>>

    @Query("UPDATE albums SET played = :time, playCount = playCount + 1 WHERE id = :id")
    suspend fun markPlayed(id: String, time: Long)

    @Query("UPDATE albums SET starred = :starred WHERE id = :id") suspend fun setStarred(id: String, starred: Boolean)
    @Query("UPDATE albums SET starred = 0 WHERE starred = 1") suspend fun clearStarred()
    @Query("UPDATE albums SET starred = 1 WHERE id IN (:ids)") suspend fun markStarred(ids: List<String>)
}
