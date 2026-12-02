package com.mjolnir.tijori.ui.entries.editor

import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.Person

/** Optional initial category and owner for a NEW entry (from the category/owner screens). Null = normal default. */
data class EditorPreset(
    val categoryId: String? = null,
    val ownerId: String? = null,
    val folderId: String? = null,
)

/** The category and owner a new entry starts with. */
data class InitialSelection(val ownerId: String, val categoryId: String)

/**
 * Preset owner/category win when they exist (a hidden or unknown category falls back to the default:
 * the fallback category, else the first visible one). The owner otherwise defaults to the last used,
 * then "Me", then the first person. [people] and [categories] must be non-empty.
 */
fun resolveInitialSelection(
    people: List<Person>,
    categories: List<Category>,
    lastOwnerId: String?,
    preset: EditorPreset,
): InitialSelection {
    val owner = people.firstOrNull { it.id == preset.ownerId }
        ?: people.firstOrNull { it.id == lastOwnerId }
        ?: people.firstOrNull { it.isMe }
        ?: people.first()
    val category = categories.firstOrNull { it.id == preset.categoryId && !it.hidden }
        ?: categories.firstOrNull { it.isFallback }
        ?: categories.first { !it.hidden }
    return InitialSelection(owner.id, category.id)
}
