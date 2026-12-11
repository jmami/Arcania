package org.arcania.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import org.arcania.data.db.dao.AlbumDao
import org.arcania.data.db.dao.ArtistDao
import org.arcania.data.db.dao.DownloadDao
import org.arcania.data.db.dao.EpisodeDao
import org.arcania.data.db.dao.FolderDao
import org.arcania.data.db.dao.MixExclusionDao
import org.arcania.data.db.dao.PendingDao
import org.arcania.data.db.dao.PlaylistDao
import org.arcania.data.db.dao.PodcastDao
import org.arcania.data.db.dao.RadioDao
import org.arcania.data.db.dao.ResetDao
import org.arcania.data.db.dao.SongDao

/*
 * Entities live in Entities.kt / PodcastEntities.kt, DAOs in the dao package
 * and the hand-written migrations in Migrations.kt.
 */
@Database(
    entities = [
        FolderEntity::class, SongEntity::class, AlbumEntity::class, ArtistEntity::class,
        ArtistFolderEntity::class, PlaylistEntity::class, PlaylistSongEntity::class,
        DownloadEntity::class, PendingActionEntity::class, RadioEntity::class, MixExclusionEntity::class,
        PodcastEntity::class, EpisodeEntity::class,
    ],
    version = 6,
    exportSchema = true,
    // v5 adds podcasts (new tables only); v6 the songs' MusicBrainz id.
    autoMigrations = [AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6)],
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
