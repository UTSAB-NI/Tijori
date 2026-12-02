package com.mjolnir.tijori.domain.rules

import com.mjolnir.tijori.domain.model.CategoryField
import com.mjolnir.tijori.domain.model.FieldKind
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Rules for category fields and the values documents hold for them. */
object FieldRules {
    const val MAX_LABEL = 40
    const val MAX_VALUE = 200
    const val MAX_FIELDS_PER_CATEGORY = 12

    /** Trimmed label, or null when blank or longer than [MAX_LABEL]. */
    fun cleanLabel(raw: String): String? = raw.trim().takeIf { it.isNotEmpty() && it.length <= MAX_LABEL }

    /** Case-insensitive clash with another field's label in the same category. */
    fun isDuplicate(label: String, others: Collection<String>): Boolean =
        others.any { it.trim().equals(label.trim(), ignoreCase = true) }

    /** [ids] with [id] moved by [delta] places; null when it is absent or the move leaves the list. */
    fun moved(ids: List<String>, id: String, delta: Int): List<String>? {
        val from = ids.indexOf(id)
        val to = from + delta
        if (from < 0 || delta == 0 || to !in ids.indices) return null
        return ids.toMutableList().apply { add(to, removeAt(from)) }
    }

    /** A value ready to store: trimmed, capped, and for dates only a valid ISO date; blank means "no value". */
    fun cleanValue(kind: FieldKind, raw: String): String? {
        val v = raw.trim().take(MAX_VALUE)
        if (v.isEmpty()) return null
        return when (kind) {
            FieldKind.Date -> try { LocalDate.parse(v).toString() } catch (_: DateTimeParseException) { null }
            else -> v
        }
    }

    /**
     * The values of [raw] (field id to typed text) that may be stored for a document of [categoryFields]'s
     * category: only that category's fields, cleaned, blanks dropped.
     */
    fun storable(categoryFields: List<CategoryField>, raw: Map<String, String>): Map<String, String> =
        buildMap {
            categoryFields.forEach { f ->
                raw[f.id]?.let { text -> cleanValue(f.kind, text)?.let { put(f.id, it) } }
            }
        }
}
