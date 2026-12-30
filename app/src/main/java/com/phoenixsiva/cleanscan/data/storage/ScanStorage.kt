package com.phoenixsiva.cleanscan.data.storage

import android.content.Context
import java.io.File
import java.util.UUID

object ScanStorage {
    private const val SCANS_DIR = "scans"
    private const val EXPORTS_DIR = "exports"
    private val UNSAFE_FILE_CHARS = Regex("[^A-Za-z0-9._-]+")

    fun createTempCaptureFile(context: Context): File {
        val dir = File(context.cacheDir, SCANS_DIR).apply { mkdirs() }
        return File(dir, "raw_${UUID.randomUUID()}.jpg")
    }

    fun documentDir(context: Context, documentId: String): File {
        return File(File(context.filesDir, SCANS_DIR), documentId).apply { mkdirs() }
    }

    fun originalPageFile(context: Context, documentId: String, pageId: String): File {
        return File(documentDir(context, documentId), "${pageId}_orig.jpg")
    }

    fun processedPageFile(context: Context, documentId: String, pageId: String): File {
        return File(documentDir(context, documentId), "${pageId}_proc.jpg")
    }

    fun exportPdfFile(context: Context, documentName: String): File {
        val dir = File(context.cacheDir, EXPORTS_DIR).apply {
            mkdirs()
            // Remove older temporary exports to keep cache small
            listFiles()?.forEach { old ->
                if (old.isFile && System.currentTimeMillis() - old.lastModified() > 24 * 60 * 60 * 1000L) {
                    old.delete()
                }
            }
        }
        val safeName = sanitizeFileName(documentName)
        return File(dir, "$safeName.pdf")
    }

    fun sanitizeFileName(rawName: String): String {
        val cleaned = rawName.trim()
            .replace(UNSAFE_FILE_CHARS, "_")
            .trim('_', '.')
            .take(64)
        return cleaned.ifEmpty { "CleanScan_Document" }
    }

    fun deleteDocumentFiles(context: Context, documentId: String) {
        val dir = File(File(context.filesDir, SCANS_DIR), documentId)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }

    fun deleteFileQuietly(path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            if (file.exists()) {
                file.delete()
            }
        }
    }
}
