package com.mjolnir.tijori.domain.model

import java.time.Instant
import java.time.LocalDate

data class Entry(
    val id: String,
    val title: String,
    val ownerId: String,
    val categoryId: String,
    val folderId: String?,
    val docDate: LocalDate?,
    val expiryDate: LocalDate?,
    val note: String,
    val pinned: Boolean,
    val archived: Boolean,
    val lastReminderThreshold: Int?,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** Optional bill amount in minor units (paise/cents). */
    val amountMinor: Long? = null,
)

/** Read model for list/grid UI. */
data class EntrySummary(
    val entry: Entry,
    val categoryName: String,
    val categoryIconKey: String,
    val categoryColorKey: String,
    val ownerName: String,
    val folderName: String?,
    val fileCount: Int,
    val coverFileId: String?,
    val coverMimeType: String? = null,
)

data class EntryDetail(
    val summary: EntrySummary,
    val files: List<EntryFile>,
    /** The category's fields that this entry has a value for, in field order. */
    val fields: List<FieldValue> = emptyList(),
)

data class EntryFilter(
    val query: String = "",
    val ownerId: String? = null,
    val categoryId: String? = null,
    val folderId: String? = null,
    val archivedOnly: Boolean = false,
)

/** One file slot in an [EntryDraft], in display order. */
data class DraftFile(
    val fileId: String,
    val label: String?,
    val mimeType: String,
    val sizeBytes: Long,
)

/** User's answer to the "keeps one current entry" offer. */
enum class SupersedeDecision { Ask, ArchiveOld, KeepBoth }

/** Editor state submitted for create (id == null) or update. */
data class EntryDraft(
    val id: String?,
    val title: String,
    val ownerId: String,
    val categoryId: String,
    val folderId: String?,
    val docDate: LocalDate?,
    val expiryDate: LocalDate?,
    val note: String,
    val pinned: Boolean,
    val archived: Boolean,
    val files: List<DraftFile>,
    val supersede: SupersedeDecision = SupersedeDecision.Ask,
    val amountMinor: Long? = null,
    /** Typed values by category field id; only the saved category's fields are kept. */
    val fieldValues: Map<String, String> = emptyMap(),
)

enum class EntryValidationError {
    TitleEmpty,
    TitleTooLong,
    NoteTooLong,
    TooFewFiles,
    TooManyFiles,
    FileTooLarge,
    EntryTooLarge,
}

sealed interface SaveResult {
    data class Saved(val entryId: String) : SaveResult

    /** Soft rule: same owner already has these non-archived entries in a keepsOne category. */
    data class NeedsSupersedeOffer(val existingEntryIds: List<String>) : SaveResult

    data class Invalid(val error: EntryValidationError) : SaveResult
}
