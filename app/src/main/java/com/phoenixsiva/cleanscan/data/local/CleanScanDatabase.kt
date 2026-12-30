package com.phoenixsiva.cleanscan.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.phoenixsiva.cleanscan.data.local.dao.DocumentDao
import com.phoenixsiva.cleanscan.data.local.dao.FolderDao
import com.phoenixsiva.cleanscan.data.local.dao.PageDao
import com.phoenixsiva.cleanscan.data.local.dao.SignatureDao
import com.phoenixsiva.cleanscan.data.local.dao.SyncStateDao
import com.phoenixsiva.cleanscan.data.local.entity.DocumentEntity
import com.phoenixsiva.cleanscan.data.local.entity.FolderEntity
import com.phoenixsiva.cleanscan.data.local.entity.PageEntity
import com.phoenixsiva.cleanscan.data.local.entity.SignatureEntity
import com.phoenixsiva.cleanscan.data.local.entity.SyncStateEntity

@Database(
    entities = [
        FolderEntity::class,
        DocumentEntity::class,
        PageEntity::class,
        SignatureEntity::class,
        SyncStateEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class CleanScanDatabase : RoomDatabase() {
    abstract fun folderDao(): FolderDao
    abstract fun documentDao(): DocumentDao
    abstract fun pageDao(): PageDao
    abstract fun signatureDao(): SignatureDao
    abstract fun syncStateDao(): SyncStateDao

    companion object {
        private const val DATABASE_NAME = "cleanscan.db"

        @Volatile
        private var INSTANCE: CleanScanDatabase? = null

        fun getInstance(context: Context): CleanScanDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    CleanScanDatabase::class.java,
                    DATABASE_NAME
                ).build().also { INSTANCE = it }
            }
        }
    }
}
