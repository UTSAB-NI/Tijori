package com.mjolnir.tijori.ui.navigation

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

/**
 * Navigation 3 destinations are plain serializable objects ("keys").
 * The back stack is just a list of these keys that WE own.
 */
@Serializable
data object HomeRoute : NavKey

/** New entry; [categoryId] and [ownerId] optionally preset the editor (new entries only). */
@Serializable
data class AddRoute(
    val categoryId: String? = null,
    val ownerId: String? = null,
    val folderId: String? = null,
) : NavKey

/** The owner step of a category: who has documents in it. */
@Serializable
data class CategoryRoute(val categoryId: String) : NavKey

/** The category step of one person (Home's "People" view): which categories they have documents in. */
@Serializable
data class PersonRoute(val personId: String) : NavKey

/** The documents of one owner in one category. */
@Serializable
data class OwnerRoute(
    val categoryId: String,
    val ownerId: String,
    /** Set (folder id, or "__none") when drilling into one folder of a folder-grouped category. */
    val folderKey: String? = null,
) : NavKey

/** Two documents of one folder side by side. */
@Serializable
data class CompareRoute(val entryIdA: String, val entryIdB: String) : NavKey

@Serializable
data class EntryDetailRoute(val entryId: String) : NavKey

@Serializable
data class EditEntryRoute(val entryId: String) : NavKey

@Serializable
data object CategoriesRoute : NavKey

/** The fields (licence number, ...) one category asks for on its documents. */
@Serializable
data class CategoryFieldsRoute(val categoryId: String) : NavKey

@Serializable
data object PeopleRoute : NavKey

@Serializable
data object FoldersRoute : NavKey

@Serializable
data object AuthRoute : NavKey

@Serializable
data object SettingsRoute : NavKey

@Serializable
data object ChangePinRoute : NavKey
