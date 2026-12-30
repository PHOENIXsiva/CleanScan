package com.phoenixsiva.cleanscan.ui.crop

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.phoenixsiva.cleanscan.data.local.CleanScanDatabase
import com.phoenixsiva.cleanscan.data.local.entity.DocumentEntity
import com.phoenixsiva.cleanscan.data.local.entity.PageEntity
import com.phoenixsiva.cleanscan.data.storage.CropPoints
import com.phoenixsiva.cleanscan.data.storage.ImageProcessor
import com.phoenixsiva.cleanscan.data.storage.NormalizedPoint
import com.phoenixsiva.cleanscan.data.storage.ScanFilter
import com.phoenixsiva.cleanscan.data.storage.ScanStorage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID

data class CropEnhanceUiState(
    val previewBitmap: Bitmap? = null,
    val cropPoints: CropPoints = CropPoints.fullFrame(),
    val selectedFilter: ScanFilter = ScanFilter.ORIGINAL,
    val rotationDeg: Int = 0,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val loadError: Boolean = false,
    val saveError: Boolean = false
)

class CropEnhanceViewModel(
    private val database: CleanScanDatabase,
    private val tempImagePath: String,
    private val targetDocumentId: String?
) : ViewModel() {

    private val _uiState = MutableStateFlow(CropEnhanceUiState())
    val uiState: StateFlow<CropEnhanceUiState> = _uiState.asStateFlow()

    private var basePreviewBitmap: Bitmap? = null

    init {
        loadPreview()
    }

    private fun loadPreview() {
        viewModelScope.launch {
            val loaded = withContext(Dispatchers.IO) {
                ImageProcessor.decodeSampledBitmap(tempImagePath, maxDimension = 1600)
            }
            if (loaded == null) {
                _uiState.update { it.copy(isLoading = false, loadError = true) }
            } else {
                basePreviewBitmap = loaded
                _uiState.update {
                    it.copy(
                        previewBitmap = loaded,
                        isLoading = false,
                        loadError = false
                    )
                }
            }
        }
    }

    fun updateCorner(index: Int, point: NormalizedPoint) {
        _uiState.update { state ->
            state.copy(cropPoints = state.cropPoints.withCorner(index, point))
        }
    }

    fun resetCrop() {
        _uiState.update { it.copy(cropPoints = CropPoints.fullFrame()) }
    }

    fun selectFilter(filter: ScanFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun rotate90() {
        val base = basePreviewBitmap ?: return
        val nextRotation = (_uiState.value.rotationDeg + 90) % 360
        viewModelScope.launch {
            val rotatedPreview = withContext(Dispatchers.Default) {
                ImageProcessor.rotateBitmap(base, nextRotation)
            }
            _uiState.update { state ->
                val old = state.cropPoints
                val rotatedCorners = CropPoints(
                    topLeft = NormalizedPoint(1f - old.bottomLeft.y, old.bottomLeft.x),
                    topRight = NormalizedPoint(1f - old.topLeft.y, old.topLeft.x),
                    bottomRight = NormalizedPoint(1f - old.topRight.y, old.topRight.x),
                    bottomLeft = NormalizedPoint(1f - old.bottomRight.y, old.bottomRight.x)
                )
                state.copy(
                    previewBitmap = rotatedPreview,
                    rotationDeg = nextRotation,
                    cropPoints = rotatedCorners
                )
            }
        }
    }

    fun clearSaveError() {
        _uiState.update { it.copy(saveError = false) }
    }

    fun discardTempFile() {
        ScanStorage.deleteFileQuietly(tempImagePath)
    }

    fun save(context: Context, onSaved: (documentId: String) -> Unit) {
        val snapshot = _uiState.value
        if (snapshot.isSaving || snapshot.isLoading || snapshot.loadError) return

        val appContext = context.applicationContext
        _uiState.update { it.copy(isSaving = true, saveError = false) }

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val tempFile = File(tempImagePath)
                    check(tempFile.exists()) { "Captured file is missing." }

                    val now = System.currentTimeMillis()
                    val docId = targetDocumentId ?: UUID.randomUUID().toString()
                    val pageId = UUID.randomUUID().toString()

                    val originalFile = ScanStorage.originalPageFile(appContext, docId, pageId)
                    val processedFile = ScanStorage.processedPageFile(appContext, docId, pageId)

                    tempFile.copyTo(originalFile, overwrite = true)

                    val workingSource = ImageProcessor.decodeSampledBitmap(
                        path = originalFile.absolutePath,
                        maxDimension = 2200
                    ) ?: error("Unable to decode captured image.")

                    val rotated = ImageProcessor.rotateBitmap(workingSource, snapshot.rotationDeg)
                    if (rotated !== workingSource) workingSource.recycle()

                    val processed = ImageProcessor.applyCropAndFilter(
                        source = rotated,
                        cropPoints = snapshot.cropPoints,
                        filter = snapshot.selectedFilter,
                        maxOutputDimension = 2200
                    )
                    rotated.recycle()

                    try {
                        ImageProcessor.saveJpeg(processed, processedFile, quality = 90)
                    } finally {
                        processed.recycle()
                    }

                    val docDao = database.documentDao()
                    val pageDao = database.pageDao()

                    val existingDoc = docDao.getById(docId)
                    val createdNewDoc = existingDoc == null
                    if (existingDoc == null) {
                        docDao.upsert(
                            DocumentEntity(
                                id = docId,
                                name = defaultDocumentName(now),
                                pinned = false,
                                createdAt = now,
                                updatedAt = now
                            )
                        )
                    } else {
                        docDao.update(existingDoc.copy(updatedAt = now))
                    }

                    try {
                        val nextPosition = (pageDao.getForDocument(docId).maxOfOrNull { it.position } ?: -1) + 1
                        pageDao.upsert(
                            PageEntity(
                                id = pageId,
                                documentId = docId,
                                position = nextPosition,
                                originalPath = originalFile.absolutePath,
                                processedPath = processedFile.absolutePath,
                                cropPoints = snapshot.cropPoints.toJson(),
                                rotationDeg = snapshot.rotationDeg,
                                filterName = snapshot.selectedFilter.storageKey,
                                createdAt = now
                            )
                        )
                    } catch (e: Exception) {
                        if (createdNewDoc) {
                            docDao.deleteById(docId)
                            ScanStorage.deleteDocumentFiles(appContext, docId)
                        } else {
                            ScanStorage.deleteFileQuietly(originalFile.absolutePath)
                            ScanStorage.deleteFileQuietly(processedFile.absolutePath)
                        }
                        throw e
                    }

                    ScanStorage.deleteFileQuietly(tempImagePath)
                    docId
                }
            }

            result.onSuccess { savedDocumentId ->
                _uiState.update { it.copy(isSaving = false) }
                onSaved(savedDocumentId)
            }.onFailure {
                _uiState.update { it.copy(isSaving = false, saveError = true) }
            }
        }
    }

    override fun onCleared() {
        basePreviewBitmap = null
        super.onCleared()
    }

    private fun defaultDocumentName(timestampMillis: Long): String {
        val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.getDefault())
        val formatted = Instant.ofEpochMilli(timestampMillis)
            .atZone(ZoneId.systemDefault())
            .toLocalDateTime()
            .format(formatter)
        return "Scan $formatted"
    }

    companion object {
        fun factory(
            database: CleanScanDatabase,
            tempImagePath: String,
            targetDocumentId: String?
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                if (modelClass.isAssignableFrom(CropEnhanceViewModel::class.java)) {
                    return CropEnhanceViewModel(database, tempImagePath, targetDocumentId) as T
                }
                throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
            }
        }
    }
}
