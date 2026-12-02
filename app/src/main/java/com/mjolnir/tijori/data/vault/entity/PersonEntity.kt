package com.mjolnir.tijori.data.vault.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "persons")
data class PersonEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isMe: Boolean,
    val sortOrder: Int,
    /** Epoch millis. */
    val createdAt: Long,
)
