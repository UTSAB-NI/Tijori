package com.mjolnir.tijori.ui.detail

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.domain.model.Document
import com.mjolnir.tijori.domain.repository.DocRepository
import com.mjolnir.tijori.security.SecureFileStore
import com.mjolnir.tijori.sync.SyncScheduler
import com.mjolnir.tijori.util.decodeBitmapWithExif
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface DetailUiState {
    data object Loading : DetailUiState
    data object NotFound : DetailUiState
    data class Error(val message: String) : DetailUiState
    data class Image(val document: Document, val bitmap: Bitmap) : DetailUiState
    data class Pdf(val document: Document, val renderer: PdfPageRenderer) : DetailUiState
}

sealed interface DetailEvent {
    data class Share(val uri: Uri, val mimeType: String) : DetailEvent
    data object Deleted : DetailEvent
    data class Message(val text: String) : DetailEvent
}

@HiltViewModel(assistedFactory = DocumentDetailViewModel.Factory::class)
class DocumentDetailViewModel @AssistedInject constructor(
    @Assisted private val docId: String,
    @ApplicationContext private val context: Context,
    private val repository: DocRepository,
    private val fileStore: SecureFileStore,
    private val syncScheduler: SyncScheduler,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(docId: String): DocumentDetailViewModel
    }

    private val _state = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    val state: StateFlow<DetailUiState> = _state.asStateFlow()

    private val _events = Channel<DetailEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var tempPdf: File? = null

    init {
        load()
    }

    private fun load() = viewModelScope.launch {
        val doc = repository.getDocument(docId)
        if (doc == null) {
            _state.value = DetailUiState.NotFound
            return@launch
        }
        _state.value = try {
            if (doc.mimeType == "application/pdf") {
                // PdfRenderer needs a seekable file, so a decrypted temp copy is unavoidable.
                // It is deleted in onCleared() and swept on every app start.
                val file = fileStore.decryptToTemp(docId, SecureFileStore.VIEWER_DIR, "doc.pdf")
                tempPdf = file
                DetailUiState.Pdf(doc, withContext(Dispatchers.IO) { PdfPageRenderer(file) })
            } else {
                DetailUiState.Image(doc, decodeImage())
            }
        } catch (e: Exception) {
            DetailUiState.Error(
                when (e) {
                    is java.security.GeneralSecurityException, is java.io.IOException ->
                        "This document can't be decrypted on this phone. Its file may be damaged or the " +
                            "encryption key was lost. If you have a Drive backup, delete this entry and restore it."
                    else -> "Could not open this document (${e.message})"
                },
            )
        }
    }

    /** Decrypts into memory only (no plaintext file), downsampled so big photos can't OOM. */
    private suspend fun decodeImage(): Bitmap = withContext(Dispatchers.IO) {
        decodeBitmapWithExif(fileStore.readAll(docId), MAX_IMAGE_SIDE) ?: error("Unsupported image")
    }

    fun share() = viewModelScope.launch {
        val doc = currentDocument() ?: return@launch
        try {
            val ext = if (doc.mimeType == "application/pdf") "pdf" else doc.mimeType.substringAfter('/', "jpg")
            val safeName = doc.name.replace(Regex("[^A-Za-z0-9._ -]"), "_").ifBlank { "document" }
            val file = fileStore.decryptToTemp(docId, SecureFileStore.SHARE_DIR, "$safeName.$ext")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            _events.send(DetailEvent.Share(uri, doc.mimeType))
        } catch (e: Exception) {
            _events.send(DetailEvent.Message("Could not share: ${e.message}"))
        }
    }

    fun delete() = viewModelScope.launch {
        try {
            // DB row first: if the file delete then fails we only leave an unreadable orphan,
            // never a row pointing at a missing file.
            repository.delete(docId)
            fileStore.delete(docId)
            syncScheduler.requestSync() // removes the Drive copy when a network is available
            _events.send(DetailEvent.Deleted)
        } catch (e: Exception) {
            _events.send(DetailEvent.Message("Could not delete: ${e.message}"))
        }
    }

    private fun currentDocument(): Document? = when (val s = _state.value) {
        is DetailUiState.Image -> s.document
        is DetailUiState.Pdf -> s.document
        else -> null
    }

    override fun onCleared() {
        (_state.value as? DetailUiState.Pdf)?.renderer?.close()
        tempPdf?.parentFile?.deleteRecursively() // wipe the decrypted PDF copy
    }

    private companion object {
        const val MAX_IMAGE_SIDE = 2048
    }
}
