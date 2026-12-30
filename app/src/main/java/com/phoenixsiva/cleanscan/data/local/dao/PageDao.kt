package com.phoenixsiva.cleanscan.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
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

    @Update
    suspend fun updateAll(pages: List<PageEntity>)

    @Query("UPDATE pages SET position = :position WHERE id = :pageId")
    suspend fun updatePosition(pageId: String, position: Int)

    @Query("UPDATE documents SET updated_at = :updatedAt WHERE id = :documentId")
    suspend fun touchDocument(documentId: String, updatedAt: Long)

    @Transaction
    suspend fun replaceOrder(documentId: String, orderedPageIds: List<String>, updatedAt: Long) {
        orderedPageIds.forEachIndexed { index, pageId ->
            updatePosition(pageId = pageId, position = index)
        }
        touchDocument(documentId = documentId, updatedAt = updatedAt)
    }

    @Delete
    suspend fun delete(page: PageEntity)

    @Query("DELETE FROM pages WHERE id = :id")
    suspend fun deleteById(id: String)
}
