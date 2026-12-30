package com.phoenixsiva.cleanscan.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "pages",
    foreignKeys = [
        ForeignKey(
            entity = DocumentEntity::class,
            parentColumns = ["id"],
            childColumns = ["document_id"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(
            value = ["document_id", "position"],
            orders = [Index.Order.ASC, Index.Order.ASC],
            name = "idx_pages_doc_pos"
        ),
        Index(value = ["ocr_text"], name = "idx_pages_ocr")
    ]
)
data class PageEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "document_id")
    val documentId: String,
    val position: Int,
    @ColumnInfo(name = "original_path")
    val originalPath: String,
    @ColumnInfo(name = "processed_path")
    val processedPath: String? = null,
    @ColumnInfo(name = "crop_points")
    val cropPoints: String? = null,
    @ColumnInfo(name = "rotation_deg", defaultValue = "0")
    val rotationDeg: Int = 0,
    @ColumnInfo(name = "filter_name", defaultValue = "'auto'")
    val filterName: String = "auto",
    @ColumnInfo(name = "ocr_text")
    val ocrText: String? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: Long
)
