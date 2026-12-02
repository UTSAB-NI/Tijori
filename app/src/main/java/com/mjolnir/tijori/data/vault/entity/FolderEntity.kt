package com.mjolnir.tijori.data.vault.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val name: String,
    /** Epoch millis. */
    val createdAt: Long,
    @ColumnInfo(defaultValue = "''") val namePrefix: String = "",
    val reminderDay: Int? = null,
    /** Epoch month (year*12+month-1) of the last "add a document" reminder, to send one per month. */
    val lastReminderMonth: Int? = null,
)
