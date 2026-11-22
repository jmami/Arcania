package org.arcania.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction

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
