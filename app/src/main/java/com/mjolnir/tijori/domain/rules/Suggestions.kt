package com.mjolnir.tijori.domain.rules

import com.mjolnir.tijori.domain.model.CategoryField
import com.mjolnir.tijori.domain.model.FieldKind
import java.time.LocalDate
import java.util.Locale

/** Where applying a suggestion writes. */
sealed interface SuggestionTarget {
    /** [bs] is the printed Bikram Sambat date when [date] was converted from one. */
    data class DocDate(val date: LocalDate, val bs: String? = null) : SuggestionTarget
    data class ExpiryDate(val date: LocalDate, val bs: String? = null) : SuggestionTarget
    data class Amount(val minor: Long) : SuggestionTarget

    /** [value] is typed text, or an ISO date for date fields. */
    data class Field(
        val fieldId: String,
        val label: String,
        val value: String,
        val isDate: Boolean,
        val bs: String? = null,
    ) : SuggestionTarget
}

/** One tap-to-apply value read from a document. */
data class Suggestion(val target: SuggestionTarget)

/** Turns parsed text into the few suggestions worth showing for a category's fields. */
object Suggestions {
    private const val MAX_TOTAL = 10

    fun build(parsed: ParsedText, fields: List<CategoryField>): List<Suggestion> {
        val out = LinkedHashSet<SuggestionTarget>()
        val byKind = parsed.dates.groupBy { it.kind }
        val documentDates = byKind[DateKind.Document].orEmpty().ifEmpty { byKind[DateKind.Other].orEmpty() }
        documentDates.distinctBy { it.date }.take(2).forEach { out += SuggestionTarget.DocDate(it.date, it.bs) }
        byKind[DateKind.Expiry].orEmpty().distinctBy { it.date }.take(2).forEach { out += SuggestionTarget.ExpiryDate(it.date, it.bs) }
        parsed.amounts.take(2).forEach { out += SuggestionTarget.Amount(it.minor) }

        val usedCodes = mutableSetOf<String>()
        fields.forEach { field ->
            when (field.kind) {
                FieldKind.Date -> {
                    val label = field.label.lowercase(Locale.ROOT)
                    val kind = when {
                        BIRTH.containsMatchIn(label) -> DateKind.Birth
                        EXPIRY.containsMatchIn(label) -> DateKind.Expiry
                        else -> DateKind.Document
                    }
                    parsed.dates.filter { it.kind == kind }.distinctBy { it.date }.take(1).forEach {
                        out += SuggestionTarget.Field(field.id, field.label, it.date.toString(), isDate = true, bs = it.bs)
                    }
                }
                FieldKind.Text, FieldKind.Number -> {
                    val fromLabel = labelledValueFor(field, parsed)
                    if (fromLabel != null) {
                        usedCodes += fromLabel
                        out += SuggestionTarget.Field(field.id, field.label, fromLabel, isDate = false)
                        return@forEach
                    }
                    val words = labelStems(field.label)
                    val labelled = parsed.codes.filter { c -> words.any { w -> c.context.contains(w) } }.take(2)
                    val picked = when {
                        labelled.isNotEmpty() -> labelled
                        field.kind == FieldKind.Number -> parsed.codes.filter { it.value !in usedCodes }.take(2)
                        else -> emptyList()
                    }
                    picked.forEach { c ->
                        usedCodes += c.value
                        out += SuggestionTarget.Field(field.id, field.label, c.value, isDate = false)
                    }
                }
            }
        }
        return out.take(MAX_TOTAL).map { Suggestion(it) }
    }

    /** Abbreviations printed on cards for a field: "D.L.No" for a licence number, "B.G" for blood group, ... */
    private val ALIASES: Map<String, List<String>> = mapOf(
        "licen" to listOf("dlno", "dl", "licno", "lno"),
        "blood" to listOf("bg", "bloodgroup", "bgroup"),
        "categ" to listOf("cat", "class"),
        "citiz" to listOf("cno", "ctzno", "cn"),
        "accou" to listOf("acno", "acc"),
        "polic" to listOf("polno", "pno"),
    )

    private val BLOOD_VALUE = Regex("""^(AB|A|B|O)\s*(\+|-|\+ve|-ve|positive|negative)?$""", RegexOption.IGNORE_CASE)

    /** Letters (Devanagari vowel signs included) of [s], lower-cased, without spaces, dots or digits. */
    private fun squash(s: String) = s.lowercase(Locale.ROOT).filter {
        it.isLetter() || Character.getType(it) == Character.NON_SPACING_MARK.toInt() ||
            Character.getType(it) == Character.COMBINING_SPACING_MARK.toInt()
    }

    /** Nepali words that name a field on a Devanagari card, matched anywhere in the printed label. */
    private val NEPALI_LABEL_WORDS: Map<String, List<String>> = mapOf(
        "citiz" to listOf("नागरिकता", "प्रमाणपत्र"),
        "licen" to listOf("अनुमतिपत्र", "लाइसेन्स"),
        "blood" to listOf("रक्त"),
    )

    /** The value of a printed "Label: value" line that names this field, by its words or a known abbreviation. */
    private fun labelledValueFor(field: CategoryField, parsed: ParsedText): String? {
        val stems = labelStems(field.label).ifEmpty { listOf(squash(field.label).take(5)) }.filter { it.isNotEmpty() }
        val aliases = stems.flatMap { ALIASES[it].orEmpty() }
        val isBlood = stems.any { it == "blood" }
        for (pair in parsed.pairs) {
            val label = squash(pair.label)
            if (label.isEmpty()) continue
            val nepali = stems.flatMap { NEPALI_LABEL_WORDS[it].orEmpty() }
            val matches = stems.any { label.contains(it) } || aliases.any { label == it } || nepali.any { label.contains(it) }
            if (!matches) continue
            val value = pair.value.trim()
            if (isBlood && !BLOOD_VALUE.matches(value)) continue
            if (value.length in 1..FieldRules.MAX_VALUE) return if (isBlood) value.uppercase(Locale.ROOT) else value
        }
        return null
    }

    /** Words of a field label reduced to 5-letter stems ("Licence number" -> "licen", "numbe"), ignoring short words. */
    private fun labelStems(label: String): List<String> =
        label.lowercase(Locale.ROOT).split(Regex("""[^a-z]+""")).filter { it.length >= 4 && it !in STOP }.map { it.take(5) }

    private val STOP = setOf("number", "code", "issued", "from", "name", "date", "authority", "office", "doctor", "hospital")
    private val BIRTH = Regex("""birth|dob""")
    private val EXPIRY = Regex("""expir|valid|renew|due""")
}
