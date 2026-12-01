package com.mjolnir.tijori.ui.home

import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.data.thumbnail.ThumbnailLoader
import com.mjolnir.tijori.domain.model.DocCategory
import com.mjolnir.tijori.domain.model.Document
import com.mjolnir.tijori.domain.repository.DocRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class HomeUiState(
    val query: String = "",
    val category: DocCategory? = null,    // null = "All"
    val documents: List<Document>? = null, // null = still loading first result
) {
    val isFiltering get() = query.isNotBlank() || category != null
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class HomeViewModel @Inject constructor(
    repository: DocRepository,
    private val thumbnails: ThumbnailLoader,
) : ViewModel() {

    suspend fun thumbnail(doc: Document): Bitmap? = thumbnails.load(doc)


    private val query = MutableStateFlow("")
    private val category = MutableStateFlow<DocCategory?>(null)

    // Text updates the field instantly, but the DB is only queried after 300 ms of no typing.
    // flatMapLatest cancels the previous query when a new one starts.
    private val results = combine(query.debounce(300), category) { q, c -> q to c }
        .flatMapLatest { (q, c) -> repository.observeDocuments(q, c) }

    val uiState: StateFlow<HomeUiState> =
        combine(query, category, results) { q, c, docs -> HomeUiState(q, c, docs) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    fun onQueryChange(value: String) { query.value = value }
    fun onCategoryChange(value: DocCategory?) { category.value = value }
}
