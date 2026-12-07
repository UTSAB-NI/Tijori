package com.mjolnir.tijori.ui.entries.editor

import androidx.compose.runtime.Immutable
import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.DraftFile
import com.mjolnir.tijori.domain.model.EntryDraft
import com.mjolnir.tijori.domain.model.EntryValidationError
import com.mjolnir.tijori.domain.model.Folder
import com.mjolnir.tijori.domain.model.SaveResult
import com.mjolnir.tijori.domain.model.SupersedeDecision
import com.mjolnir.tijori.domain.rules.EntryLimits
import com.mjolnir.tijori.domain.rules.DocumentNames
import com.mjolnir.tijori.domain.rules.ParsedText
import com.mjolnir.tijori.domain.rules.Suggestion
import com.mjolnir.tijori.domain.rules.SuggestionTarget
import com.mjolnir.tijori.domain.rules.EntryRules
import com.mjolnir.tijori.domain.rules.FileLabels
import java.time.LocalDate

/** One file slot of the editor, in display order. [isNew] files are staged (encrypted, not yet saved). */
@Immutable
data class EditorFile(
    val fileId: String,
    val label: String?,
    val mimeType: String,
    val sizeBytes: Long,
    val isNew: Boolean,
)

/** The soft "keeps one current entry" offer waiting for the user's answer. */
@Immutable
data class SupersedeOffer(val existingCount: Int)

@Immutable
data class EntryEditorState(
    val isEditing: Boolean = false,
    val isLoading: Boolean = false,
    val title: String = "",
    /** True once the user typed in the title (or it came from an existing entry): the generated name stops following. */
    val titleEdited: Boolean = false,
    val ownerId: String? = null,
    val categoryId: String? = null,
    val folderId: String? = null,
    val docDay: Long? = null,
    val expiryDay: Long? = null,
    val note: String = "",
    /** Amount as typed; blank = none. */
    val amountText: String = "",
    /** Typed values by category field id (all categories' fields; only the selected category's are saved). */
    val fieldValues: Map<String, String> = emptyMap(),
    /** Name the app would give when [title] is left blank ("" when no prefix applies). */
    val autoTitle: String = "",
    val files: List<EditorFile> = emptyList(),
    /** Dates, amounts and numbers read from the added files (merged); suggestions are derived from it. */
    val ocr: ParsedText = ParsedText(),
    /** Files are being read right now. */
    val isReading: Boolean = false,
    /** The user closed the suggestions card; a newly read file shows it again. */
    val suggestionsHidden: Boolean = false,
    val isSaving: Boolean = false,
    val isImporting: Boolean = false,
    val message: String? = null,
    val supersedeOffer: SupersedeOffer? = null,
    val saved: Boolean = false,
) {
    val canSave: Boolean
        get() = !isLoading && !isSaving && !isImporting && ownerId != null && categoryId != null &&
            DocumentNames.isAmountInputValid(amountText) && validate(this) == null
}

/** Why an incoming file was not added. */
enum class FileRejection { NotSupported, TooLarge, TooMany, EntryTooLarge }

fun isSupportedMime(mimeType: String): Boolean =
    mimeType == "application/pdf" || mimeType.startsWith("image/")

/** Checks one incoming file against the files already in the editor; null means it can be added. */
fun rejectionFor(current: List<EditorFile>, mimeType: String, sizeBytes: Long): FileRejection? = when {
    !isSupportedMime(mimeType) -> FileRejection.NotSupported
    current.size >= EntryLimits.MAX_FILES -> FileRejection.TooMany
    sizeBytes > EntryLimits.MAX_FILE_BYTES -> FileRejection.TooLarge
    current.sumOf { it.sizeBytes } + sizeBytes.coerceAtLeast(0) > EntryLimits.MAX_ENTRY_BYTES ->
        FileRejection.EntryTooLarge
    else -> null
}

fun rejectionMessage(rejection: FileRejection): String = when (rejection) {
    FileRejection.NotSupported -> "Only PDF and image files are supported"
    FileRejection.TooLarge -> "A file is larger than 25 MB"
    FileRejection.TooMany -> "An entry can hold at most ${EntryLimits.MAX_FILES} files"
    FileRejection.EntryTooLarge -> "The files together are larger than 150 MB"
}

fun validationMessage(error: EntryValidationError): String = when (error) {
    EntryValidationError.TitleEmpty -> "Enter a title"
    EntryValidationError.TitleTooLong -> "The title is longer than ${EntryLimits.MAX_TITLE} characters"
    EntryValidationError.NoteTooLong -> "The note is longer than ${EntryLimits.MAX_NOTE} characters"
    EntryValidationError.TooFewFiles -> "Add at least one file"
    EntryValidationError.TooManyFiles -> "An entry can hold at most ${EntryLimits.MAX_FILES} files"
    EntryValidationError.FileTooLarge -> "A file is larger than 25 MB"
    EntryValidationError.EntryTooLarge -> "The files together are larger than 150 MB"
}

fun EditorFile.toDraftFile() = DraftFile(fileId, FileLabels.sanitize(label), mimeType, sizeBytes)

/** First validation problem of the editor content, or null when it can be saved. */
/**
 * The state after the suggested name became [auto]. While the user has not edited the title it follows the
 * suggestion (category, folder or date changed); once edited, only [EntryEditorState.autoTitle] moves.
 */
fun applyAutoTitle(state: EntryEditorState, auto: String): EntryEditorState =
    state.copy(autoTitle = auto, title = if (state.titleEdited) state.title else auto)

/** "Use automatic name": the title is the suggestion again and follows it from now on. */
fun useAutomaticName(state: EntryEditorState): EntryEditorState =
    state.copy(title = state.autoTitle, titleEdited = false)

enum class PrefixKind { Folder, Category }

/** Where the applied name prefix comes from. */
data class PrefixSource(val kind: PrefixKind, val name: String, val prefix: String)

/** The prefix in force: the folder's when it has one, else the category's, else null. */
fun prefixSource(folder: Folder?, category: Category?): PrefixSource? = when {
    folder != null && folder.namePrefix.isNotBlank() -> PrefixSource(PrefixKind.Folder, folder.name, folder.namePrefix)
    category != null && category.namePrefix.isNotBlank() ->
        PrefixSource(PrefixKind.Category, category.name, category.namePrefix)
    else -> null
}

/** The title that will be saved: what was typed, else the generated name. */
fun effectiveTitle(state: EntryEditorState): String = state.title.trim().ifEmpty { state.autoTitle }

fun validate(state: EntryEditorState): EntryValidationError? =
    EntryRules.validateTitle(effectiveTitle(state))
        ?: EntryRules.validateNote(state.note)
        ?: EntryRules.validateFiles(state.files.map { it.toDraftFile() })

fun toDraft(
    entryId: String?,
    state: EntryEditorState,
    ownerId: String,
    categoryId: String,
    pinned: Boolean,
    archived: Boolean,
    supersede: SupersedeDecision,
) = EntryDraft(
    id = entryId,
    title = effectiveTitle(state),
    ownerId = ownerId,
    categoryId = categoryId,
    folderId = state.folderId,
    docDate = state.docDay?.let(LocalDate::ofEpochDay),
    expiryDate = state.expiryDay?.let(LocalDate::ofEpochDay),
    note = state.note,
    pinned = pinned,
    archived = archived,
    files = state.files.map { it.toDraftFile() },
    supersede = supersede,
    amountMinor = DocumentNames.parseAmountMinor(state.amountText),
    fieldValues = state.fieldValues,
)

/** Appends [file]; the caller has already checked [rejectionFor]. */
fun addFile(files: List<EditorFile>, file: EditorFile): List<EditorFile> = files + file

fun removeFileAt(files: List<EditorFile>, index: Int): List<EditorFile> =
    if (index in files.indices) files.filterIndexed { i, _ -> i != index } else files

/** Moves the file at [from] by [delta] slots (-1 up, +1 down); out-of-range moves are ignored. */
fun moveFile(files: List<EditorFile>, from: Int, delta: Int): List<EditorFile> {
    val to = from + delta
    if (from !in files.indices || to !in files.indices) return files
    return files.toMutableList().apply { add(to, removeAt(from)) }
}

fun relabelFile(files: List<EditorFile>, index: Int, label: String?): List<EditorFile> =
    if (index in files.indices) {
        files.mapIndexed { i, f -> if (i == index) f.copy(label = label) else f }
    } else {
        files
    }

/** Folders already used in the selected category first (by name), then the others (by name). */
fun orderedFolders(folders: List<Folder>, usedInCategory: Set<String>): List<Folder> =
    folders.sortedWith(compareBy<Folder>({ it.id !in usedInCategory }, { it.name.lowercase() }))

/**
 * The file list after a failed save: staged files in [gone] are dropped, except that an edited page ([replaced]
 * maps its new file id to the saved file it replaced) goes back to that saved original in the same place.
 * Also returns the ids of the originals that were put back.
 */
fun filesAfterFailedSave(
    files: List<EditorFile>,
    gone: Set<String>,
    replaced: Map<String, EditorFile>,
): Pair<List<EditorFile>, Set<String>> {
    val restoredIds = mutableSetOf<String>()
    val out = files.mapNotNull { f ->
        when {
            f.fileId in replaced && f.fileId in gone -> replaced.getValue(f.fileId).also { restoredIds += it.fileId }
            f.fileId in gone -> null
            else -> f
        }
    }
    return out to restoredIds
}

/** Label choices for the file list: presets of the category plus nothing else (custom text is free-form). */
fun labelPresets(category: Category?, fileCount: Int): List<String> =
    category?.let { FileLabels.presets(it, fileCount) } ?: FileLabels.presets(OtherPresetCategory, fileCount)

private val OtherPresetCategory = Category(
    id = "", name = "", iconKey = "", colorKey = "", keepsOne = false,
    isDefault = false, isFallback = false, hidden = false, sortOrder = 0,
)

/** The soft rule is offered only for NEW entries; editing never shows it. */
fun supersedeOfferFor(isNew: Boolean, result: SaveResult): SupersedeOffer? =
    (result as? SaveResult.NeedsSupersedeOffer)?.takeIf { isNew }?.let { SupersedeOffer(it.existingEntryIds.size) }

/** Ask for notification permission only the first time an expiry date goes from unset to set. */
fun shouldRequestNotificationPermission(previousExpiryDay: Long?, newExpiryDay: Long?, alreadyAsked: Boolean): Boolean =
    !alreadyAsked && previousExpiryDay == null && newExpiryDay != null

/** True when the editor already holds the value [target] would write, so the suggestion is not offered again. */
fun isApplied(state: EntryEditorState, target: SuggestionTarget): Boolean = when (target) {
    is SuggestionTarget.DocDate -> state.docDay == target.date.toEpochDay()
    is SuggestionTarget.ExpiryDate -> state.expiryDay == target.date.toEpochDay()
    is SuggestionTarget.Amount -> DocumentNames.parseAmountMinor(state.amountText) == target.minor
    is SuggestionTarget.Field -> state.fieldValues[target.fieldId]?.trim() == target.value
}

/** The suggestions still worth showing: not hidden, not already applied. */
fun visibleSuggestions(state: EntryEditorState, all: List<Suggestion>): List<Suggestion> =
    if (state.suggestionsHidden) emptyList() else all.filterNot { isApplied(state, it.target) }
