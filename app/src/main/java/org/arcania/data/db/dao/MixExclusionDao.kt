package org.arcania.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import org.arcania.data.db.MixExclusionEntity

@Dao
interface MixExclusionDao {
    @Query("SELECT songId FROM mix_exclusions") fun ids(): Flow<List<String>>
    @Query("SELECT songId FROM mix_exclusions") suspend fun idsNow(): List<String>
    @Upsert suspend fun add(item: MixExclusionEntity)
    @Query("DELETE FROM mix_exclusions WHERE songId = :id") suspend fun remove(id: String)
}
