package com.phoenixsiva.cleanscan.ui.export

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.phoenixsiva.cleanscan.data.local.CleanScanDatabase
import com.phoenixsiva.cleanscan.data.local.entity.PageEntity
import com.phoenixsiva.cleanscan.data.storage.PdfExporter
import com.phoenixsiva.cleanscan.data.storage.PdfPageSize
import com.phoenixsiva.cleanscan.data.storage.PdfQuality
import com.phoenixsiva.cleanscan.data.storage.ScanStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class ExportMessage {
    SAVED_TO_DEVICE,
    EXPORT_ERROR,
    REORDER_ERROR,
    NO_PAGES,
    NO_SHARE_APP
}

data class DocumentExportUiState(
    val documentId: String = "",
    val documentName: String = "",
    val pages: List<PageEntity> = emptyList(),
    val selectedPageSize: PdfPageSize = PdfPageSize.A4,
    val selectedQuality: PdfQuality = PdfQuality.STANDARD,
    val isLoading: Boolean = true,
    val isExporting: Boolean = false,
    val isReordering: Boolean = false,
    val message: ExportMessage? = null,
)

private data class ExportPrefs(
    val documentName: String = "",
    val pageSize: PdfPageSize = PdfPageSize.A4,
    val quality: PdfQuality = PdfQuality.STANDARD,
    val isExporting: Boolean = false,
    val isReordering: Boolean = false,
    val message: ExportMessage? = null,
)

class DocumentExportViewModel(
    database: CleanScanDatabase,
    private val documentId: String
) : ViewModel() {

    private val documentDao = database.documentDao()
    private val pageDao = database.pageDao()
    private val prefs = MutableStateFlow(ExportPrefs())

    val uiState: StateFlow<DocumentExportUiState> = combine(
        pageDao.observeForDocument(documentId),
        prefs
    ) { pages, (docName, pageSize, quality, isExporting, isReordering, message) ->
        DocumentExportUiState(
            documentId = documentId,
            documentName = docName,
            pages = pages,
            selectedPageSize = pageSize,
            selectedQuality = quality,
            isLoading = false,
            isExporting = isExporting,
            isReordering = isReordering,
            message = message
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = DocumentExportUiState(documentId = documentId)
    )

    init {
        viewModelScope.launch {
            documentDao.getById(documentId)?.let { doc ->
                prefs.value = prefs.value.copy(documentName = doc.name)
            }
        }
    }

    fun selectPageSize(pageSize: PdfPageSize) {
        prefs.value = prefs.value.copy(pageSize = pageSize)
    }

    fun selectQuality(quality: PdfQuality) {
        prefs.value = prefs.value.copy(quality = quality)
    }

    fun clearMessage() {
        prefs.value = prefs.value.copy(message = null)
    }

    fun reportNoShareApp() {
        prefs.value = prefs.value.copy(message = ExportMessage.NO_SHARE_APP)
    }

    fun renameDocument(newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            documentDao.rename(
                id = documentId,
                name = trimmed,
                updatedAt = System.currentTimeMillis()
            )
            prefs.value = prefs.value.copy(documentName = trimmed)
        }
    }

    fun movePage(fromIndex: Int, direction: Int) {
        val state = uiState.value
        if (state.isExporting || state.isReordering) return

        val toIndex = fromIndex + direction
        if (fromIndex !in state.pages.indices || toIndex !in state.pages.indices) return

        val reordered = state.pages.toMutableList().apply {
            val moved = removeAt(fromIndex)
            add(toIndex, moved)
        }
        val orderedIds = reordered.map { it.id }

        prefs.value = prefs.value.copy(isReordering = true, message = null)
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    pageDao.replaceOrder(
                        documentId = documentId,
                        orderedPageIds = orderedIds,
                        updatedAt = System.currentTimeMillis()
                    )
                }
            }
            prefs.value = if (result.isSuccess) {
                prefs.value.copy(isReordering = false)
            } else {
                prefs.value.copy(
                    isReordering = false,
                    message = ExportMessage.REORDER_ERROR
                )
            }
        }
    }

    fun deletePage(
        context: Context,
        page: PageEntity,
        onDocumentDeleted: () -> Unit
    ) {
        val appContext = context.applicationContext
        viewModelScope.launch {
            val removedEntireDoc = withContext(Dispatchers.IO) {
                val currentPages = pageDao.getForDocument(documentId)
                pageDao.deleteById(page.id)
                ScanStorage.deleteFileQuietly(page.originalPath)
                ScanStorage.deleteFileQuietly(page.processedPath)

                val remaining = currentPages.filterNot { it.id == page.id }
                if (remaining.isEmpty()) {
                    documentDao.deleteById(documentId)
                    ScanStorage.deleteDocumentFiles(appContext, documentId)
                    true
                } else {
                    pageDao.replaceOrder(
                        documentId = documentId,
                        orderedPageIds = remaining.map { it.id },
                        updatedAt = System.currentTimeMillis()
                    )
                    false
                }
            }
            if (removedEntireDoc) {
                onDocumentDeleted()
            }
        }
    }

    fun exportAndSharePdf(
        context: Context,
        onShareIntentReady: (Intent) -> Unit
    ) {
        val state = uiState.value
        if (state.isExporting || state.isReordering) return
        if (state.pages.isEmpty()) {
            prefs.value = prefs.value.copy(message = ExportMessage.NO_PAGES)
            return
        }

        val appContext = context.applicationContext
        val docName = state.documentName.ifBlank { "CleanScan_Document" }
        prefs.value = prefs.value.copy(isExporting = true, message = null)

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val orderedPages = pageDao.getForDocument(documentId)
                    check(orderedPages.isNotEmpty()) { "No pages available to export." }
                    val pdfFile = PdfExporter.exportToCache(
                        context = appContext,
                        documentName = docName,
                        pages = orderedPages,
                        pageSize = state.selectedPageSize,
                        quality = state.selectedQuality
                    )
                    PdfExporter.createShareIntent(
                        context = appContext,
                        pdfFile = pdfFile,
                        documentName = docName
                    )
                }
            }

            result.onSuccess { intent ->
                prefs.value = prefs.value.copy(isExporting = false)
                onShareIntentReady(intent)
            }.onFailure {
                prefs.value = prefs.value.copy(
                    isExporting = false,
                    message = ExportMessage.EXPORT_ERROR
                )
            }
        }
    }

    fun savePdfToUri(
        context: Context,
        targetUri: Uri
    ) {
        val state = uiState.value
        if (state.isExporting || state.isReordering) return
        if (state.pages.isEmpty()) {
            prefs.value = prefs.value.copy(message = ExportMessage.NO_PAGES)
            return
        }

        val appContext = context.applicationContext
        prefs.value = prefs.value.copy(isExporting = true, message = null)

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val orderedPages = pageDao.getForDocument(documentId)
                    check(orderedPages.isNotEmpty()) { "No pages available to export." }
                    val stream = appContext.contentResolver.openOutputStream(targetUri, "wt")
                        ?: appContext.contentResolver.openOutputStream(targetUri)
                        ?: error("Unable to open output stream for selected URI.")
                    stream.use { output ->
                        PdfExporter.writePdf(
                            pages = orderedPages,
                            pageSize = state.selectedPageSize,
                            quality = state.selectedQuality,
                            outputStream = output
                        )
                    }
                }
            }

            result.onSuccess {
                prefs.value = prefs.value.copy(
                    isExporting = false,
                    message = ExportMessage.SAVED_TO_DEVICE
                )
            }.onFailure {
                prefs.value = prefs.value.copy(
                    isExporting = false,
                    message = ExportMessage.EXPORT_ERROR
                )
            }
        }
    }

    companion object {
        fun factory(
            database: CleanScanDatabase,
            documentId: String
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(DocumentExportViewModel::class.java)) {
                    return DocumentExportViewModel(database, documentId) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }
    }
}
