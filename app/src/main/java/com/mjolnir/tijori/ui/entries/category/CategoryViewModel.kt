package com.mjolnir.tijori.ui.entries.category

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.domain.model.EntryFilter
import com.mjolnir.tijori.domain.model.Person
import com.mjolnir.tijori.domain.repository.CategoryRepository
import com.mjolnir.tijori.domain.repository.EntryRepository
import com.mjolnir.tijori.domain.repository.PersonRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

/** Category screen state. [loaded] is false until the first emission; a null [name] means the category is unknown. */
@Immutable
data class CategoryUiState(
    val loaded: Boolean = false,
    val name: String? = null,
    val iconKey: String? = null,
    val owners: List<OwnerGroup> = emptyList(),
    val people: List<Person> = emptyList(),
)

@HiltViewModel(assistedFactory = CategoryViewModel.Factory::class)
class CategoryViewModel @AssistedInject constructor(
    @Assisted private val categoryId: String,
    entries: EntryRepository,
    categoryRepository: CategoryRepository,
    private val personRepository: PersonRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(categoryId: String): CategoryViewModel
    }

    val uiState: StateFlow<CategoryUiState> = combine(
        categoryRepository.observeAll(),
        personRepository.observeAll(),
        entries.observeSummaries(EntryFilter(categoryId = categoryId), LocalDate.now()),
        entries.observeSummaries(EntryFilter(categoryId = categoryId, archivedOnly = true), LocalDate.now()),
    ) { categories, people, active, archived ->
        val summaries = active + archived
        val category = categories.firstOrNull { it.id == categoryId }
        CategoryUiState(
            loaded = true,
            name = category?.name,
            iconKey = category?.iconKey,
            owners = ownerGroups(summaries, categoryId, people, LocalDate.now()),
            people = people,
        )
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoryUiState())

    /** Creates a person and returns its id, or null when it could not be created. */
    suspend fun createPerson(name: String): String? = try {
        // A person with that name already exists: use them instead of failing.
        uiState.value.people.firstOrNull { it.name.trim().equals(name.trim(), ignoreCase = true) }?.id
            ?: personRepository.create(name.trim())?.id
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}
