package com.mjolnir.tijori.data.vault.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** Epoch millis. */
    val createdAt: Long,
)
