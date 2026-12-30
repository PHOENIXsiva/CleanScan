package com.phoenixsiva.cleanscan.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.phoenixsiva.cleanscan.data.local.entity.PageEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PageDao {
    @Query("SELECT * FROM pages WHERE document_id = :documentId ORDER BY position ASC")
    fun observeForDocument(documentId: String): Flow<List<PageEntity>>

    @Query("SELECT * FROM pages WHERE document_id = :documentId ORDER BY position ASC")
    suspend fun getForDocument(documentId: String): List<PageEntity>

    @Query("SELECT * FROM pages WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): PageEntity?

    @Query("SELECT * FROM pages WHERE ocr_text LIKE '%' || :query || '%' ORDER BY document_id, position ASC")
    fun searchByOcrText(query: String): Flow<List<PageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(page: PageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(pages: List<PageEntity>)

    @Update
    suspend fun update(page: PageEntity)

    @Delete
    suspend fun delete(page: PageEntity)

    @Query("DELETE FROM pages WHERE id = :id")
    suspend fun deleteById(id: String)
}
