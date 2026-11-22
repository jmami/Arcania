package org.arcania.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Upsert
import androidx.sqlite.execSQL
import kotlinx.coroutines.flow.Flow

/*
 * Every browse query takes the same filter arguments:
 *   :allFolders / :folders  -> library (music folder) filter
 *   :offline                -> only content that is fully downloaded
 */
private const val DOWNLOADED = "(SELECT songId FROM downloads WHERE state = 2)"
private const val SONG_FILTER =
    "(:allFolders OR s.folderId IN (:folders)) AND (:offline = 0 OR s.id IN $DOWNLOADED)"
private const val ALBUM_FILTER =
    "(:allFolders OR a.folderId IN (:folders)) AND " +
        "(:offline = 0 OR a.id IN (SELECT albumId FROM songs WHERE id IN $DOWNLOADED))"
private const val ARTIST_FILTER =
    "(:allFolders OR ar.id IN (SELECT artistId FROM artist_folders WHERE folderId IN (:folders))) AND " +
        "(:offline = 0 OR ar.id IN (SELECT artistId FROM songs WHERE id IN $DOWNLOADED) " +
        "OR ar.id IN (SELECT artistId FROM albums WHERE id IN (SELECT albumId FROM songs WHERE id IN $DOWNLOADED)))"

/** Songs the user excluded from mixes and from the automatic queue continuation. */
private const val MIXABLE = "s.id NOT IN (SELECT songId FROM mix_exclusions)"

data class YearBucket(val decade: Int, val count: Int)
data class GenreCount(val genre: String, val count: Int)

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

@Dao
interface DownloadDao {
    @Upsert suspend fun upsert(item: DownloadEntity)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertIgnore(items: List<DownloadEntity>)
    @Query("SELECT * FROM downloads") fun all(): Flow<List<DownloadEntity>>
    @Query("SELECT * FROM downloads WHERE songId = :id") suspend fun get(id: String): DownloadEntity?
    @Query("SELECT * FROM downloads WHERE state = 0 ORDER BY addedAt LIMIT 1") suspend fun nextQueued(): DownloadEntity?
    @Query("SELECT COUNT(*) FROM downloads WHERE state IN (0, 1)") suspend fun pendingCount(): Int
    @Query("UPDATE downloads SET state = 0 WHERE state IN (1, 3)") suspend fun requeueInterrupted()
    @Query("UPDATE downloads SET state = :state, progress = :progress WHERE songId = :id")
    suspend fun setState(id: String, state: Int, progress: Float = 0f)
    @Query("SELECT * FROM downloads WHERE songId IN (:ids)") suspend fun byIds(ids: List<String>): List<DownloadEntity>
    @Query("DELETE FROM downloads WHERE songId IN (:ids)") suspend fun delete(ids: List<String>)
    @Query("SELECT * FROM downloads WHERE state = 2") suspend fun done(): List<DownloadEntity>
    @Query("SELECT COALESCE(SUM(bytes), 0) FROM downloads WHERE state = 2") fun totalBytes(): Flow<Long>
}

@Dao
interface PendingDao {
    @Insert suspend fun insert(item: PendingActionEntity)
    @Query("SELECT * FROM pending_actions ORDER BY id") suspend fun all(): List<PendingActionEntity>
    @Query("DELETE FROM pending_actions WHERE id = :id") suspend fun delete(id: Long)
}

@Dao
interface MixExclusionDao {
    @Query("SELECT songId FROM mix_exclusions") fun ids(): Flow<List<String>>
    @Query("SELECT songId FROM mix_exclusions") suspend fun idsNow(): List<String>
    @Upsert suspend fun add(item: MixExclusionEntity)
    @Query("DELETE FROM mix_exclusions WHERE songId = :id") suspend fun remove(id: String)
}

@Dao
interface RadioDao {
    @Query("SELECT * FROM radios WHERE pending != 3 ORDER BY name COLLATE NOCASE") fun visible(): Flow<List<RadioEntity>>
    @Query("SELECT * FROM radios") suspend fun all(): List<RadioEntity>
    @Query("SELECT * FROM radios WHERE id = :id") suspend fun get(id: String): RadioEntity?
    @Upsert suspend fun upsert(item: RadioEntity)
    @Upsert suspend fun upsertAll(items: List<RadioEntity>)
    @Query("DELETE FROM radios WHERE id = :id") suspend fun delete(id: String)
}

@Dao
interface FolderDao {
    @Upsert suspend fun upsertAll(items: List<FolderEntity>)
    @Query("DELETE FROM folders WHERE id NOT IN (:keep)") suspend fun deleteOthers(keep: List<String>)
    @Query("SELECT * FROM folders ORDER BY name") fun all(): Flow<List<FolderEntity>>
}

/** Wipes the server mirror on logout; podcasts (local only) are kept. */
@Dao
interface ResetDao {
    @Query("DELETE FROM folders") suspend fun folders()
    @Query("DELETE FROM songs") suspend fun songs()
    @Query("DELETE FROM albums") suspend fun albums()
    @Query("DELETE FROM artists") suspend fun artists()
    @Query("DELETE FROM artist_folders") suspend fun artistFolders()
    @Query("DELETE FROM playlists") suspend fun playlists()
    @Query("DELETE FROM playlist_songs") suspend fun playlistSongs()
    @Query("DELETE FROM downloads") suspend fun downloads()
    @Query("DELETE FROM pending_actions") suspend fun pending()
    @Query("DELETE FROM radios") suspend fun radios()
    @Query("DELETE FROM mix_exclusions") suspend fun mixExclusions()

    @Transaction
    suspend fun clearLibrary() {
        folders(); songs(); albums(); artists(); artistFolders(); playlists(); playlistSongs()
        downloads(); pending(); radios(); mixExclusions()
    }
}

/** v2 adds accent-free search keys; they are filled by the next sync. */
val MIGRATION_1_2 = object : androidx.room.migration.Migration(1, 2) {
    override fun migrate(db: androidx.sqlite.SQLiteConnection) {
        for (table in listOf("songs", "albums", "artists")) {
            db.execSQL("ALTER TABLE $table ADD COLUMN search TEXT NOT NULL DEFAULT ''")
        }
    }
}

/** v3 adds internet radio stations. */
val MIGRATION_2_3 = object : androidx.room.migration.Migration(2, 3) {
    override fun migrate(db: androidx.sqlite.SQLiteConnection) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `radios` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `streamUrl` TEXT NOT NULL, " +
                "`homePageUrl` TEXT, `pending` INTEGER NOT NULL, `localOnly` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
                "PRIMARY KEY(`id`))"
        )
    }
}

/** v4 lets songs be excluded from mixes. */
val MIGRATION_3_4 = object : androidx.room.migration.Migration(3, 4) {
    override fun migrate(db: androidx.sqlite.SQLiteConnection) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `mix_exclusions` (`songId` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, PRIMARY KEY(`songId`))")
    }
}

@Database(
    entities = [
        FolderEntity::class, SongEntity::class, AlbumEntity::class, ArtistEntity::class,
        ArtistFolderEntity::class, PlaylistEntity::class, PlaylistSongEntity::class,
        DownloadEntity::class, PendingActionEntity::class, RadioEntity::class, MixExclusionEntity::class,
        PodcastEntity::class, EpisodeEntity::class,
    ],
    version = 5,
    exportSchema = true,
    // v5 adds podcasts (new tables only).
    autoMigrations = [androidx.room.AutoMigration(from = 4, to = 5)],
)
abstract class ArcaniaDatabase : RoomDatabase() {
    abstract fun songs(): SongDao
    abstract fun albums(): AlbumDao
    abstract fun artists(): ArtistDao
    abstract fun playlists(): PlaylistDao
    abstract fun downloads(): DownloadDao
    abstract fun pending(): PendingDao
    abstract fun folders(): FolderDao
    abstract fun radios(): RadioDao
    abstract fun mixExclusions(): MixExclusionDao
    abstract fun podcasts(): PodcastDao
    abstract fun episodes(): EpisodeDao
    abstract fun reset(): ResetDao

    companion object {
        fun create(context: Context): ArcaniaDatabase =
            Room.databaseBuilder(context, ArcaniaDatabase::class.java, "library.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .fallbackToDestructiveMigration(dropAllTables = true)
                .build()
    }
}

