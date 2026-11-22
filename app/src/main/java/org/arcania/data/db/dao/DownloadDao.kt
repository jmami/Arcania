package org.arcania.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import org.arcania.data.db.DownloadEntity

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
