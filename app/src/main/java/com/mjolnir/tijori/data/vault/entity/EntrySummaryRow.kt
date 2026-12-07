package com.mjolnir.tijori.data.vault.entity

import androidx.room.Embedded

/** Projection of an entry joined with its category, owner, folder and file aggregates. */
data class EntrySummaryRow(
    @Embedded val entry: EntryEntity,
    val categoryName: String,
    val categoryIconKey: String,
    val categoryColorKey: String,
    val ownerName: String,
    val folderName: String?,
    val fileCount: Int,
    val coverFileId: String?,
    val coverMimeType: String?,
)
