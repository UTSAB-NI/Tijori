package com.mjolnir.tijori.ui.entries.home

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.domain.model.EntryFilter
import com.mjolnir.tijori.domain.repository.CategoryRepository
import com.mjolnir.tijori.domain.repository.EntryRepository
import com.mjolnir.tijori.ui.entries.shared.EntryRowUi
import com.mjolnir.tijori.ui.entries.shared.toRowUi
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate
import javax.inject.Inject

/**
 * Home state. [tiles] is null until the first emission. [searchResults] is null while no search result is
 * available for the current (debounced) query, and also when the query is blank.
 */
@Immutable
data class EntriesHomeUiState(
    val query: String = "",
    val tiles: List<CategoryTile>? = null,
    val pinned: List<EntryRowUi> = emptyList(),
    val expiringSoon: List<EntryRowUi> = emptyList(),
    val searchResults: List<EntryRowUi>? = null,
) {
    /** A search is active while the text has anything but blanks. */
    val isSearching: Boolean get() = query.isNotBlank()

    /** No non-archived entry exists at all. */
    val isVaultEmpty: Boolean get() = tiles != null && tiles.all { it.count == 0 }
}

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
@HiltViewModel
class EntriesHomeViewModel @Inject constructor(
    private val repository: EntryRepository,
    categoryRepository: CategoryRepository,
) : ViewModel() {

    private val query = MutableStateFlow("")

    // Text updates the field instantly, but the DB is only queried after 300 ms of no typing.
    // flatMapLatest cancels the previous query when a new one starts.
    val uiState: StateFlow<EntriesHomeUiState> = run {
        val tiles: Flow<List<CategoryTile>> = combine(
            categoryRepository.observeAll(),
            repository.observeSummaries(EntryFilter(), LocalDate.now()),
        ) { categories, entries -> categoryTiles(categories, entries, LocalDate.now()) }
            .flowOn(Dispatchers.Default)
        val searchResults: Flow<List<EntryRowUi>?> = query
            .map { it.trim() }
            .debounce(QUERY_DEBOUNCE_MS)
            .distinctUntilChanged()
            .flatMapLatest { q ->
                if (q.isEmpty()) {
                    flowOf(null)
                } else {
                    repository.observeSummaries(EntryFilter(query = q), LocalDate.now())
                        .map { list -> searchRows(list, LocalDate.now()) }
                }
            }
            .flowOn(Dispatchers.Default)
        val pinned = repository.observePinned()
            .map { list -> list.map { it.toRowUi(LocalDate.now()) } }
            .flowOn(Dispatchers.Default)
        val expiring = repository.observeExpiringSoon(LocalDate.now())
            .map { list -> list.map { it.toRowUi(LocalDate.now()) } }
            .flowOn(Dispatchers.Default)
        combine(query, tiles, pinned, expiring, searchResults) { q, t, pin, exp, results ->
            EntriesHomeUiState(query = q, tiles = t, pinned = pin, expiringSoon = exp, searchResults = results)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EntriesHomeUiState())
    }

    fun onQueryChange(value: String) = query.update { value }

    private companion object {
        const val QUERY_DEBOUNCE_MS = 300L
    }
}
