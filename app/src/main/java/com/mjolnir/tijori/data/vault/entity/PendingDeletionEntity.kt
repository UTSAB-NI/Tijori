package com.mjolnir.tijori.data.vault.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A Drive file that still has to be deleted because its entry/file was deleted locally. */
@Entity(tableName = "pending_deletions")
data class PendingDeletionEntity(
    @PrimaryKey val driveFileId: String,
)
