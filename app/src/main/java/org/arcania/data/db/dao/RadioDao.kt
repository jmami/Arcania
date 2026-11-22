package org.arcania.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import org.arcania.data.db.RadioEntity

@Dao
interface RadioDao {
    @Query("SELECT * FROM radios WHERE pending != 3 ORDER BY name COLLATE NOCASE") fun visible(): Flow<List<RadioEntity>>
    @Query("SELECT * FROM radios") suspend fun all(): List<RadioEntity>
    @Query("SELECT * FROM radios WHERE id = :id") suspend fun get(id: String): RadioEntity?
    @Upsert suspend fun upsert(item: RadioEntity)
    @Upsert suspend fun upsertAll(items: List<RadioEntity>)
    @Query("DELETE FROM radios WHERE id = :id") suspend fun delete(id: String)
}
