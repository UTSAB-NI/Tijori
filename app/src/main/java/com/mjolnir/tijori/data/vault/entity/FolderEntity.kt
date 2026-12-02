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
    /** Category-style icon and colour keys; blank means the default folder look. */
    @ColumnInfo(defaultValue = "''") val iconKey: String = "",
    @ColumnInfo(defaultValue = "''") val colorKey: String = "",
)
