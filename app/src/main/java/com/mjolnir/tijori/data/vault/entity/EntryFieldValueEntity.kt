package com.mjolnir.tijori.data.vault.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/** The value of one category field on one entry. Dates are ISO yyyy-MM-dd text. */
@Entity(
    tableName = "entry_field_values",
    primaryKeys = ["entryId", "fieldId"],
    foreignKeys = [
        ForeignKey(
            entity = EntryEntity::class,
            parentColumns = ["id"],
            childColumns = ["entryId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = CategoryFieldEntity::class,
            parentColumns = ["id"],
            childColumns = ["fieldId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("fieldId")],
)
data class EntryFieldValueEntity(
    val entryId: String,
    val fieldId: String,
    val value: String,
)
