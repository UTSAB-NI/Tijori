package com.mjolnir.tijori.data.vault.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Dates are epoch days (`LocalDate.toEpochDay()`), timestamps are epoch millis. */
@Entity(
    tableName = "entries",
    foreignKeys = [
        ForeignKey(
            entity = PersonEntity::class,
            parentColumns = ["id"],
            childColumns = ["ownerId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = FolderEntity::class,
            parentColumns = ["id"],
            childColumns = ["folderId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index("ownerId"),
        Index("categoryId"),
        Index("folderId"),
        Index("expiryDay"),
    ],
)
data class EntryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val ownerId: String,
    val categoryId: String,
    val folderId: String?,
    val docDay: Long?,
    val expiryDay: Long?,
    val note: String,
    val pinned: Boolean,
    val archived: Boolean,
    val lastReminderThreshold: Int?,
    val createdAt: Long,
    val updatedAt: Long,
    val amountMinor: Long? = null,
)
