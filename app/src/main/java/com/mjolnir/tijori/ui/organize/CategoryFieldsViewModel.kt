package com.mjolnir.tijori.ui.organize

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.domain.model.CategoryField
import com.mjolnir.tijori.domain.model.FieldKind
import com.mjolnir.tijori.domain.repository.CategoryFieldRepository
import com.mjolnir.tijori.domain.repository.CategoryRepository
import com.mjolnir.tijori.domain.rules.FieldRules
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class CategoryFieldsUiState(
    val loaded: Boolean = false,
    val categoryName: String? = null,
    val fields: List<CategoryField> = emptyList(),
) {
    val canAdd: Boolean get() = fields.size < FieldRules.MAX_FIELDS_PER_CATEGORY
}

/** Result of validating a field label against the category's other fields. */
sealed interface FieldLabelCheck {
    data class Valid(val label: String) : FieldLabelCheck
    data object Blank : FieldLabelCheck
    data object TooLong : FieldLabelCheck
    data object Duplicate : FieldLabelCheck
}

fun checkFieldLabel(raw: String, others: Collection<String>): FieldLabelCheck {
    val trimmed = raw.trim()
    return when {
        trimmed.isEmpty() -> FieldLabelCheck.Blank
        trimmed.length > FieldRules.MAX_LABEL -> FieldLabelCheck.TooLong
        FieldRules.isDuplicate(trimmed, others) -> FieldLabelCheck.Duplicate
        else -> FieldLabelCheck.Valid(trimmed)
    }
}

@HiltViewModel(assistedFactory = CategoryFieldsViewModel.Factory::class)
class CategoryFieldsViewModel @AssistedInject constructor(
    @Assisted private val categoryId: String,
    private val fieldRepository: CategoryFieldRepository,
    categoryRepository: CategoryRepository,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(categoryId: String): CategoryFieldsViewModel
    }

    val uiState: StateFlow<CategoryFieldsUiState> = combine(
        categoryRepository.observeAll(),
        fieldRepository.observeAll(),
    ) { categories, fields ->
        CategoryFieldsUiState(
            loaded = true,
            categoryName = categories.firstOrNull { it.id == categoryId }?.name,
            fields = fields.filter { it.categoryId == categoryId }.sortedBy { it.sortOrder },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CategoryFieldsUiState())

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun save(id: String?, label: String, kind: FieldKind) {
        viewModelScope.launch {
            guarded {
                if (id == null) fieldRepository.create(categoryId, label, kind) != null
                else fieldRepository.update(id, label, kind)
            }
        }
    }

    fun delete(id: String) = viewModelScope.launch { guarded { fieldRepository.delete(id); true } }

    fun move(id: String, delta: Int) = viewModelScope.launch { guarded { fieldRepository.move(id, delta); true } }

    fun dismissError() {
        _error.value = null
    }

    private suspend fun guarded(block: suspend () -> Boolean) {
        try {
            if (!block()) _error.value = "Could not save the field"
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _error.value = "Could not save the field"
        }
    }
}
