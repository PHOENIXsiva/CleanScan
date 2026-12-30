package com.phoenixsiva.cleanscan.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "sync_state")
data class SyncStateEntity(
    @PrimaryKey
    @ColumnInfo(name = "item_id")
    val itemId: String,
    @ColumnInfo(name = "item_type")
    val itemType: String,
    val provider: String,
    @ColumnInfo(name = "remote_id")
    val remoteId: String? = null,
    @ColumnInfo(name = "last_synced_at")
    val lastSyncedAt: Long? = null,
    @ColumnInfo(defaultValue = "'pending'")
    val status: String = STATUS_PENDING
) {
    companion object {
        const val ITEM_FOLDER = "folder"
        const val ITEM_DOCUMENT = "document"
        const val ITEM_PAGE = "page"

        const val PROVIDER_GDRIVE = "gdrive"
        const val PROVIDER_DROPBOX = "dropbox"

        const val STATUS_PENDING = "pending"
        const val STATUS_SYNCING = "syncing"
        const val STATUS_SYNCED = "synced"
        const val STATUS_FAILED = "failed"
    }
}
