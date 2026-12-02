package com.mjolnir.tijori.ui.entries.editor

import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mjolnir.tijori.data.vault.thumbnail.EntryThumbnailLoader
import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.Folder
import com.mjolnir.tijori.domain.model.Person
import com.mjolnir.tijori.domain.model.SaveResult
import com.mjolnir.tijori.domain.model.SupersedeDecision
import com.mjolnir.tijori.domain.repository.CategoryRepository
import com.mjolnir.tijori.domain.repository.EntryRepository
import com.mjolnir.tijori.domain.repository.FolderRepository
import com.mjolnir.tijori.domain.repository.PersonRepository
import com.mjolnir.tijori.domain.model.CategoryField
import com.mjolnir.tijori.domain.repository.CategoryFieldRepository
import com.mjolnir.tijori.data.ocr.OcrEngine
import com.mjolnir.tijori.domain.rules.DocumentNames
import com.mjolnir.tijori.domain.rules.DocumentTextParser
import com.mjolnir.tijori.domain.rules.ParsedText
import com.mjolnir.tijori.domain.rules.FieldRules
import com.mjolnir.tijori.domain.rules.EntryLimits
import com.mjolnir.tijori.domain.rules.NameCheck
import com.mjolnir.tijori.domain.rules.NameRules
import com.mjolnir.tijori.security.AppLockManager
import com.mjolnir.tijori.sync.SyncScheduler
import com.mjolnir.tijori.ui.entries.shared.DEFAULT_CATEGORY_COLOR_KEY
import com.mjolnir.tijori.ui.entries.shared.DEFAULT_CATEGORY_ICON_KEY
import com.mjolnir.tijori.ui.entries.shared.EntryUiPrefs
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import com.mjolnir.tijori.domain.model.EntryFilter
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the inline "create new..." dialog creates. */
private const val AMOUNT_INPUT_MAX = 16
private const val EDIT_MAX_SIDE = 3200
private const val EDIT_JPEG_QUALITY = 92

enum class CreateKind { Person, Category, Folder }

@HiltViewModel(assistedFactory = EntryEditorViewModel.Factory::class)
class EntryEditorViewModel @AssistedInject constructor(
    @Assisted private val entryId: String?,
    @Assisted private val preset: EditorPreset,
    private val entries: EntryRepository,
    private val categoryRepository: CategoryRepository,
    private val personRepository: PersonRepository,
    private val folderRepository: FolderRepository,
    private val fieldRepository: CategoryFieldRepository,
    private val importer: FileImporter,
    private val ocr: OcrEngine,
    private val thumbnails: EntryThumbnailLoader,
    private val syncScheduler: SyncScheduler,
    private val prefs: EntryUiPrefs,
    internal val scannerSession: ScannerSession,
    internal val appLockManager: AppLockManager,
) : ViewModel() {

    @AssistedFactory
    interface Factory {
        fun create(entryId: String?, preset: EditorPreset): EntryEditorViewModel
    }

    private val _state = MutableStateFlow(EntryEditorState(isEditing = entryId != null, isLoading = true))
    val state: StateFlow<EntryEditorState> = _state.asStateFlow()

    val persons: StateFlow<List<Person>> = personRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())
    val categories: StateFlow<List<Category>> = categoryRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())
    val folders: StateFlow<List<Folder>> = folderRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())
    /** Ids of folders that already hold (non-archived) entries of the category currently selected. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val foldersInCategory: StateFlow<Set<String>> = _state
        .map { it.categoryId }
        .distinctUntilChanged()
        .flatMapLatest { categoryId ->
            if (categoryId == null) {
                flowOf(emptySet())
            } else {
                entries.observeSummaries(EntryFilter(categoryId = categoryId), LocalDate.now())
                    .map { list -> list.mapNotNullTo(mutableSetOf()) { it.entry.folderId } }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptySet())
    val categoryFields: StateFlow<List<CategoryField>> = fieldRepository.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())
    val scannerAvailable: StateFlow<Boolean> = scannerSession.available

    // Files encrypted into the vault by this editor but not saved yet. Main-thread owned.
    private val staged = mutableSetOf<String>()
    private val removedExisting = mutableSetOf<String>()
    private val readings = mutableMapOf<String, ParsedText>()

    // Edited pages: new (staged) file id -> the saved file it replaced, so a failed save can put the original back.
    private val replaced = mutableMapOf<String, EditorFile>()
    private var pinned = false
    private var archived = false
    private var committed = false
    private var saveInFlight = false
    private var cleared = false
    private var notificationAsked = false

    init {
        viewModelScope.launch {
            // Leftovers of an interrupted scan (process death mid-flow) must not stay in the cache.
            importer.sweepScannerCache()
            if (entryId == null) loadDefaults() else loadExisting(entryId)
        }
        // Keep the suggested name ("<prefix> <date>") in step with category, folder, date and existing names.
        viewModelScope.launch {
            val existingTitles = _state.map { it.categoryId }.distinctUntilChanged().flatMapLatest { categoryId ->
                if (categoryId == null) {
                    flowOf(emptySet())
                } else {
                    entries.observeSummaries(EntryFilter(categoryId = categoryId), LocalDate.now())
                        .map { list -> list.filter { it.entry.id != entryId }.mapTo(mutableSetOf()) { it.entry.title } }
                }
            }
            combine(
                _state.map { Triple(it.categoryId, it.folderId, it.docDay) }.distinctUntilChanged(),
                categories,
                folders,
                existingTitles,
            ) { (categoryId, folderId, docDay), cats, flds, titles ->
                val prefix = DocumentNames.effectivePrefix(
                    flds.firstOrNull { it.id == folderId }?.namePrefix,
                    cats.firstOrNull { it.id == categoryId }?.namePrefix,
                )
                DocumentNames.generate(prefix, docDay?.let(LocalDate::ofEpochDay) ?: LocalDate.now(), titles)
            }.distinctUntilChanged().collect { auto -> _state.update { applyAutoTitle(it, auto) } }
        }
    }

    private suspend fun loadDefaults() {
        val people = personRepository.observeAll().first { it.isNotEmpty() }
        val cats = categoryRepository.observeAll().first { it.isNotEmpty() }
        val initial = resolveInitialSelection(people, cats, prefs.lastOwnerId.value, preset)
        _state.update {
            it.copy(
                isLoading = false,
                ownerId = initial.ownerId,
                categoryId = initial.categoryId,
                folderId = preset.folderId,
            )
        }
    }

    private suspend fun loadExisting(id: String) {
        val detail = entries.getDetail(id)
        if (detail == null) {
            _state.update { it.copy(isLoading = false, message = "This entry no longer exists") }
            return
        }
        val e = detail.summary.entry
        pinned = e.pinned
        archived = e.archived
        _state.update {
            it.copy(
                isLoading = false,
                title = e.title,
                titleEdited = true,
                ownerId = e.ownerId,
                categoryId = e.categoryId,
                folderId = e.folderId,
                docDay = e.docDate?.toEpochDay(),
                expiryDay = e.expiryDate?.toEpochDay(),
                note = e.note,
                amountText = e.amountMinor?.let(DocumentNames::amountToInput).orEmpty(),
                fieldValues = detail.fields.associate { f -> f.field.id to f.value },
                files = detail.files.sortedBy { f -> f.position }
                    .map { f -> EditorFile(f.id, f.label, f.mimeType, f.sizeBytes, isNew = false) },
            )
        }
    }

    fun onTitleChange(value: String) = _state.update { it.copy(title = value, titleEdited = true, message = null) }
    fun onHideSuggestions() = _state.update { it.copy(suggestionsHidden = true) }

    /** Reads the new files in the background and merges what they say into [EntryEditorState.ocr]. */
    private fun readFiles(files: List<EditorFile>) {
        val todo = files.filter { it.fileId !in readings && (it.mimeType == "application/pdf" || it.mimeType.startsWith("image/")) }
        if (todo.isEmpty()) return
        todo.forEach { readings[it.fileId] = ParsedText() } // claimed, so it is read once
        _state.update { it.copy(isReading = true) }
        viewModelScope.launch {
            for (file in todo) {
                val text = ocr.readText(file.fileId, file.mimeType)
                val parsed = DocumentTextParser.parse(text, java.time.LocalDate.now())
                if (file.fileId in readings) readings[file.fileId] = parsed
                _state.update { s ->
                    val present = s.files.map { it.fileId }.toSet()
                    s.copy(ocr = ParsedText.merge(readings.filterKeys { it in present }.values.toList()), suggestionsHidden = false)
                }
            }
            _state.update { it.copy(isReading = false) }
        }
    }

    fun onUseAutomaticName() = _state.update { useAutomaticName(it) }
    fun onNoteChange(value: String) = _state.update { it.copy(note = value.take(EntryLimits.MAX_NOTE)) }
    fun onOwnerChange(id: String) = _state.update { it.copy(ownerId = id) }
    fun onCategoryChange(id: String) = _state.update { it.copy(categoryId = id) }
    /** Sets the name prefix of the folder or category it comes from; the suggested name follows. */
    fun savePrefix(kind: PrefixKind, prefix: String) {
        val s = _state.value
        viewModelScope.launch {
            try {
                when (kind) {
                    PrefixKind.Folder -> folders.value.firstOrNull { it.id == s.folderId }?.let {
                        folderRepository.update(it.id, it.name, prefix, it.reminderDay, it.iconKey, it.colorKey)
                    }
                    PrefixKind.Category -> categories.value.firstOrNull { it.id == s.categoryId }?.let {
                        categoryRepository.update(
                            it.id, it.name, it.iconKey, it.colorKey, it.keepsOne, it.groupByFolder, prefix,
                        )
                    }
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(message = "Could not save the prefix") }
            }
        }
    }

    fun onFolderChange(id: String?) = _state.update { it.copy(folderId = id) }
    fun onFieldChange(fieldId: String, text: String) =
        _state.update { it.copy(fieldValues = it.fieldValues + (fieldId to text.take(FieldRules.MAX_VALUE))) }
    fun onAmountChange(text: String) =
        _state.update { it.copy(amountText = text.filter { c -> c.isDigit() || c == '.' || c == ',' }.take(AMOUNT_INPUT_MAX)) }
    fun onDocDayChange(day: Long?) = _state.update { it.copy(docDay = day) }
    fun dismissMessage() = _state.update { it.copy(message = null) }
    fun dismissSupersedeOffer() = _state.update { it.copy(supersedeOffer = null) }

    /** Returns true when the caller should ask for notification permission now (first expiry date set). */
    fun onExpiryChange(day: Long?): Boolean {
        val ask = shouldRequestNotificationPermission(_state.value.expiryDay, day, notificationAsked)
        if (ask) notificationAsked = true
        _state.update { it.copy(expiryDay = day) }
        return ask
    }

    // The file list is frozen while a save runs: the draft already captured it.
    fun onLabelChange(index: Int, label: String?) {
        if (saveInFlight) return
        _state.update { it.copy(files = relabelFile(it.files, index, label)) }
    }

    fun onMoveFile(index: Int, delta: Int) {
        if (saveInFlight) return
        _state.update { it.copy(files = moveFile(it.files, index, delta)) }
    }

    /** The image behind a file card, decoded for the page editor; null for PDFs or unreadable files. */
    suspend fun loadForEdit(fileId: String): Bitmap? = importer.loadForEdit(fileId, EDIT_MAX_SIDE)

    /**
     * Replaces the file at [index] with the edited [bitmap] (re-encoded as JPEG): the new file keeps the label and
     * position, the old one is dropped like a removed file. Ignored while a save is running.
     */
    fun onPageEdited(index: Int, bitmap: Bitmap) {
        if (saveInFlight || committed) return
        val old = _state.value.files.getOrNull(index) ?: return
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.Default) { encodeJpeg(bitmap) }
            when (val outcome = importer.importBytes(bytes, "image/jpeg")) {
                is ImportOutcome.Added -> {
                    val current = _state.value.files.indexOfFirst { it.fileId == old.fileId }
                    if (current < 0 || saveInFlight || committed) {
                        importer.discard(listOf(outcome.file.fileId))
                        return@launch
                    }
                    staged.add(outcome.file.fileId)
                    readings.remove(old.fileId)
                    _state.update { s ->
                        s.copy(files = s.files.mapIndexed { i, f -> if (i == current) outcome.file.copy(label = f.label) else f })
                    }
                    readFiles(listOf(outcome.file))
                    if (old.isNew) {
                        staged.remove(old.fileId)
                        // Editing a page that already replaced a saved one: the saved original is still the fallback.
                        replaced.remove(old.fileId)?.let { replaced[outcome.file.fileId] = it }
                        importer.discard(listOf(old.fileId))
                    } else {
                        removedExisting.add(old.fileId)
                        replaced[outcome.file.fileId] = old
                    }
                }
                is ImportOutcome.Rejected -> _state.update { it.copy(message = rejectionMessage(outcome.reason)) }
                ImportOutcome.Failed -> _state.update { it.copy(message = "Could not save the edited page") }
            }
        }
    }

    /** JPEG bytes of [bitmap]; transparent pixels (PNG) are flattened onto white, not left to turn black. */
    private fun encodeJpeg(bitmap: Bitmap): ByteArray {
        val source = if (bitmap.hasAlpha()) {
            Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).also {
                android.graphics.Canvas(it).apply { drawColor(android.graphics.Color.WHITE); drawBitmap(bitmap, 0f, 0f, null) }
            }
        } else {
            bitmap
        }
        return java.io.ByteArrayOutputStream().also { source.compress(Bitmap.CompressFormat.JPEG, EDIT_JPEG_QUALITY, it) }.toByteArray()
    }

    fun onRemoveFile(index: Int) {
        if (saveInFlight) return
        val file = _state.value.files.getOrNull(index) ?: return
        readings.remove(file.fileId)
        _state.update { s ->
            val remaining = removeFileAt(s.files, index)
            val present = remaining.map { it.fileId }.toSet()
            s.copy(files = remaining, ocr = ParsedText.merge(readings.filterKeys { it in present }.values.toList()))
        }
        if (file.isNew) {
            replaced.remove(file.fileId) // the user removed the page: the original stays removed too
            staged.remove(file.fileId)
            viewModelScope.launch { importer.discard(listOf(file.fileId)) }
        } else {
            removedExisting.add(file.fileId) // deleted from the vault only after the DB update succeeds
        }
    }

    // -- Inline "create new..." -------------------------------------------------------------

    /** Validates [raw] and creates the item; returns an error text, or null when creation was started. */
    fun create(kind: CreateKind, raw: String): String? {
        val existing = when (kind) {
            CreateKind.Person -> persons.value.map { it.name }
            CreateKind.Category -> categories.value.map { it.name }
            CreateKind.Folder -> folders.value.map { it.name }
        }
        val name = when (val check = NameRules.validate(raw, existing)) {
            is NameCheck.Valid -> check.name
            NameCheck.Empty -> return "Enter a name"
            NameCheck.TooLong -> return "Use at most ${NameRules.MAX_LENGTH} characters"
            NameCheck.Duplicate -> {
                // The name exists already: choose that one instead of failing.
                val wanted = raw.trim()
                when (kind) {
                    CreateKind.Person -> persons.value.firstOrNull { it.name.trim().equals(wanted, ignoreCase = true) }?.let { onOwnerChange(it.id) }
                    CreateKind.Category -> categories.value.firstOrNull { it.name.trim().equals(wanted, ignoreCase = true) }?.let { onCategoryChange(it.id) }
                    CreateKind.Folder -> folders.value.firstOrNull { it.name.trim().equals(wanted, ignoreCase = true) }?.let { onFolderChange(it.id) }
                }
                return null
            }
        }
        viewModelScope.launch {
            try {
                when (kind) {
                    CreateKind.Person -> personRepository.create(name)?.let { p -> onOwnerChange(p.id) }
                    CreateKind.Category -> categoryRepository
                        .create(name, DEFAULT_CATEGORY_ICON_KEY, DEFAULT_CATEGORY_COLOR_KEY, keepsOne = false)
                        ?.let { c -> onCategoryChange(c.id) }
                    CreateKind.Folder -> folderRepository.create(name)?.let { f -> onFolderChange(f.id) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _state.update { it.copy(message = "Could not create it") }
            }
        }
        return null
    }

    // -- Files ------------------------------------------------------------------------------

    fun onFilesPicked(uris: List<Uri>) = importAll(uris, ImportSource.Picker)
    fun onScanned(uris: List<Uri>) = importAll(uris, ImportSource.Scanner)

    fun onPickerFailed() = _state.update { it.copy(message = "No file picker is available on this device") }

    fun onScannerNoPages() {
        viewModelScope.launch { importer.sweepScannerCache() }
    }

    fun onScannerUnavailable() {
        _state.update { it.copy(message = "The scanner is not available on this device. Use Add files instead.") }
        viewModelScope.launch { importer.sweepScannerCache() }
    }

    private fun importAll(uris: List<Uri>, source: ImportSource) {
        if (uris.isEmpty()) return
        if (_state.value.isImporting) {
            if (source == ImportSource.Scanner) uris.forEach(importer::deleteIfOwned)
            return
        }
        _state.update { it.copy(isImporting = true, message = null) }
        viewModelScope.launch {
            var rejection: FileRejection? = null
            var failed = false
            try {
                for (uri in uris) {
                    when (val outcome = importer.import(uri, source, _state.value.files)) {
                        is ImportOutcome.Added -> if (saveInFlight) {
                            importer.discard(listOf(outcome.file.fileId)) // the save already captured the list
                        } else {
                            staged.add(outcome.file.fileId)
                            _state.update { it.copy(files = addFile(it.files, outcome.file)) }
                            readFiles(listOf(outcome.file))
                        }
                        is ImportOutcome.Rejected -> rejection = rejection ?: outcome.reason
                        ImportOutcome.Failed -> failed = true
                    }
                }
            } finally {
                if (source == ImportSource.Scanner) importer.sweepScannerCache()
                val text = rejection?.let(::rejectionMessage) ?: if (failed) "Could not add a file" else null
                _state.update { it.copy(isImporting = false, message = text) }
            }
        }
    }

    suspend fun loadThumbnail(fileId: String, mimeType: String): Bitmap? = thumbnails.loadCover(fileId, mimeType)

    // -- Save -------------------------------------------------------------------------------

    fun save(decision: SupersedeDecision = SupersedeDecision.Ask) {
        val s = _state.value
        val owner = s.ownerId
        val category = s.categoryId
        if (!s.canSave || owner == null || category == null) return
        val draft = toDraft(entryId, s, owner, category, pinned, archived, decision)
        if (saveInFlight) return
        saveInFlight = true
        _state.update { it.copy(isSaving = true, message = null, supersedeOffer = null) }

        viewModelScope.launch {
            // The persist step and its bookkeeping must not be cancelled half-way: the Room transaction
            // can commit while this scope is cancelled (Save, then Back), and the staged files of a
            // committed entry must never be discarded.
            withContext(NonCancellable) {
                try {
                    val result = if (entryId == null) entries.create(draft) else entries.update(draft)
                    when (result) {
                        is SaveResult.Saved -> onSaved(owner)
                        is SaveResult.NeedsSupersedeOffer -> {
                            _state.update {
                                it.copy(isSaving = false, supersedeOffer = supersedeOfferFor(entryId == null, result))
                            }
                            finishUncommitted()
                        }
                        is SaveResult.Invalid -> {
                            _state.update { it.copy(isSaving = false, message = validationMessage(result.error)) }
                            finishUncommitted()
                        }
                    }
                } catch (_: Exception) {
                    onSaveFailed()
                } finally {
                    saveInFlight = false
                }
            }
        }
    }

    /** Save ended without committing: if the editor was already closed meanwhile, the staged files are orphans now. */
    private suspend fun finishUncommitted() {
        if (!cleared) return
        val orphans = staged.toSet()
        staged.clear()
        importer.discard(orphans)
    }

    private suspend fun onSaved(owner: String) {
        // The entry is committed: from here nothing may turn this into a failed save.
        committed = true
        staged.clear()
        replaced.clear()
        val removed = removedExisting.toList()
        removedExisting.clear()
        // Database first, vault files after: removed files are wiped only now that the update succeeded.
        bestEffort { importer.discard(removed) }
        if (entryId == null) bestEffort { prefs.setLastOwnerId(owner) }
        bestEffort { syncScheduler.requestSync() }
        _state.update { it.copy(isSaving = false, saved = true) }
    }

    private inline fun bestEffort(block: () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Post-commit housekeeping only; the save itself already succeeded.
        }
    }

    /** No orphans: files encrypted for this save are wiped and dropped from the editor. */
    private suspend fun onSaveFailed() {
        val gone = staged.toSet()
        staged.clear()
        importer.discard(gone)
        // An edited page whose new file is discarded goes back to the saved original it replaced.
        val replacedNow = replaced.toMap()
        replaced.clear()
        val added = gone.count { it !in replacedNow }
        _state.update {
            val (files, restoredIds) = filesAfterFailedSave(it.files, gone, replacedNow)
            removedExisting.removeAll(restoredIds)
            it.copy(
                isSaving = false,
                files = files,
                message = if (added <= 0) "Could not save" else "Could not save. Newly added files were discarded; add them again.",
            )
        }
    }

    override fun onCleared() {
        // Discard path: staged files that were never saved, and any scanner leftovers. The work must
        // outlive this ViewModel, so it cannot use viewModelScope.
        cleared = true
        val orphans = orphansOnClear(committed, saveInFlight, staged)
        CoroutineScope(Dispatchers.IO).launch {
            importer.discard(orphans)
            importer.sweepScannerCache()
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}

/**
 * Staged files to discard when the editor is cleared. Nothing while a save is in flight (its completion
 * decides: kept on commit, discarded otherwise) and nothing once committed.
 */
internal fun orphansOnClear(committed: Boolean, saveInFlight: Boolean, staged: Set<String>): Set<String> =
    if (committed || saveInFlight) emptySet() else staged.toSet()
