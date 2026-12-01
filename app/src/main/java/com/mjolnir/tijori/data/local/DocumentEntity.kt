package com.mjolnir.tijori.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Database row. Kept separate from the domain model so the DB schema can change
 * (column types, names) without touching the UI. Primitives only: no converters needed.
 */
@Entity(
    tableName = "documents",
    indices = [Index("category"), Index("updatedAt")],
)
data class DocumentEntity(
    @PrimaryKey val id: String,
    val name: String,
    val category: String,        // DocCategory.name, safer than ordinal if the enum is reordered
    val filePath: String,
    val mimeType: String,
    val sizeBytes: Long,
    val createdAt: Long,         // epoch millis
    val updatedAt: Long,         // epoch millis
    val synced: Boolean,
    val driveFileId: String?,
)
