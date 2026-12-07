package com.mjolnir.tijori.domain.model

data class Folder(
    val id: String,
    val name: String,
    /** Overrides the category's name prefix for documents in this folder; blank = use the category's. */
    val namePrefix: String = "",
    /** Day of month (1..31) on which to remind to add a document, or null for no reminder. */
    val reminderDay: Int? = null,
    /** Icon and colour keys like a category's; blank means the default folder look. */
    val iconKey: String = "",
    val colorKey: String = "",
)
