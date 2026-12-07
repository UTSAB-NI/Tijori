package com.mjolnir.tijori.ui.organize

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.DeleteCategoryResult
import com.mjolnir.tijori.domain.model.DeletePersonResult
import com.mjolnir.tijori.domain.model.Entry
import com.mjolnir.tijori.domain.model.EntryFilter
import com.mjolnir.tijori.domain.repository.CategoryRepository
import com.mjolnir.tijori.domain.repository.EntryRepository
import com.mjolnir.tijori.domain.rules.CategoryRules
import com.mjolnir.tijori.domain.rules.NameCheck
import com.mjolnir.tijori.domain.rules.NameRules
import com.mjolnir.tijori.ui.entries.shared.CategoryColorKeys
import com.mjolnir.tijori.ui.entries.shared.CategoryIconKeys
import com.mjolnir.tijori.ui.entries.shared.DEFAULT_CATEGORY_COLOR_KEY
import com.mjolnir.tijori.ui.entries.shared.DEFAULT_CATEGORY_ICON_KEY
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

// ---------------------------------------------------------------------------------------------
// Pure logic shared by the three organize screens (unit-tested in OrganizeLogicTest).
// ---------------------------------------------------------------------------------------------

/** User-facing message for a failed name check; null when the name is valid. */
fun nameErrorMessage(check: NameCheck): String? = when (check) {
    is NameCheck.Valid -> null
    NameCheck.Empty -> "Enter a name"
    NameCheck.TooLong -> "Use at most ${NameRules.MAX_LENGTH} characters"
    NameCheck.Duplicate -> "That name is already in use"
}

/** The thing a delete flow is about. */
@Immutable
data class DeleteSubject(val id: String, val name: String)

/** What the repository said when asked to delete. */
sealed interface DeleteOutcome {
    data object Deleted : DeleteOutcome
    data class HasEntries(val count: Int) : DeleteOutcome
    data object Protected : DeleteOutcome
}

fun DeleteCategoryResult.toOutcome(): DeleteOutcome = when (this) {
    DeleteCategoryResult.Deleted -> DeleteOutcome.Deleted
    is DeleteCategoryResult.HasEntries -> DeleteOutcome.HasEntries(count)
    DeleteCategoryResult.Protected -> DeleteOutcome.Protected
}

fun DeletePersonResult.toOutcome(): DeleteOutcome = when (this) {
    DeletePersonResult.Deleted -> DeleteOutcome.Deleted
    is DeletePersonResult.HasEntries -> DeleteOutcome.HasEntries(count)
    DeletePersonResult.Protected -> DeleteOutcome.Protected
}

/** Delete flow: Idle -> Confirm -> Blocked(count) -> PickTarget -> Done. */
sealed interface DeleteFlow {
    data object Idle : DeleteFlow
    data class Confirm(val subject: DeleteSubject) : DeleteFlow
    data class Blocked(val subject: DeleteSubject, val count: Int) : DeleteFlow
    data class PickTarget(val subject: DeleteSubject, val count: Int, val targetId: String?) : DeleteFlow
    data object Done : DeleteFlow
}

/** Pure transitions of [DeleteFlow]; every function returns the next state. */
object DeleteFlows {
    /** Opens the flow: blocked straight away when [entryCount] is known to be non-zero. */
    fun start(subject: DeleteSubject, entryCount: Int): DeleteFlow =
        if (entryCount > 0) DeleteFlow.Blocked(subject, entryCount) else DeleteFlow.Confirm(subject)

    /** The repository's answer to a delete from [Confirm]. Other states ignore it. */
    fun onOutcome(state: DeleteFlow, outcome: DeleteOutcome): DeleteFlow {
        if (state !is DeleteFlow.Confirm) return state
        return when (outcome) {
            DeleteOutcome.Deleted -> DeleteFlow.Done
            is DeleteOutcome.HasEntries -> DeleteFlow.Blocked(state.subject, outcome.count)
            DeleteOutcome.Protected -> DeleteFlow.Idle
        }
    }

    /** "Move all to ..." from the blocked dialog. */
    fun beginMove(state: DeleteFlow): DeleteFlow =
        if (state is DeleteFlow.Blocked) DeleteFlow.PickTarget(state.subject, state.count, null) else state

    fun selectTarget(state: DeleteFlow, targetId: String): DeleteFlow =
        if (state is DeleteFlow.PickTarget && targetId != state.subject.id) state.copy(targetId = targetId) else state

    /** The move is only offered once a target is picked. */
    fun canConfirmMove(state: DeleteFlow): Boolean = state is DeleteFlow.PickTarget && state.targetId != null

    fun onMoved(state: DeleteFlow): DeleteFlow = if (canConfirmMove(state)) DeleteFlow.Done else state

    fun cancel(): DeleteFlow = DeleteFlow.Idle
}

/** Editable category fields. Icon and colour are always set: unknown or blank keys fall back to defaults. */
@Immutable
data class CategoryEditState(
    val name: String = "",
    val iconKey: String = DEFAULT_CATEGORY_ICON_KEY,
    val colorKey: String = DEFAULT_CATEGORY_COLOR_KEY,
    val keepsOne: Boolean = false,
    val groupByFolder: Boolean = false,
    val namePrefix: String = "",
) {
    fun withIcon(key: String): CategoryEditState =
        copy(iconKey = if (key in CategoryIconKeys) key else DEFAULT_CATEGORY_ICON_KEY)

    fun withColor(key: String): CategoryEditState =
        copy(colorKey = if (key in CategoryColorKeys) key else DEFAULT_CATEGORY_COLOR_KEY)

    /** [existing] are the other categories' names; [ignoring] is this category's own name when editing. */
    fun validate(existing: Collection<String>, ignoring: String? = null): NameCheck =
        NameRules.validate(name, existing, ignoring)

    companion object {
        fun of(category: Category): CategoryEditState = CategoryEditState(
            name = category.name,
            keepsOne = category.keepsOne,
            groupByFolder = category.groupByFolder,
            namePrefix = category.namePrefix,
        ).withIcon(category.iconKey).withColor(category.colorKey)
    }
}

/** Hide/unhide is offered for every category except the fallback ("Other"). */
fun canHideCategory(category: Category): Boolean = CategoryRules.canHide(category)

/** The delete action is offered (possibly leading to "move all") unless the category is a default. */
fun canDeleteCategory(category: Category): Boolean = !category.isDefault

/**
 * Runs a repository call; any failure other than cancellation runs [onFailure] (no data is logged or shown).
 * The observed lists stay the source of truth, so a failed write needs no extra UI beyond resetting the flow.
 */
internal suspend inline fun runGuarded(onFailure: () -> Unit = {}, block: () -> Unit) {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        onFailure()
    }
}

// ---------------------------------------------------------------------------------------------

@Immutable
data class CategoryRow(val category: Category, val entryCount: Int)

@Immutable
data class CategoriesUiState(
    val loaded: Boolean = false,
    val rows: List<CategoryRow> = emptyList(),
)

/** Live entry counts per key, archived entries included. */
internal fun EntryRepository.observeCounts(key: (Entry) -> String?): Flow<Map<String, Int>> {
    val today = LocalDate.now()
    return combine(
        observeSummaries(EntryFilter(), today),
        observeSummaries(EntryFilter(archivedOnly = true), today),
    ) { active, archived ->
        (active + archived).mapNotNull { key(it.entry) }.groupingBy { it }.eachCount()
    }
}

@HiltViewModel
class CategoriesViewModel @Inject constructor(
    private val categories: CategoryRepository,
    entries: EntryRepository,
) : ViewModel() {

    val uiState: StateFlow<CategoriesUiState> = combine(
        categories.observeAll(),
        entries.observeCounts { it.categoryId },
    ) { all, counts ->
        CategoriesUiState(loaded = true, rows = all.map { CategoryRow(it, counts[it.id] ?: 0) })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoriesUiState())

    private val _flow = MutableStateFlow<DeleteFlow>(DeleteFlow.Idle)
    val deleteFlow: StateFlow<DeleteFlow> = _flow.asStateFlow()

    fun save(id: String?, state: CategoryEditState) {
        val name = state.name.trim()
        viewModelScope.launch {
            runGuarded {
                if (id == null) {
                    categories.create(name, state.iconKey, state.colorKey, state.keepsOne, state.groupByFolder, state.namePrefix)
                } else {
                    categories.update(id, name, state.iconKey, state.colorKey, state.keepsOne, state.groupByFolder, state.namePrefix)
                }
            }
        }
    }

    fun setHidden(category: Category, hidden: Boolean) {
        if (hidden && !canHideCategory(category)) return
        viewModelScope.launch { runGuarded { categories.setHidden(category.id, hidden) } }
    }

    fun requestDelete(row: CategoryRow) {
        if (!canDeleteCategory(row.category)) return
        _flow.value = DeleteFlows.start(DeleteSubject(row.category.id, row.category.name), row.entryCount)
    }

    fun confirmDelete() {
        val state = _flow.value as? DeleteFlow.Confirm ?: return
        viewModelScope.launch {
            runGuarded(onFailure = { _flow.value = DeleteFlows.cancel() }) {
                val result = categories.delete(state.subject.id)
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
                categories.moveAllAndDelete(state.subject.id, target)
                _flow.value = DeleteFlows.onMoved(state)
            }
        }
    }

    fun cancelDelete() {
        _flow.value = DeleteFlows.cancel()
    }
}
