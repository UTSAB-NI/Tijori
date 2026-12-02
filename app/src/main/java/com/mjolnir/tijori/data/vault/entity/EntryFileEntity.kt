package com.mjolnir.tijori.data.vault.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "entry_files",
    foreignKeys = [
        ForeignKey(
            entity = EntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["entryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("entryId")],
)
data class EntryFileEntity(
    /** The file id: names the vault file and is the AAD of its encryption. */
    @PrimaryKey val id: String,
    val entryId: String,
    val position: Int,
    val label: String?,
    val mimeType: String,
    val sizeBytes: Long,
    /** Epoch millis. */
    val createdAt: Long,
    val driveFileId: String?,
    val synced: Boolean,
)
