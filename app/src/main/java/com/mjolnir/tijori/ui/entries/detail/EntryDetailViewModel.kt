package com.mjolnir.tijori.ui.entries.detail

import com.mjolnir.tijori.data.export.Watermark
import com.mjolnir.tijori.data.export.ShareCopyMaker
import com.mjolnir.tijori.domain.rules.DocumentNames
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.data.export.DownloadSaver
import com.mjolnir.tijori.data.export.PdfExporter
import com.mjolnir.tijori.domain.model.Entry
import com.mjolnir.tijori.domain.model.EntryDetail
import com.mjolnir.tijori.domain.model.EntryFile
import com.mjolnir.tijori.domain.model.EntrySummary
import com.mjolnir.tijori.domain.repository.EntryRepository
import com.mjolnir.tijori.security.SecureFileStore
import com.mjolnir.tijori.sync.SyncScheduler
import com.mjolnir.tijori.ui.detail.PdfPageRenderer
import com.mjolnir.tijori.ui.entries.shared.expiryLabel
import com.mjolnir.tijori.util.decodeBitmapWithExif
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.time.LocalDate

/** Load state of the entry itself (metadata and file list). */
sealed interface DetailUiState {
    data object Loading : DetailUiState
    data object NotFound : DetailUiState
    data class Loaded(val detail: EntryDetail) : DetailUiState
}

/** What the viewer shows for the selected file. Only this file's decrypted data is held. */
sealed interface ViewerState {
    /** Identity used by the content transition: a new file or a new phase cross-fades. */
    val key: Any

    data object Loading : ViewerState {
        override val key: Any = "loading"
    }

    data class Error(val message: String) : ViewerState {
        override val key: Any = "error"
    }

    data class Image(val fileId: String, val bitmap: Bitmap) : ViewerState {
        override val key: Any = fileId
    }

    data class Pdf(
        val fileId: String,
        val renderer: PdfPageRenderer,
        val aspectRatios: List<Float>,
    ) : ViewerState {
        override val key: Any = fileId
    }
}

sealed interface DetailEvent {
    data class Share(val uri: Uri, val mimeType: String) : DetailEvent
    data object Deleted : DetailEvent
    data class Message(val text: String) : DetailEvent
}

/** A label and its value, announced as "label, value". */
data class MetaRow(val label: String, val value: String) {
    val description: String get() = "$label, $value"
}

/** A repository mutation requested from the top bar; mapped purely so it is testable. */
sealed interface EntryMutation {
    data class SetPinned(val entryId: String, val pinned: Boolean) : EntryMutation
    data class SetArchived(val entryId: String, val archived: Boolean) : EntryMutation
}

/** Keeps the selected tab inside the file list; 0 when there are no files. */
fun clampSelectedIndex(index: Int, fileCount: Int): Int =
    if (fileCount <= 0) 0 else index.coerceIn(0, fileCount - 1)

/** Sharing a file needs a loaded entry with a file and a viewer that is not still loading. */
fun canShareFile(entryLoaded: Boolean, viewerLoading: Boolean, fileCount: Int): Boolean =
    entryLoaded && !viewerLoading && fileCount > 0

/** Which download items the menu offers; "one PDF" is redundant for a single PDF file. */
data class DownloadOptions(val file: Boolean, val all: Boolean, val asPdf: Boolean)

fun downloadOptions(fileCount: Int, selectedIsPdf: Boolean): DownloadOptions =
    DownloadOptions(file = fileCount >= 1, all = fileCount > 1, asPdf = fileCount > 1 || (fileCount == 1 && !selectedIsPdf))

/** Exporting needs at least one file and no export already running. */
fun canExportPdf(fileCount: Int, exporting: Boolean): Boolean = fileCount >= 1 && !exporting

fun pinMutation(entry: Entry): EntryMutation = EntryMutation.SetPinned(entry.id, !entry.pinned)

fun archiveMutation(entry: Entry): EntryMutation = EntryMutation.SetArchived(entry.id, !entry.archived)

/** Tab text: the file's label, or "File n" (1-based) when it has none. */
fun fileTabLabel(file: EntryFile, index: Int): String =
    file.label?.trim().takeUnless { it.isNullOrEmpty() } ?: "File ${index + 1}"

/**
 * Rows of the details sheet. Owner, category, folder, document date and expiry are always listed
 * ("None" / "Not set" when empty); the note only when present. [formatDate] renders dates.
 */
fun metadataRows(
    summary: EntrySummary,
    today: LocalDate,
    formatDate: (LocalDate) -> String,
): List<MetaRow> {
    val entry = summary.entry
    val expiry = entry.expiryDate?.let { date ->
        val label = expiryLabel(today, date)
        if (label == null) formatDate(date) else "${formatDate(date)} ($label)"
    }
    return buildList {
        add(MetaRow("Owner", summary.ownerName))
        add(MetaRow("Category", summary.categoryName))
        add(MetaRow("Folder", summary.folderName ?: "None"))
        add(MetaRow("Document date", entry.docDate?.let(formatDate) ?: "Not set"))
        add(MetaRow("Expiry", expiry ?: "Not set"))
        entry.amountMinor?.let { add(MetaRow("Amount", DocumentNames.format(it))) }
        if (entry.note.isNotBlank()) add(MetaRow("Note", entry.note))
    }
}

@HiltViewModel(assistedFactory = EntryDetailViewModel.Factory::class)
class EntryDetailViewModel @AssistedInject constructor(
    @Assisted private val entryId: String,
    @ApplicationContext private val context: Context,
    private val entries: EntryRepository,
    private val fileStore: SecureFileStore,
    private val exporter: PdfExporter,
    private val copyMaker: ShareCopyMaker,
    private val downloads: DownloadSaver,
    private val syncScheduler: SyncScheduler,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(entryId: String): EntryDetailViewModel
    }

    private val _state = MutableStateFlow<DetailUiState>(DetailUiState.Loading)
    val state: StateFlow<DetailUiState> = _state.asStateFlow()

    private val _selectedIndex = MutableStateFlow(0)
    val selectedIndex: StateFlow<Int> = _selectedIndex.asStateFlow()

    private val _viewer = MutableStateFlow<ViewerState>(ViewerState.Loading)
    val viewer: StateFlow<ViewerState> = _viewer.asStateFlow()

    private val _exporting = MutableStateFlow(false)
    val exporting: StateFlow<Boolean> = _exporting.asStateFlow()

    private val _events = Channel<DetailEvent>(Channel.BUFFERED)
    val events = _events.receiveAsFlow()

    private var viewerJob: Job? = null
    private var viewerFileId: String? = null
    private var renderer: PdfPageRenderer? = null
    private var tempPdf: File? = null

    // Decrypted share/export copies created by this screen; wiped in onCleared.
    private val shareDirs = mutableListOf<File>()

    init {
        viewModelScope.launch {
            entries.observeDetail(entryId).collect { detail ->
                if (detail == null) {
                    releaseViewer()
                    _state.value = DetailUiState.NotFound
                } else {
                    _state.value = DetailUiState.Loaded(detail)
                    val index = clampSelectedIndex(_selectedIndex.value, detail.files.size)
                    _selectedIndex.value = index
                    showFile(detail.files.getOrNull(index))
                }
            }
        }
    }

    fun selectFile(index: Int) {
        val files = (state.value as? DetailUiState.Loaded)?.detail?.files ?: return
        val clamped = clampSelectedIndex(index, files.size)
        _selectedIndex.value = clamped
        showFile(files.getOrNull(clamped))
    }

    private fun showFile(file: EntryFile?) {
        if (file == null) {
            releaseViewer()
            return
        }
        if (file.id == viewerFileId) return
        releaseViewer()
        viewerFileId = file.id
        _viewer.value = ViewerState.Loading
        viewerJob = viewModelScope.launch {
            _viewer.value = try {
                if (file.mimeType == PDF_MIME) {
                    // PdfRenderer needs a seekable file, so a decrypted temp copy is unavoidable.
                    // It is wiped when the file changes, in onCleared() and on every app start.
                    val temp = fileStore.decryptToTemp(file.id, SecureFileStore.VIEWER_DIR, "doc.pdf")
                    tempPdf = temp
                    openPdf(file.id, temp)
                } else {
                    ViewerState.Image(file.id, imageFor(file.id))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                ViewerState.Error(
                    when (e) {
                        is GeneralSecurityException, is IOException ->
                            "This file can't be decrypted on this phone. Its data may be damaged or the " +
                                "encryption key was lost. If you have a Drive backup, delete this entry and restore it."
                        else -> "Could not open this file."
                    },
                )
            }
        }
    }

    /** Opens the renderer and reads every page's aspect ratio off the main thread. */
    private suspend fun openPdf(fileId: String, file: File): ViewerState.Pdf = withContext(Dispatchers.IO) {
        val opened = PdfPageRenderer(file)
        renderer = opened
        try {
            ViewerState.Pdf(fileId, opened, opened.aspectRatios())
        } catch (e: Exception) {
            opened.close()
            renderer = null
            throw e
        }
    }

    // Decoded images of the file being viewed and its neighbours, so swiping needs no second decode.
    private val imageCache = object : android.util.LruCache<String, Bitmap>(IMAGE_CACHE_BYTES) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    private suspend fun imageFor(fileId: String): Bitmap =
        imageCache.get(fileId) ?: decodeImage(fileId).also { imageCache.put(fileId, it) }

    /** Image for one pager page, or null when it cannot be opened. */
    suspend fun loadPageImage(fileId: String): Bitmap? = try {
        imageFor(fileId)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    /** Decrypts into memory only (no plaintext file), downsampled so big photos can't OOM. */
    private suspend fun decodeImage(fileId: String): Bitmap = withContext(Dispatchers.IO) {
        decodeBitmapWithExif(fileStore.readAll(fileId), MAX_IMAGE_SIDE) ?: error("Unsupported image")
    }

    /** Drops the previous file's decrypted data: renderer closed, temp copy wiped. */
    private fun releaseViewer() {
        viewerJob?.cancel()
        viewerJob = null
        viewerFileId = null
        renderer?.close()
        renderer = null
        tempPdf?.parentFile?.deleteRecursively()
        tempPdf = null
        _viewer.value = ViewerState.Loading
    }

    fun togglePinned() = mutate(::pinMutation)

    fun toggleArchived() = mutate(::archiveMutation)

    private fun mutate(map: (Entry) -> EntryMutation) = viewModelScope.launch {
        val entry = (state.value as? DetailUiState.Loaded)?.detail?.summary?.entry ?: return@launch
        try {
            when (val m = map(entry)) {
                is EntryMutation.SetPinned -> entries.setPinned(m.entryId, m.pinned)
                is EntryMutation.SetArchived -> entries.setArchived(m.entryId, m.archived)
            }
            syncScheduler.requestSync()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _events.send(DetailEvent.Message("Could not update this entry."))
        }
    }

    /**
     * The decrypted copy of file [index] for sharing or downloading. With [purpose] non-null it is watermarked
     * (a diagonal "[purpose] · date") and flattened to pixels without file details; null is the plain file.
     */
    private suspend fun copyOf(detail: EntryDetail, index: Int, purpose: String?): Pair<File, String> {
        val file = detail.files[index]
        val ext = if (file.mimeType == PDF_MIME) "pdf" else file.mimeType.substringAfter('/', "jpg")
        val suffix = if (detail.files.size > 1) " ${index + 1}" else ""
        val baseName = "${safeName(detail.summary.entry.title)}$suffix"
        val label = purpose?.let { Watermark.label(it, LocalDate.now()) }
        val (temp, mime) = when {
            label == null -> fileStore.decryptToTemp(file.id, SecureFileStore.SHARE_DIR, "$baseName.$ext") to file.mimeType
            file.mimeType == PDF_MIME -> {
                val result = exporter.export(baseName, listOf(file), label)
                if (result.truncated) {
                    _events.send(DetailEvent.Message("Only the first ${result.pages} pages were included in the watermarked copy."))
                }
                result.file to PDF_MIME
            }
            else -> copyMaker.watermarkedImage(file, baseName, label) to "image/jpeg"
        }
        temp.parentFile?.let { shareDirs += it }
        return temp to mime
    }

    /** Hands a finished copy to the share sheet, or saves it to Downloads/Tijori (share sheet below Android 10). */
    private suspend fun deliver(file: File, mime: String, download: Boolean) {
        if (download && downloads.supported) {
            downloads.save(file, mime)
        } else {
            _events.send(DetailEvent.Share(uriFor(file), mime))
        }
    }

    /** Shares or downloads the selected file; see [copyOf] for [purpose]. */
    fun shareSelected(purpose: String? = null, download: Boolean = false) = viewModelScope.launch {
        val loaded = state.value as? DetailUiState.Loaded ?: return@launch
        val index = clampSelectedIndex(selectedIndex.value, loaded.detail.files.size)
        if (loaded.detail.files.isEmpty()) return@launch
        try {
            val (file, mime) = copyOf(loaded.detail, index, purpose)
            deliver(file, mime, download)
            if (download && downloads.supported) _events.send(DetailEvent.Message(SAVED_ONE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _events.send(DetailEvent.Message(if (download) "Could not download this file." else "Could not share this file."))
        }
    }

    /** Downloads every file of the entry as separate copies (Downloads/Tijori). */
    fun downloadAll(purpose: String?) = viewModelScope.launch {
        val loaded = state.value as? DetailUiState.Loaded ?: return@launch
        if (loaded.detail.files.isEmpty() || _exporting.value) return@launch
        _exporting.value = true
        try {
            loaded.detail.files.indices.forEach { i ->
                val (file, mime) = copyOf(loaded.detail, i, purpose)
                deliver(file, mime, download = true)
            }
            _events.send(DetailEvent.Message(
                if (downloads.supported) "Saved ${loaded.detail.files.size} files to Downloads/Tijori." else "Choose where to save each file.",
            ))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _events.send(DetailEvent.Message("Could not download these files."))
        } finally {
            _exporting.value = false
        }
    }

    /** Renders every file into one PDF and shares or downloads it; reports when the page cap cut it short. */
    fun exportPdf(purpose: String? = null, download: Boolean = false) = viewModelScope.launch {
        val loaded = state.value as? DetailUiState.Loaded ?: return@launch
        val files = loaded.detail.files
        if (!canExportPdf(files.size, _exporting.value)) return@launch
        _exporting.value = true
        try {
            val label = purpose?.let { Watermark.label(it, LocalDate.now()) }
            val result = exporter.export(loaded.detail.summary.entry.title, files, label)
            result.file.parentFile?.let { shareDirs += it }
            if (result.truncated) {
                _events.send(DetailEvent.Message("Only the first ${result.pages} pages were exported."))
            }
            deliver(result.file, PDF_MIME, download)
            if (download && downloads.supported) _events.send(DetailEvent.Message(SAVED_ONE))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _events.send(DetailEvent.Message("Could not export this entry."))
        } finally {
            _exporting.value = false
        }
    }

    fun delete() = viewModelScope.launch {
        try {
            // DB row first: if a file delete then fails we only leave an unreadable orphan,
            // never a row pointing at a missing file.
            val fileIds = entries.delete(entryId)
            fileIds.forEach { fileStore.delete(it) }
            syncScheduler.requestSync() // removes the Drive copies when a network is available
            _events.send(DetailEvent.Deleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _events.send(DetailEvent.Message("Could not delete this entry."))
        }
    }

    private fun uriFor(file: File): Uri =
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

    private fun safeName(title: String): String =
        title.replace(Regex("[^A-Za-z0-9._ -]"), "_").trim().ifBlank { "entry" }

    override fun onCleared() {
        imageCache.evictAll()
        renderer?.close()
        tempPdf?.parentFile?.deleteRecursively() // wipe the decrypted viewer copy
        shareDirs.forEach { it.deleteRecursively() } // wipe decrypted share and exported PDF copies
    }

    private companion object {
        const val MAX_IMAGE_SIDE = 2048
        const val IMAGE_CACHE_BYTES = 64 * 1024 * 1024
        const val PDF_MIME = "application/pdf"
        const val SAVED_ONE = "Saved to Downloads/Tijori."
    }
}
