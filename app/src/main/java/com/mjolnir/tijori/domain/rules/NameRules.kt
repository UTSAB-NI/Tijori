package com.mjolnir.tijori.domain.rules

sealed interface NameCheck {
    data class Valid(val name: String) : NameCheck
    data object Empty : NameCheck
    data object TooLong : NameCheck
    data object Duplicate : NameCheck
}

object NameRules {
    const val MAX_LENGTH = 40

    /**
     * Trims [raw] and checks it against [existing] names of the same kind
     * (case-insensitive). Pass the entity's own current name as [ignoring] when renaming.
     */
    fun validate(raw: String, existing: Collection<String>, ignoring: String? = null): NameCheck {
        val name = raw.trim()
        return when {
            name.isEmpty() -> NameCheck.Empty
            name.length > MAX_LENGTH -> NameCheck.TooLong
            existing.any { it.trim().equals(name, ignoreCase = true) && !it.equals(ignoring, ignoreCase = true) } ->
                NameCheck.Duplicate
            else -> NameCheck.Valid(name)
        }
    }
}
