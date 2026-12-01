package com.mjolnir.tijori.ui.add

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.domain.model.DocCategory
import com.mjolnir.tijori.domain.model.Document
import com.mjolnir.tijori.domain.repository.DocRepository
import com.mjolnir.tijori.security.SecureFileStore
import com.mjolnir.tijori.sync.SyncScheduler
import com.mjolnir.tijori.util.queryFileInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID
import javax.inject.Inject

data class AddUiState(
    val uri: Uri? = null,
    val fileName: String = "",
    val mimeType: String = "",
    val sizeBytes: Long = 0,
    val name: String = "",
    val category: DocCategory = DocCategory.OTHER,
    val isSaving: Boolean = false,
    val error: String? = null,
    val saved: Boolean = false,
) {
    val canSave get() = uri != null && name.isNotBlank() && !isSaving
}

@HiltViewModel
class AddDocumentViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: DocRepository,
    private val fileStore: SecureFileStore,
    private val syncScheduler: SyncScheduler,
) : ViewModel() {

    private val _state = MutableStateFlow(AddUiState())
    val state: StateFlow<AddUiState> = _state.asStateFlow()

    fun onFilePicked(uri: Uri?) {
        if (uri == null) return // user cancelled the picker
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) { context.contentResolver.queryFileInfo(uri) }
            // The picker's filter is only a hint; never trust it. Validate what we actually got.
            val allowed = info.mimeType == "application/pdf" || info.mimeType.startsWith("image/")
            when {
                !allowed -> _state.update { it.copy(error = "Only PDF and image files are supported") }
                info.sizeBytes > MAX_BYTES -> _state.update { it.copy(error = "File is larger than 25 MB") }
                else -> _state.update {
                    it.copy(
                        uri = uri,
                        fileName = info.displayName,
                        mimeType = info.mimeType,
                        sizeBytes = info.sizeBytes,
                        name = it.name.ifBlank { info.displayName.substringBeforeLast('.') },
                        error = null,
                    )
                }
            }
        }
    }

    fun onNameChange(value: String) = _state.update { it.copy(name = value) }
    fun onCategoryChange(value: DocCategory) = _state.update { it.copy(category = value) }

    fun save() {
        val s = _state.value
        val uri = s.uri ?: return
        if (!s.canSave) return
        _state.update { it.copy(isSaving = true, error = null) }

        viewModelScope.launch {
            val id = UUID.randomUUID().toString()
            try {
                val stored = withContext(Dispatchers.IO) {
                    val input = context.contentResolver.openInputStream(uri)
                        ?: error("Could not open the selected file")
                    input.use { fileStore.encrypt(id, it, MAX_BYTES) }
                }
                val now = Instant.now()
                try {
                    repository.save(
                        Document(
                            id = id,
                            name = s.name.trim(),
                            category = s.category,
                            filePath = stored.file.absolutePath,
                            mimeType = s.mimeType,
                            sizeBytes = stored.plainSizeBytes,
                            createdAt = now,
                            updatedAt = now,
                        )
                    )
                } catch (e: Exception) {
                    fileStore.delete(id) // don't leave an orphaned encrypted file behind
                    throw e
                }
                syncScheduler.requestSync() // auto-backup in the background (no-op if backup is off)
                _state.update { it.copy(isSaving = false, saved = true) }
            } catch (e: Exception) {
                _state.update { it.copy(isSaving = false, error = "Could not save: ${e.message}") }
            }
        }
    }

    private companion object {
        const val MAX_BYTES = 25L * 1024 * 1024
    }
}
