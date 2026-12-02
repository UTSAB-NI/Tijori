package com.mjolnir.tijori.ui.entries.shared

import androidx.compose.runtime.Immutable
import com.mjolnir.tijori.domain.model.EntrySummary
import java.time.LocalDate

/** "1 document" / "3 documents": [count] with [noun] pluralised by an "s". */
fun countLabel(count: Int, noun: String): String = if (count == 1) "1 $noun" else "$count ${noun}s"

/** Everything a text-only entry row renders, pre-formatted so composition does no formatting. */
@Immutable
data class EntryRowUi(
    val id: String,
    val title: String,
    val categoryName: String,
    val ownerName: String,
    val folderName: String?,
    /** "1 file" / "2 files". */
    val fileCountLabel: String,
    val pinned: Boolean,
    val expiryLabel: String?,
    val expiryTone: ExpiryTone,
)

fun EntrySummary.toRowUi(today: LocalDate): EntryRowUi = EntryRowUi(
    id = entry.id,
    title = entry.title,
    categoryName = categoryName,
    ownerName = ownerName,
    folderName = folderName,
    fileCountLabel = countLabel(fileCount, "file"),
    pinned = entry.pinned,
    expiryLabel = expiryLabel(today, entry.expiryDate),
    expiryTone = expiryTone(today, entry.expiryDate),
)
