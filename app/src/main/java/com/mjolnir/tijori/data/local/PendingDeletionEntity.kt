package com.mjolnir.tijori.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

/** A Drive file that still has to be deleted because its document was deleted locally. */
@Entity(tableName = "pending_deletions")
data class PendingDeletionEntity(
    @PrimaryKey val driveFileId: String,
)
