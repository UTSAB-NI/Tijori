package com.mjolnir.tijori.domain.model

data class Person(
    val id: String,
    val name: String,
    val isMe: Boolean,
    val sortOrder: Int,
)

sealed interface DeletePersonResult {
    data object Deleted : DeletePersonResult

    /** The person owns entries; offer "reassign all to ...". */
    data class HasEntries(val count: Int) : DeletePersonResult

    /** "Me" can never be deleted. */
    data object Protected : DeletePersonResult
}
