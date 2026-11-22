package org.arcania.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import org.arcania.data.db.ArtistEntity
import org.arcania.data.db.ArtistFolderEntity

@Dao
interface ArtistDao {
    @Upsert suspend fun upsertAll(items: List<ArtistEntity>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertFolders(items: List<ArtistFolderEntity>)
    @Query("DELETE FROM artist_folders") suspend fun clearFolders()
    @Query("DELETE FROM artists WHERE syncStamp < :stamp") suspend fun deleteStale(stamp: Long)

    @Query("SELECT * FROM artists WHERE id = :id") fun get(id: String): Flow<ArtistEntity?>

    @Query("SELECT * FROM artists ar WHERE $ARTIST_FILTER ORDER BY name COLLATE NOCASE")
    fun all(allFolders: Boolean, folders: Collection<String>, offline: Boolean): Flow<List<ArtistEntity>>

    @Query("SELECT * FROM artists ar WHERE $ARTIST_FILTER ORDER BY RANDOM() LIMIT :limit")
    suspend fun random(allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): List<ArtistEntity>

    @Query("SELECT * FROM artists ar WHERE ar.starred AND $ARTIST_FILTER ORDER BY name COLLATE NOCASE")
    fun starred(allFolders: Boolean, folders: Collection<String>, offline: Boolean): Flow<List<ArtistEntity>>

    @Query("SELECT * FROM artists ar WHERE ar.search LIKE '%' || :q || '%' AND $ARTIST_FILTER ORDER BY name COLLATE NOCASE LIMIT :limit")
    fun search(q: String, allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): Flow<List<ArtistEntity>>

    @Query("UPDATE artists SET starred = :starred WHERE id = :id") suspend fun setStarred(id: String, starred: Boolean)
    @Query("UPDATE artists SET starred = 0 WHERE starred = 1") suspend fun clearStarred()
    @Query("UPDATE artists SET starred = 1 WHERE id IN (:ids)") suspend fun markStarred(ids: List<String>)
}
