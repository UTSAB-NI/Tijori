package com.mjolnir.tijori.data.vault.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val keepsOne: Boolean,
    val isDefault: Boolean,
    val isFallback: Boolean,
    val hidden: Boolean,
    val sortOrder: Int,
)
