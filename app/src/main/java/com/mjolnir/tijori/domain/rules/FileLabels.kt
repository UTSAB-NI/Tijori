package com.mjolnir.tijori.domain.rules

import com.mjolnir.tijori.domain.model.Category

object FileLabels {
    const val MAX_LENGTH = 40

    /** Identity-style (keepsOne) categories offer Front/Back; others offer "Page 1..n". */
    fun presets(category: Category, fileCount: Int): List<String> =
        if (category.keepsOne) {
            listOf("Front", "Back")
        } else {
            (1..fileCount.coerceAtLeast(1)).map { "Page $it" }
        }

    /** Trims and limits custom text; blank becomes null (no label). */
    fun sanitize(raw: String?): String? =
        raw?.trim()?.take(MAX_LENGTH)?.trim()?.takeIf { it.isNotEmpty() }
}
