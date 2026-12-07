package com.mjolnir.tijori.ui.entries.person

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.domain.model.EntryFilter
import com.mjolnir.tijori.domain.repository.CategoryRepository
import com.mjolnir.tijori.domain.repository.EntryRepository
import com.mjolnir.tijori.domain.repository.PersonRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

/** Person screen state. [loaded] is false until the first emission; a null [name] means the person is unknown. */
@Immutable
data class PersonUiState(
    val loaded: Boolean = false,
    val name: String? = null,
    val groups: List<PersonCategoryGroup> = emptyList(),
)

@HiltViewModel(assistedFactory = PersonViewModel.Factory::class)
class PersonViewModel @AssistedInject constructor(
    @Assisted private val personId: String,
    entries: EntryRepository,
    categoryRepository: CategoryRepository,
    personRepository: PersonRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(personId: String): PersonViewModel
    }

    val uiState: StateFlow<PersonUiState> = combine(
        categoryRepository.observeAll(),
        personRepository.observeAll(),
        entries.observeSummaries(EntryFilter(ownerId = personId), LocalDate.now()),
        entries.observeSummaries(EntryFilter(ownerId = personId, archivedOnly = true), LocalDate.now()),
    ) { categories, people, active, archived ->
        PersonUiState(
            loaded = true,
            name = people.firstOrNull { it.id == personId }?.name,
            groups = personCategoryGroups(active + archived, personId, categories, LocalDate.now()),
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PersonUiState())
}
