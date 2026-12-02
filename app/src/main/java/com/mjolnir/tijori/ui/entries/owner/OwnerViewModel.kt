package com.mjolnir.tijori.ui.entries.owner

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import com.mjolnir.tijori.data.vault.thumbnail.EntryThumbnailLoader
import com.mjolnir.tijori.ui.entries.shared.EntryRowUi
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.domain.model.EntryFilter
import com.mjolnir.tijori.domain.repository.CategoryRepository
import com.mjolnir.tijori.domain.repository.EntryRepository
import com.mjolnir.tijori.domain.repository.FolderRepository
import com.mjolnir.tijori.domain.repository.PersonRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate

/** Which category and owner an owner screen shows. */
data class OwnerTarget(val categoryId: String, val ownerId: String, val folderKey: String? = null)

/**
 * Owner screen state. [archived] is the mode the [listing] was loaded for, so the chip never runs ahead of the
 * list. [loaded] is false until the first emission.
 */
@Immutable
data class OwnerUiState(
    val loaded: Boolean = false,
    val ownerName: String? = null,
    val categoryName: String? = null,
    /** Name of the folder this screen is scoped to, or null when it is not folder-scoped. */
    val folderName: String? = null,
    val folderIconKey: String = "",
    val folderColorKey: String = "",
    val archived: Boolean = false,
    val listing: OwnerListing = OwnerListing(emptyList(), null, emptyList()),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel(assistedFactory = OwnerViewModel.Factory::class)
class OwnerViewModel @AssistedInject constructor(
    @Assisted private val target: OwnerTarget,
    entries: EntryRepository,
    categoryRepository: CategoryRepository,
    personRepository: PersonRepository,
    folderRepository: FolderRepository,
    private val thumbnails: EntryThumbnailLoader,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(target: OwnerTarget): OwnerViewModel
    }

    // Folder and archived selections are screen-local.
    private val folderId = MutableStateFlow<String?>(null)
    private val archivedOnly = MutableStateFlow(false)

    private val list = archivedOnly
        .flatMapLatest { archived ->
            entries.observeSummaries(
                EntryFilter(ownerId = target.ownerId, categoryId = target.categoryId, archivedOnly = archived),
                LocalDate.now(),
            ).map { archived to it }
        }

    val uiState: StateFlow<OwnerUiState> = combine(
        list,
        folderId,
        categoryRepository.observeAll(),
        personRepository.observeAll(),
        folderRepository.observeAll(),
    ) { (archived, summaries), folder, categories, people, folders ->
        OwnerUiState(
            loaded = true,
            ownerName = people.firstOrNull { it.id == target.ownerId }?.name,
            categoryName = categories.firstOrNull { it.id == target.categoryId }?.name,
            archived = archived,
            folderName = target.folderKey?.let { key ->
                if (key == NO_FOLDER_KEY) "No folder"
                else summaries.firstOrNull { it.entry.folderId == key }?.folderName ?: "Folder"
            },
            folderIconKey = folders.firstOrNull { it.id == target.folderKey }?.iconKey.orEmpty(),
            folderColorKey = folders.firstOrNull { it.id == target.folderKey }?.colorKey.orEmpty(),
            listing = ownerView(
                entries = summaries,
                selectedFolderId = folder,
                today = LocalDate.now(),
                folderKey = target.folderKey,
                archived = archived,
            ).let { v ->
                v.copy(
                    folderGroups = v.folderGroups.map { g ->
                        val f = folders.firstOrNull { it.id == g.key }
                        g.copy(iconKey = f?.iconKey.orEmpty(), colorKey = f?.colorKey.orEmpty())
                    },
                )
            },
        )
    }.distinctUntilChanged()
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OwnerUiState())

    /** Thumbnail of a row's first file, or null (no file, unreadable). Decoded off the main thread, cached. */
    suspend fun cover(row: EntryRowUi, size: Int): Bitmap? =
        row.coverMimeType?.let { thumbnails.loadCover(row.coverFileId, it, size) }

    fun onFolderChange(id: String?) = folderId.update { id }

    fun onArchivedChange(archived: Boolean) {
        folderId.update { null } // the folder set differs between the two modes
        archivedOnly.update { archived }
    }
}
