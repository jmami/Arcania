package org.arcania.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import org.arcania.data.db.PendingActionEntity

@Dao
interface PendingDao {
    @Insert suspend fun insert(item: PendingActionEntity)
    @Query("SELECT * FROM pending_actions ORDER BY id") suspend fun all(): List<PendingActionEntity>
    @Query("DELETE FROM pending_actions WHERE id = :id") suspend fun delete(id: Long)
}
