package com.mjolnir.tijori.data.vault.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A field a category asks for on its documents ("Licence number"). [kind] is a `FieldKind` name. */
@Entity(
    tableName = "category_fields",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("categoryId")],
)
data class CategoryFieldEntity(
    @PrimaryKey val id: String,
    val categoryId: String,
    val label: String,
    val kind: String,
    val sortOrder: Int,
)
