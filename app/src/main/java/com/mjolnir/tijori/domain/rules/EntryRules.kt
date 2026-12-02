package com.mjolnir.tijori.domain.rules

import com.mjolnir.tijori.domain.model.DraftFile
import com.mjolnir.tijori.domain.model.Entry
import com.mjolnir.tijori.domain.model.EntryValidationError

object EntryLimits {
    const val MAX_TITLE = 80
    const val MAX_NOTE = 2000
    const val MIN_FILES = 1
    const val MAX_FILES = 20
    const val MAX_FILE_BYTES = 25L * 1024 * 1024
    const val MAX_ENTRY_BYTES = 150L * 1024 * 1024
}

object EntryRules {
    /**
     * Soft "keeps one current entry" rule: offered only for NEW entries, in a keepsOne category,
     * when the same owner already has a non-archived entry in it. [existing] are the entries
     * of that category.
     */
    fun needsSupersedeOffer(
        keepsOne: Boolean,
        ownerId: String,
        existing: List<Entry>,
        isNew: Boolean = true,
    ): Boolean = isNew && keepsOne && existing.any { it.ownerId == ownerId && !it.archived }

    fun validateTitle(title: String): EntryValidationError? = when {
        title.trim().isEmpty() -> EntryValidationError.TitleEmpty
        title.trim().length > EntryLimits.MAX_TITLE -> EntryValidationError.TitleTooLong
        else -> null
    }

    fun validateNote(note: String): EntryValidationError? =
        if (note.length > EntryLimits.MAX_NOTE) EntryValidationError.NoteTooLong else null

    fun validateFiles(files: List<DraftFile>): EntryValidationError? = when {
        files.size < EntryLimits.MIN_FILES -> EntryValidationError.TooFewFiles
        files.size > EntryLimits.MAX_FILES -> EntryValidationError.TooManyFiles
        files.any { it.sizeBytes > EntryLimits.MAX_FILE_BYTES } -> EntryValidationError.FileTooLarge
        files.sumOf { it.sizeBytes } > EntryLimits.MAX_ENTRY_BYTES -> EntryValidationError.EntryTooLarge
        else -> null
    }
}
