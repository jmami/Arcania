package org.arcania.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import org.arcania.data.db.GenreCount
import org.arcania.data.db.SongEntity
import org.arcania.data.db.YearBucket

@Dao
interface SongDao {
    @Upsert suspend fun upsertAll(items: List<SongEntity>)

    @Query("SELECT id FROM songs WHERE syncStamp < :stamp") suspend fun staleIds(stamp: Long): List<String>
    @Query("DELETE FROM songs WHERE syncStamp < :stamp") suspend fun deleteStale(stamp: Long)

    @Query("SELECT * FROM songs WHERE id = :id") suspend fun get(id: String): SongEntity?
    @Query("SELECT * FROM songs WHERE id IN (:ids)") suspend fun byIds(ids: List<String>): List<SongEntity>
    @Query("SELECT COUNT(*) FROM songs") fun count(): Flow<Int>
    @Query("SELECT COUNT(*) FROM songs WHERE search = ''") suspend fun countUnindexed(): Int

    @Query("SELECT * FROM songs WHERE albumId = :albumId ORDER BY discNumber, track, title")
    fun byAlbum(albumId: String): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs WHERE albumId = :albumId ORDER BY discNumber, track, title")
    suspend fun byAlbumNow(albumId: String): List<SongEntity>

    @Query("SELECT * FROM songs s WHERE $SONG_FILTER ORDER BY title COLLATE NOCASE LIMIT :limit")
    fun all(allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): Flow<List<SongEntity>>

    /** Titles in [all]'s order: lets the fast scroller place letters without loading every song. */
    @Query("SELECT title FROM songs s WHERE $SONG_FILTER ORDER BY title COLLATE NOCASE")
    fun titles(allFolders: Boolean, folders: Collection<String>, offline: Boolean): Flow<List<String>>

    @Query("SELECT * FROM songs s WHERE s.starred AND $SONG_FILTER ORDER BY title COLLATE NOCASE")
    fun starred(allFolders: Boolean, folders: Collection<String>, offline: Boolean): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs s WHERE $SONG_FILTER ORDER BY created DESC LIMIT :limit")
    fun recentlyAdded(allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs s WHERE $SONG_FILTER AND $MIXABLE ORDER BY RANDOM() LIMIT :limit")
    suspend fun random(allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): List<SongEntity>

    @Query("SELECT * FROM songs s WHERE s.starred AND $SONG_FILTER AND $MIXABLE ORDER BY RANDOM() LIMIT :limit")
    suspend fun randomStarred(allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): List<SongEntity>

    @Query("SELECT * FROM songs s WHERE s.year BETWEEN :from AND :to AND $SONG_FILTER AND $MIXABLE ORDER BY RANDOM() LIMIT :limit")
    suspend fun randomByYears(from: Int, to: Int, allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): List<SongEntity>

    @Query("SELECT * FROM songs s WHERE s.genre = :genre AND $SONG_FILTER AND $MIXABLE ORDER BY RANDOM() LIMIT :limit")
    suspend fun randomByGenre(genre: String, allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): List<SongEntity>

    @Query("SELECT * FROM songs s WHERE s.artistId = :artistId AND $SONG_FILTER AND $MIXABLE ORDER BY RANDOM() LIMIT :limit")
    suspend fun randomByArtist(artistId: String, allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): List<SongEntity>

    @Query("SELECT * FROM songs s WHERE (s.artistId = :artistId OR s.albumId IN (SELECT id FROM albums WHERE artistId = :artistId)) AND $SONG_FILTER ORDER BY playCount DESC, title LIMIT :limit")
    fun topByArtist(artistId: String, allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): Flow<List<SongEntity>>

    @Query("SELECT * FROM songs s WHERE (s.artistId = :artistId OR s.albumId IN (SELECT id FROM albums WHERE artistId = :artistId)) AND $SONG_FILTER")
    suspend fun allByArtist(artistId: String, allFolders: Boolean, folders: Collection<String>, offline: Boolean): List<SongEntity>

    @Query("SELECT * FROM songs s WHERE (s.artistId = :artistId OR s.albumId IN (SELECT id FROM albums WHERE artistId = :artistId)) AND $SONG_FILTER ORDER BY s.year, s.album COLLATE NOCASE, s.discNumber, s.track, s.title")
    fun byArtist(artistId: String, allFolders: Boolean, folders: Collection<String>, offline: Boolean): Flow<List<SongEntity>>

    @Query("SELECT genre, COUNT(*) AS count FROM songs s WHERE (s.artistId = :artistId OR s.albumId IN (SELECT id FROM albums WHERE artistId = :artistId)) AND genre IS NOT NULL AND genre != '' AND $SONG_FILTER GROUP BY genre ORDER BY count DESC")
    fun genresByArtist(artistId: String, allFolders: Boolean, folders: Collection<String>, offline: Boolean): Flow<List<GenreCount>>

    @Query("SELECT * FROM songs s WHERE s.genre = :genre AND $SONG_FILTER ORDER BY s.artist COLLATE NOCASE, s.year, s.album COLLATE NOCASE, s.discNumber, s.track")
    fun byGenre(genre: String, allFolders: Boolean, folders: Collection<String>, offline: Boolean): Flow<List<SongEntity>>

    @Query(
        "SELECT * FROM songs s WHERE s.search LIKE '%' || :q || '%' " +
            "AND $SONG_FILTER ORDER BY (s.search LIKE :q || '%') DESC, title COLLATE NOCASE LIMIT :limit"
    )
    fun search(q: String, allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): Flow<List<SongEntity>>

    @Query("SELECT (year / 10) * 10 AS decade, COUNT(*) AS count FROM songs s WHERE year > 0 AND $SONG_FILTER GROUP BY decade ORDER BY decade")
    fun decades(allFolders: Boolean, folders: Collection<String>, offline: Boolean): Flow<List<YearBucket>>

    @Query("SELECT genre, COUNT(*) AS count FROM songs s WHERE genre IS NOT NULL AND genre != '' AND $SONG_FILTER GROUP BY genre ORDER BY count DESC LIMIT :limit")
    fun genres(allFolders: Boolean, folders: Collection<String>, offline: Boolean, limit: Int): Flow<List<GenreCount>>

    @Query("UPDATE songs SET played = :time, playCount = playCount + 1 WHERE id = :id")
    suspend fun markPlayed(id: String, time: Long)

    @Query("UPDATE songs SET starred = :starred WHERE id = :id") suspend fun setStarred(id: String, starred: Boolean)
    @Query("UPDATE songs SET starred = 0 WHERE starred = 1") suspend fun clearStarred()
    @Query("UPDATE songs SET starred = 1 WHERE id IN (:ids)") suspend fun markStarred(ids: List<String>)
}
