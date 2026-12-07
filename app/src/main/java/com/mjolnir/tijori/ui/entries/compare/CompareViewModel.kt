package com.mjolnir.tijori.ui.entries.compare

import android.graphics.Bitmap
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.domain.model.EntryDetail
import com.mjolnir.tijori.domain.model.EntryFile
import com.mjolnir.tijori.domain.repository.EntryRepository
import com.mjolnir.tijori.security.SecureFileStore
import com.mjolnir.tijori.ui.detail.PdfPageRenderer
import com.mjolnir.tijori.util.decodeBitmapWithExif
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Immutable
data class CompareUiState(
    val loaded: Boolean = false,
    val left: EntryDetail? = null,
    val right: EntryDetail? = null,
)

@HiltViewModel(assistedFactory = CompareViewModel.Factory::class)
class CompareViewModel @AssistedInject constructor(
    @Assisted("a") private val idA: String,
    @Assisted("b") private val idB: String,
    private val entries: EntryRepository,
    private val fileStore: SecureFileStore,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(@Assisted("a") idA: String, @Assisted("b") idB: String): CompareViewModel
    }

    private val _state = MutableStateFlow(CompareUiState())
    val state: StateFlow<CompareUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            _state.value = CompareUiState(loaded = true, left = entries.getDetail(idA), right = entries.getDetail(idB))
        }
    }

    /** One file as a bitmap for display (page 1 for a PDF), or null when it cannot be read. */
    suspend fun loadPage(file: EntryFile): Bitmap? = withContext(Dispatchers.IO) {
        try {
            if (file.mimeType == "application/pdf") {
                // PdfRenderer needs a real file: decrypt to cache, render page 1, delete at once.
                val temp = fileStore.decryptToTemp(file.id, SecureFileStore.VIEWER_DIR, "compare.pdf")
                try {
                    val renderer = PdfPageRenderer(temp)
                    try { renderer.render(0, PDF_WIDTH) } finally { renderer.close() }
                } finally {
                    temp.parentFile?.deleteRecursively()
                }
            } else {
                decodeBitmapWithExif(fileStore.readAll(file.id), MAX_SIDE)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    private companion object {
        const val MAX_SIDE = 1600
        const val PDF_WIDTH = 1400
    }
}
