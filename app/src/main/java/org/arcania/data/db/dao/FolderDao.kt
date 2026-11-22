package org.arcania.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import org.arcania.data.db.FolderEntity

@Dao
interface FolderDao {
    @Upsert suspend fun upsertAll(items: List<FolderEntity>)
    @Query("DELETE FROM folders WHERE id NOT IN (:keep)") suspend fun deleteOthers(keep: List<String>)
    @Query("SELECT * FROM folders ORDER BY name") fun all(): Flow<List<FolderEntity>>
}
