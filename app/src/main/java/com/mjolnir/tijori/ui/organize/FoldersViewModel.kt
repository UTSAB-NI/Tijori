package com.mjolnir.tijori.ui.organize

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.domain.model.Folder
import com.mjolnir.tijori.domain.repository.EntryRepository
import com.mjolnir.tijori.domain.repository.FolderRepository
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

/** Name check for a folder; [ignoring] is the folder's own current name when renaming. */
fun validateFolderName(raw: String, folders: Collection<Folder>, ignoring: String? = null): NameCheck =
    NameRules.validate(raw, folders.map { it.name }, ignoring)

@Immutable
data class FolderRow(val folder: Folder, val entryCount: Int)

@Immutable
data class FoldersUiState(
    val loaded: Boolean = false,
    val rows: List<FolderRow> = emptyList(),
)

@HiltViewModel
class FoldersViewModel @Inject constructor(
    private val folders: FolderRepository,
    entries: EntryRepository,
) : ViewModel() {

    val uiState: StateFlow<FoldersUiState> = combine(
        folders.observeAll(),
        entries.observeCounts { it.folderId },
    ) { all, counts ->
        FoldersUiState(loaded = true, rows = all.map { FolderRow(it, counts[it.id] ?: 0) })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FoldersUiState())

    /** Folders only ever use Idle and Confirm: deleting never deletes entries, so nothing blocks. */
    private val _pending = MutableStateFlow<DeleteFlow>(DeleteFlow.Idle)
    val pendingDelete: StateFlow<DeleteFlow> = _pending.asStateFlow()

    fun save(id: String?, name: String, namePrefix: String, reminderDay: Int?, iconKey: String, colorKey: String) {
        val trimmed = name.trim()
        viewModelScope.launch {
            runGuarded {
                if (id == null) {
                    folders.create(trimmed, namePrefix, reminderDay, iconKey, colorKey)
                } else {
                    folders.update(id, trimmed, namePrefix, reminderDay, iconKey, colorKey)
                }
            }
        }
    }

    fun requestDelete(row: FolderRow) {
        _pending.value = DeleteFlow.Confirm(DeleteSubject(row.folder.id, row.folder.name))
    }

    fun confirmDelete() {
        val state = _pending.value as? DeleteFlow.Confirm ?: return
        _pending.value = DeleteFlows.cancel()
        viewModelScope.launch { runGuarded { folders.delete(state.subject.id) } }
    }

    fun cancelDelete() {
        _pending.value = DeleteFlows.cancel()
    }
}
