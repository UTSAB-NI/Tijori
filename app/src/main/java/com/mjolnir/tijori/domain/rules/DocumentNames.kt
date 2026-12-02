package com.mjolnir.tijori.domain.rules

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.time.LocalDate
import java.util.Locale

/** Generated document names ("Servicing invoice 2027-07-02") and bill amounts. */
object DocumentNames {

    private const val DATE_TOKEN = "{date}"

    /** The prefix that applies: the folder's when set, else the category's. Blank when neither has one. */
    fun effectivePrefix(folderPrefix: String?, categoryPrefix: String?): String =
        folderPrefix?.trim().orEmpty().ifEmpty { categoryPrefix?.trim().orEmpty() }

    /**
     * "<prefix> <yyyy-MM-dd>" (or the prefix with its "{date}" replaced), or "" when [prefix] is blank. A name already in [existing] (case-insensitive)
     * gets " (2)", " (3)", ... so two bills of the same day stay distinguishable.
     */
    fun generate(prefix: String, date: LocalDate, existing: Collection<String>): String {
        val base = prefix.trim()
        if (base.isEmpty()) return ""
        val taken = existing.mapTo(HashSet()) { it.trim().lowercase() }
        // "{date}" says where the date goes; without it the date is appended.
        val first = if (base.contains(DATE_TOKEN, ignoreCase = true)) {
            base.replace(DATE_TOKEN, date.toString(), ignoreCase = true)
        } else {
            "$base $date"
        }
        if (first.lowercase() !in taken) return first
        var n = 2
        while ("$first ($n)".lowercase() in taken) n++
        return "$first ($n)"
    }

    /**
     * Parses user text like "1,234.50", "1234", "450.5" into minor units (cents/paise). Blank gives null.
     * Returns null too for anything else that is not a plain non-negative amount with at most 2 decimals.
     */
    fun parseAmountMinor(text: String): Long? {
        val cleaned = text.trim().replace(",", "").replace(" ", "")
        if (cleaned.isEmpty()) return null
        if (!Regex("""\d{1,12}(\.\d{1,2})?""").matches(cleaned)) return null
        return BigDecimal(cleaned).movePointRight(2).setScale(0, RoundingMode.UNNECESSARY).toLong()
            .takeIf { it in 0..MAX_AMOUNT_MINOR }
    }

    /** True for blank text (no amount) or text [parseAmountMinor] accepts. */
    fun isAmountInputValid(text: String): Boolean = text.isBlank() || parseAmountMinor(text) != null

    /** Plain editable text for [minor]: "1234" or "1234.5" or "1234.56". */
    fun amountToInput(minor: Long): String {
        val s = BigDecimal.valueOf(minor, 2).stripTrailingZeros()
        return if (s.scale() < 0) s.setScale(0).toPlainString() else s.toPlainString()
    }

    /** Currency text for [minor] in [locale]'s currency, e.g. "₹1,234.50". */
    fun format(minor: Long, locale: Locale = Locale.getDefault()): String {
        val nf = NumberFormat.getCurrencyInstance(locale)
        nf.maximumFractionDigits = if (minor % 100 == 0L) 0 else 2
        nf.minimumFractionDigits = nf.maximumFractionDigits
        return nf.format(BigDecimal.valueOf(minor, 2))
    }
}
