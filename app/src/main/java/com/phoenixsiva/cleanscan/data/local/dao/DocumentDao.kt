package com.phoenixsiva.cleanscan.data.local.dao

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.phoenixsiva.cleanscan.data.local.entity.DocumentEntity
import com.phoenixsiva.cleanscan.data.local.entity.PageEntity
import kotlinx.coroutines.flow.Flow

data class DocumentSummary(
    val id: String,
    @ColumnInfo(name = "folder_id")
    val folderId: String?,
    val name: String,
    val pinned: Boolean,
    @ColumnInfo(name = "created_at")
    val createdAt: Long,
    @ColumnInfo(name = "updated_at")
    val updatedAt: Long,
    @ColumnInfo(name = "page_count")
    val pageCount: Int,
    @ColumnInfo(name = "thumbnail_path")
    val thumbnailPath: String?
)

@Dao
interface DocumentDao {
    @Query(
        """
        SELECT d.id, d.folder_id, d.name, d.pinned, d.created_at, d.updated_at,
               COUNT(p.id) AS page_count,
               (SELECT COALESCE(p2.processed_path, p2.original_path)
                FROM pages p2
                WHERE p2.document_id = d.id
                ORDER BY p2.position ASC
                LIMIT 1) AS thumbnail_path
        FROM documents d
        LEFT JOIN pages p ON p.document_id = d.id
        GROUP BY d.id
        ORDER BY d.pinned DESC, d.updated_at DESC
        """
    )
    fun observeSummariesNewestFirst(): Flow<List<DocumentSummary>>

    @Query(
        """
        SELECT d.id, d.folder_id, d.name, d.pinned, d.created_at, d.updated_at,
               COUNT(p.id) AS page_count,
               (SELECT COALESCE(p2.processed_path, p2.original_path)
                FROM pages p2
                WHERE p2.document_id = d.id
                ORDER BY p2.position ASC
                LIMIT 1) AS thumbnail_path
        FROM documents d
        LEFT JOIN pages p ON p.document_id = d.id
        GROUP BY d.id
        ORDER BY d.pinned DESC, d.updated_at ASC
        """
    )
    fun observeSummariesOldestFirst(): Flow<List<DocumentSummary>>

    @Query("SELECT * FROM documents WHERE folder_id = :folderId ORDER BY pinned DESC, updated_at DESC")
    fun observeByFolder(folderId: String): Flow<List<DocumentEntity>>

    @Query("SELECT * FROM documents WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): DocumentEntity?

    @Query("SELECT * FROM documents WHERE name LIKE '%' || :query || '%' ORDER BY pinned DESC, updated_at DESC")
    fun searchByName(query: String): Flow<List<DocumentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(document: DocumentEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPages(pages: List<PageEntity>)

    @Transaction
    suspend fun insertDocumentWithPages(document: DocumentEntity, pages: List<PageEntity>) {
        upsert(document)
        insertPages(pages)
    }

    @Update
    suspend fun update(document: DocumentEntity)

    @Query("UPDATE documents SET name = :name, updated_at = :updatedAt WHERE id = :id")
    suspend fun rename(id: String, name: String, updatedAt: Long)

    @Query("UPDATE documents SET pinned = :pinned, updated_at = :updatedAt WHERE id = :id")
    suspend fun setPinned(id: String, pinned: Boolean, updatedAt: Long)

    @Delete
    suspend fun delete(document: DocumentEntity)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteById(id: String)
}
