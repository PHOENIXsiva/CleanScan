package com.phoenixsiva.cleanscan.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.phoenixsiva.cleanscan.data.local.entity.SyncStateEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SyncStateDao {
    @Query("SELECT * FROM sync_state WHERE item_id = :itemId LIMIT 1")
    suspend fun getByItemId(itemId: String): SyncStateEntity?

    @Query("SELECT * FROM sync_state WHERE status = :status")
    fun observeByStatus(status: String): Flow<List<SyncStateEntity>>

    @Query("SELECT * FROM sync_state WHERE provider = :provider")
    fun observeByProvider(provider: String): Flow<List<SyncStateEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(syncState: SyncStateEntity)

    @Query("UPDATE sync_state SET status = :status, last_synced_at = :lastSyncedAt WHERE item_id = :itemId")
    suspend fun updateStatus(itemId: String, status: String, lastSyncedAt: Long?)

    @Delete
    suspend fun delete(syncState: SyncStateEntity)

    @Query("DELETE FROM sync_state WHERE item_id = :itemId")
    suspend fun deleteByItemId(itemId: String)
}
