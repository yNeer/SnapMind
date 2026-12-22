package com.snapmind.app.ui.gallery

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.snapmind.app.data.local.ScreenshotEntity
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

data class GalleryUiState(
    val query: String = "",
    val selectedCategory: CategoryChip = CategoryChip.ALL,
    val screenshots: List<ScreenshotEntity> = emptyList()
)

import com.snapmind.app.data.local.StorageFolderPreferences

@HiltViewModel
class GalleryViewModel @Inject constructor(
    private val repository: ScreenshotRepository,
    val folderPrefs: StorageFolderPreferences
) : ViewModel() {

    private val queryFlow = MutableStateFlow("")
    private val categoryFlow = MutableStateFlow(CategoryChip.ALL)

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
        resultsFlow
    ) { q, cat, list ->
        GalleryUiState(
            query = q,
            selectedCategory = cat,
            screenshots = list
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = GalleryUiState()
    )

    fun observeDetail(id: Long) = repository.observeById(id)

    fun scanSelectedFolders() {
        viewModelScope.launch {
            repository.scanConfiguredFolders()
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
