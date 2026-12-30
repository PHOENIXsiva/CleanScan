package com.phoenixsiva.cleanscan.ui.home

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.phoenixsiva.cleanscan.data.local.dao.DocumentDao
import com.phoenixsiva.cleanscan.data.local.dao.DocumentSummary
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
    val isLoading: Boolean = true
)

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(
    private val documentDao: DocumentDao
) : ViewModel() {

    private val sortOrder = MutableStateFlow(SortOrder.NEWEST_FIRST)
    private val viewMode = MutableStateFlow(LibraryViewMode.LIST)

    private val documentsFlow = sortOrder.flatMapLatest { order ->
        when (order) {
            SortOrder.NEWEST_FIRST -> documentDao.observeSummariesNewestFirst()
            SortOrder.OLDEST_FIRST -> documentDao.observeSummariesOldestFirst()
        }
    }

    val uiState: StateFlow<HomeUiState> = combine(
        documentsFlow,
        sortOrder,
        viewMode
    ) { docs, currentSort, currentViewMode ->
        HomeUiState(
            documents = docs,
            sortOrder = currentSort,
            viewMode = currentViewMode,
            isLoading = false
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
