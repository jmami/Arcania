package org.arcania.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import org.arcania.data.db.PlaylistEntity
import org.arcania.data.db.PlaylistSongEntity
import org.arcania.data.db.SongEntity

@Dao
interface PlaylistDao {
    @Upsert suspend fun upsert(item: PlaylistEntity)
    @Query("DELETE FROM playlists WHERE syncStamp < :stamp") suspend fun deleteStale(stamp: Long)
    @Query("DELETE FROM playlist_songs WHERE playlistId NOT IN (SELECT id FROM playlists)") suspend fun deleteOrphanEntries()

    @Query("SELECT * FROM playlists ORDER BY name COLLATE NOCASE") fun all(): Flow<List<PlaylistEntity>>
    @Query("SELECT * FROM playlists") suspend fun allNow(): List<PlaylistEntity>
    @Query("SELECT * FROM playlists WHERE id = :id") fun get(id: String): Flow<PlaylistEntity?>
    @Query("SELECT * FROM playlists WHERE offline") suspend fun offline(): List<PlaylistEntity>
    @Query("UPDATE playlists SET offline = :offline WHERE id = :id") suspend fun setOffline(id: String, offline: Boolean)
    @Query("UPDATE playlists SET offline = 0") suspend fun clearOffline()

    @Query("SELECT s.* FROM playlist_songs p JOIN songs s ON s.id = p.songId WHERE p.playlistId = :id ORDER BY p.position")
    fun songs(id: String): Flow<List<SongEntity>>

    @Query("SELECT songId FROM playlist_songs WHERE playlistId = :id ORDER BY position")
    suspend fun songIds(id: String): List<String>

    @Query("DELETE FROM playlist_songs WHERE playlistId = :id") suspend fun clearEntries(id: String)
    @Insert suspend fun insertEntries(items: List<PlaylistSongEntity>)

    @Transaction
    suspend fun replaceEntries(id: String, songIds: List<String>) {
        clearEntries(id)
        insertEntries(songIds.mapIndexed { i, s -> PlaylistSongEntity(id, i, s) })
    }
}
