package com.snapmind.app.ui.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.snapmind.app.data.local.ScreenshotEntity
import com.snapmind.app.data.local.StorageFolderPreferences
import com.snapmind.app.data.repository.ScreenshotRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class CategoryChip(val label: String, val tagQuery: String?) {
    ALL("All", null),
    RECEIPTS("Receipts", "receipts"),
    CHATS("Chats", "chats"),
    NOTES("Notes", "notes"),
    SOCIAL("Social", "social"),
    CODE("Code", "code")
}

data class ScanProgress(
    val isScanning: Boolean = false,
    val processed: Int = 0,
    val total: Int = 0
)

data class GalleryUiState(
    val query: String = "",
    val selectedCategory: CategoryChip = CategoryChip.ALL,
    val screenshots: List<ScreenshotEntity> = emptyList(),
    val scanProgress: ScanProgress = ScanProgress()
)

@HiltViewModel
class GalleryViewModel @Inject constructor(
    private val repository: ScreenshotRepository,
    val folderPrefs: StorageFolderPreferences
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val categoryFlow = MutableStateFlow(CategoryChip.ALL)
    private val scanProgressFlow = MutableStateFlow(ScanProgress())

    @OptIn(ExperimentalCoroutinesApi::class)
    private val resultsFlow = combine(queryFlow, categoryFlow) { q, cat -> q to cat }
        .flatMapLatest { (q, cat) ->
            when {
                q.isNotBlank() -> repository.search(q)
                cat.tagQuery != null -> repository.filterByTag(cat.tagQuery)
                else -> repository.observeAll()
            }
        }

    val uiState: StateFlow<GalleryUiState> = combine(
        queryFlow,
        categoryFlow,
        resultsFlow,
        scanProgressFlow
    ) { q, cat, list, scan ->
        GalleryUiState(
            query = q,
            selectedCategory = cat,
            screenshots = list,
            scanProgress = scan
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = GalleryUiState()
    )

    fun observeDetail(id: Long) = repository.observeById(id)

    fun scanSelectedFolders() {
        if (scanProgressFlow.value.isScanning) return
        viewModelScope.launch {
            scanProgressFlow.value = ScanProgress(isScanning = true, processed = 0, total = 0)
            try {
                repository.scanConfiguredFolders { processed, total ->
                    scanProgressFlow.value = ScanProgress(
                        isScanning = true,
                        processed = processed,
                        total = total
                    )
                }
            } finally {
                // Automatically hide loading bar when reading completes
                scanProgressFlow.value = ScanProgress(isScanning = false, processed = 0, total = 0)
            }
        }
    }

    fun onQueryChange(newQuery: String) {
        queryFlow.value = newQuery
    }

    fun onCategorySelect(category: CategoryChip) {
        categoryFlow.value = category
    }

    fun updateDescription(id: Long, title: String, description: String, tagsCsv: String) {
        viewModelScope.launch {
            repository.updateDescription(id, title, description, tagsCsv)
        }
    }

    fun regenerateAi(id: Long) {
        repository.enqueueAnalysisWorker(id)
    }

    fun deleteScreenshot(id: Long) {
        viewModelScope.launch {
            repository.deleteScreenshot(id)
        }
    }
}
