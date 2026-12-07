package com.mjolnir.tijori.ui.organize

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.domain.model.Person
import com.mjolnir.tijori.domain.repository.EntryRepository
import com.mjolnir.tijori.domain.repository.PersonRepository
import com.mjolnir.tijori.domain.rules.NameCheck
import com.mjolnir.tijori.domain.rules.NameRules
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Name check for a person; [ignoring] is the person's own current name when renaming. */
fun validatePersonName(raw: String, people: Collection<Person>, ignoring: String? = null): NameCheck =
    NameRules.validate(raw, people.map { it.name }, ignoring)

/** "Me" can never be deleted. */
fun canDeletePerson(person: Person): Boolean = !person.isMe

@Immutable
data class PersonRow(val person: Person, val entryCount: Int)

@Immutable
data class PeopleUiState(
    val loaded: Boolean = false,
    val rows: List<PersonRow> = emptyList(),
)

@HiltViewModel
class PeopleViewModel @Inject constructor(
    private val people: PersonRepository,
    entries: EntryRepository,
) : ViewModel() {

    val uiState: StateFlow<PeopleUiState> = combine(
        people.observeAll(),
        entries.observeCounts { it.ownerId },
    ) { all, counts ->
        PeopleUiState(loaded = true, rows = all.map { PersonRow(it, counts[it.id] ?: 0) })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PeopleUiState())

    private val _flow = MutableStateFlow<DeleteFlow>(DeleteFlow.Idle)
    val deleteFlow: StateFlow<DeleteFlow> = _flow.asStateFlow()

    fun save(id: String?, name: String) {
        val trimmed = name.trim()
        viewModelScope.launch {
            runGuarded { if (id == null) people.create(trimmed) else people.update(id, trimmed) }
        }
    }

    fun requestDelete(row: PersonRow) {
        if (!canDeletePerson(row.person)) return
        _flow.value = DeleteFlows.start(DeleteSubject(row.person.id, row.person.name), row.entryCount)
    }

    fun confirmDelete() {
        val state = _flow.value as? DeleteFlow.Confirm ?: return
        viewModelScope.launch {
            runGuarded(onFailure = { _flow.value = DeleteFlows.cancel() }) {
                val result = people.delete(state.subject.id)
                _flow.value = DeleteFlows.onOutcome(state, result.toOutcome())
            }
        }
    }

    fun beginMove() {
        _flow.value = DeleteFlows.beginMove(_flow.value)
    }

    fun selectTarget(targetId: String) {
        _flow.value = DeleteFlows.selectTarget(_flow.value, targetId)
    }

    fun confirmMove() {
        val state = _flow.value as? DeleteFlow.PickTarget ?: return
        val target = state.targetId ?: return
        viewModelScope.launch {
            runGuarded(onFailure = { _flow.value = DeleteFlows.cancel() }) {
                people.reassignAllAndDelete(state.subject.id, target)
                _flow.value = DeleteFlows.onMoved(state)
            }
        }
    }

    fun cancelDelete() {
        _flow.value = DeleteFlows.cancel()
    }
}
