package com.mjolnir.tijori.ui.entries.shared

import androidx.compose.runtime.Immutable
import com.mjolnir.tijori.domain.model.EntrySummary
import com.mjolnir.tijori.domain.rules.DocumentNames
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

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
    /** "2 Jul 2027", or null without a document date. */
    val docDateLabel: String? = null,
    /** "₹1,250", or null without an amount. */
    val amountLabel: String? = null,
    /** First file (the thumbnail source) and its type; null ids mean no file. */
    val coverFileId: String? = null,
    val coverMimeType: String? = null,
    /** Number of files, for the "3 pages" badge. */
    val fileCount: Int = 1,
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
    docDateLabel = entry.docDate?.format(DOC_DATE_FORMAT),
    amountLabel = entry.amountMinor?.let { DocumentNames.format(it) },
    coverFileId = coverFileId,
    coverMimeType = coverMimeType,
    fileCount = fileCount,
)

private val DOC_DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
