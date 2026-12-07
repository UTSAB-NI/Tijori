package com.mjolnir.tijori.data.vault.dao

/**
 * LIKE pattern for [query] (trimmed) to pass to [EntryDao.observeSummaries]; "" when blank.
 * `%`, `_` and `\` in the user's text match literally (the queries use ESCAPE '\').
 */
fun likePattern(query: String): String {
    val trimmed = query.trim()
    if (trimmed.isEmpty()) return ""
    val escaped = trimmed
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")
    return "%$escaped%"
}
