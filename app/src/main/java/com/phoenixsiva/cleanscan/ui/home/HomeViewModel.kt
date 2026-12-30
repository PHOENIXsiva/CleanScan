package com.phoenixsiva.cleanscan.ui.home

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.phoenixsiva.cleanscan.data.local.dao.DocumentDao
import com.phoenixsiva.cleanscan.data.local.dao.DocumentSummary
import com.phoenixsiva.cleanscan.data.local.entity.DocumentEntity
import com.phoenixsiva.cleanscan.data.local.entity.PageEntity
import com.phoenixsiva.cleanscan.data.storage.CropPoints
import com.phoenixsiva.cleanscan.data.storage.ImageProcessor
import com.phoenixsiva.cleanscan.data.storage.ScanFilter
import com.phoenixsiva.cleanscan.data.storage.ScanStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

enum class SortOrder {
    NEWEST_FIRST,
    OLDEST_FIRST
}

enum class LibraryViewMode {
    LIST,
    GRID
}

data class HomeUiState(
    val documents: List<DocumentSummary> = emptyList(),
    val sortOrder: SortOrder = SortOrder.NEWEST_FIRST,
    val viewMode: LibraryViewMode = LibraryViewMode.LIST,
    val isLoading: Boolean = true,
    val isImporting: Boolean = false,
    val importError: Boolean = false,
)

private data class ImportState(
    val isImporting: Boolean = false,
    val importError: Boolean = false,
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val documentDao: DocumentDao
) : ViewModel() {

    private val sortOrder = MutableStateFlow(SortOrder.NEWEST_FIRST)
    private val viewMode = MutableStateFlow(LibraryViewMode.LIST)
    private val importState = MutableStateFlow(ImportState())

    private val documentsFlow = sortOrder.flatMapLatest { order ->
        when (order) {
            SortOrder.NEWEST_FIRST -> documentDao.observeSummariesNewestFirst()
            SortOrder.OLDEST_FIRST -> documentDao.observeSummariesOldestFirst()
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        documentsFlow,
        sortOrder,
        viewMode,
        importState
    ) { docs, currentSort, currentViewMode, currentImport ->
        HomeUiState(
            documents = docs,
            sortOrder = currentSort,
            viewMode = currentViewMode,
            isLoading = false,
            isImporting = currentImport.isImporting,
            importError = currentImport.importError
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = HomeUiState()
    )

    fun toggleSortOrder() {
        sortOrder.value = when (sortOrder.value) {
            SortOrder.NEWEST_FIRST -> SortOrder.OLDEST_FIRST
            SortOrder.OLDEST_FIRST -> SortOrder.NEWEST_FIRST
        }
    }

    fun toggleViewMode() {
        viewMode.value = when (viewMode.value) {
            LibraryViewMode.LIST -> LibraryViewMode.GRID
            LibraryViewMode.GRID -> LibraryViewMode.LIST
        }
    }

    fun clearImportError() {
        importState.value = importState.value.copy(importError = false)
    }

    fun renameDocument(documentId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            documentDao.rename(
                id = documentId,
                name = trimmed,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    fun togglePin(document: DocumentSummary) {
        viewModelScope.launch {
            documentDao.setPinned(
                id = document.id,
                pinned = !document.pinned,
                updatedAt = System.currentTimeMillis()
            )
        }
    }

    fun deleteDocument(context: Context, documentId: String) {
        val appContext = context.applicationContext
        viewModelScope.launch(Dispatchers.IO) {
            documentDao.deleteById(documentId)
            ScanStorage.deleteDocumentFiles(appContext, documentId)
        }
    }

    fun importImages(
        context: Context,
        uris: List<Uri>,
        onSingleImageReady: (copiedPath: String) -> Unit,
        onDocumentReady: (documentId: String, documentName: String) -> Unit
    ) {
        if (uris.isEmpty() || importState.value.isImporting) return

        val appContext = context.applicationContext
        importState.value = ImportState(isImporting = true, importError = false)

        viewModelScope.launch {
            if (uris.size == 1) {
                val result = withContext(Dispatchers.IO) {
                    val pendingFile = ScanStorage.createPendingImportFile(appContext)
                    runCatching {
                        ScanStorage.copyUriToFile(appContext, uris.first(), pendingFile)
                        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        BitmapFactory.decodeFile(pendingFile.absolutePath, bounds)
                        check(bounds.outWidth > 0 && bounds.outHeight > 0) {
                            "Selected file is not a readable image."
                        }
                        pendingFile.absolutePath
                    }.onFailure {
                        ScanStorage.deleteFileQuietly(pendingFile.absolutePath)
                    }
                }

                result.onSuccess { copiedPath ->
                    importState.value = ImportState(isImporting = false, importError = false)
                    onSingleImageReady(copiedPath)
                }.onFailure {
                    importState.value = ImportState(isImporting = false, importError = true)
                }
            } else {
                val result = withContext(Dispatchers.IO) {
                    val docId = UUID.randomUUID().toString()
                    val now = System.currentTimeMillis()
                    val docName = defaultImportDocumentName(now)
                    runCatching {
                        val importedPages = mutableListOf<PageEntity>()
                        uris.forEach { uri ->
                            val pageId = UUID.randomUUID().toString()
                            val originalFile = ScanStorage.originalPageFile(appContext, docId, pageId)
                            val processedFile = ScanStorage.processedPageFile(appContext, docId, pageId)
                            val savedPage = runCatching {
                                ScanStorage.copyUriToFile(appContext, uri, originalFile)
                                val bitmap = ImageProcessor.decodeSampledBitmap(
                                    path = originalFile.absolutePath,
                                    maxDimension = 2200
                                ) ?: error("Unable to decode image.")
                                try {
                                    ImageProcessor.saveJpeg(bitmap, processedFile, quality = 90)
                                } finally {
                                    bitmap.recycle()
                                }
                                PageEntity(
                                    id = pageId,
                                    documentId = docId,
                                    position = importedPages.size,
                                    originalPath = originalFile.absolutePath,
                                    processedPath = processedFile.absolutePath,
                                    cropPoints = CropPoints.fullFrame().toJson(),
                                    rotationDeg = 0,
                                    filterName = ScanFilter.ORIGINAL.storageKey,
                                    createdAt = now
                                )
                            }.onFailure {
                                ScanStorage.deleteFileQuietly(originalFile.absolutePath)
                                ScanStorage.deleteFileQuietly(processedFile.absolutePath)
                            }.getOrNull()

                            if (savedPage != null) {
                                importedPages.add(savedPage)
                            }
                        }

                        check(importedPages.isNotEmpty()) {
                            "No readable images could be imported."
                        }

                        val document = DocumentEntity(
                            id = docId,
                            name = docName,
                            pinned = false,
                            createdAt = now,
                            updatedAt = now
                        )
                        documentDao.insertDocumentWithPages(document, importedPages)
                        docId to docName
                    }.onFailure {
                        ScanStorage.deleteDocumentFiles(appContext, docId)
                    }
                }

                result.onSuccess { (docId, docName) ->
                    importState.value = ImportState(isImporting = false, importError = false)
                    onDocumentReady(docId, docName)
                }.onFailure {
                    importState.value = ImportState(isImporting = false, importError = true)
                }
            }
        }
    }

    private fun defaultImportDocumentName(timestampMillis: Long): String {
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault())
        val formatted = Instant.ofEpochMilli(timestampMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDateTime()
            .format(formatter)
        return "Import $formatted"
    }

    companion object {
        fun factory(documentDao: DocumentDao): ViewModelProvider.Factory =
            object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    if (modelClass.isAssignableFrom(HomeViewModel::class.java)) {
                        return HomeViewModel(documentDao) as T
                    }
                    throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
                }
            }
    }
}
