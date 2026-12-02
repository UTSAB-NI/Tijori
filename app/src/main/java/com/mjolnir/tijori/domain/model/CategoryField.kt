package com.mjolnir.tijori.domain.model

enum class FieldKind {
    Text,

    /** Digits and letters of a number (licence no., policy no.): numeric-friendly keyboard, stored as text. */
    Number,

    /** A calendar date, stored as ISO yyyy-MM-dd. */
    Date,
    ;

    companion object {
        fun parse(name: String?): FieldKind = entries.firstOrNull { it.name == name } ?: Text
    }
}

/** A field that a category asks for on its documents. */
data class CategoryField(
    val id: String,
    val categoryId: String,
    val label: String,
    val kind: FieldKind,
    val sortOrder: Int,
)

/** A [field] with the [value] a document holds for it. */
data class FieldValue(val field: CategoryField, val value: String)
