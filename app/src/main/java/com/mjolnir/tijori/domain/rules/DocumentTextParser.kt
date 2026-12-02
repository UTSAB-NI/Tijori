package com.mjolnir.tijori.domain.rules

import java.math.BigDecimal
import java.time.DateTimeException
import java.time.LocalDate
import java.util.Locale

/** What a date found in a document is for, judged from the words around it. */
enum class DateKind { Document, Expiry, Birth, Other }

/** A date found in a document; [bs] is the printed Bikram Sambat date ("2075-05-12") when it was converted from one. */
data class DateHit(val date: LocalDate, val kind: DateKind, val bs: String? = null)

/** An amount in minor units; [strong] when a "total", "amount due" or similar label sits next to it. */
data class AmountHit(val minor: Long, val strong: Boolean)

/** A code-like token (licence, policy, account number) and the lower-case text just before it, for label matching. */
data class CodeHit(val value: String, val context: String)

/** A "Label: value" line ("B.G: AB", "D.L.No: 01-06-00123456", "Category: A"); [label] is lower case. */
data class LabelledValue(val label: String, val value: String)

data class ParsedText(
    val dates: List<DateHit> = emptyList(),
    val amounts: List<AmountHit> = emptyList(),
    val codes: List<CodeHit> = emptyList(),
    val pairs: List<LabelledValue> = emptyList(),
) {
    val isEmpty: Boolean get() = dates.isEmpty() && amounts.isEmpty() && codes.isEmpty() && pairs.isEmpty()

    companion object {
        /** The readings of several files as one: distinct dates and codes in order, amounts strongest and largest first. */
        fun merge(parts: List<ParsedText>): ParsedText {
            val amounts = LinkedHashMap<Long, Boolean>()
            parts.flatMap { it.amounts }.forEach { amounts[it.minor] = (amounts[it.minor] ?: false) || it.strong }
            return ParsedText(
                dates = parts.flatMap { it.dates }.distinct(),
                amounts = amounts.entries
                    .sortedWith(compareByDescending<Map.Entry<Long, Boolean>> { it.value }.thenByDescending { it.key })
                    .take(4).map { AmountHit(it.key, it.value) },
                codes = parts.flatMap { it.codes }.distinctBy { it.value }.take(8),
                pairs = parts.flatMap { it.pairs }.distinct().take(30),
            )
        }
    }
}

/**
 * Pulls dates, amounts and code-like numbers out of recognised text. Pure and conservative: it only reports
 * what looks like those things, classifies by nearby keywords, and never guesses a value into existence. Day-first
 * numeric dates (02/07/2027 is 2 July) are assumed unless the numbers say otherwise.
 */
object DocumentTextParser {
    private const val MAX_AMOUNTS = 4
    private const val MAX_CODES = 8

    private val MONTHS = listOf("jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec")

    private val EXPIRY_WORDS = Regex("""\b(expiry|expires|expiration|expire|exp|d\.?o\.?e|date\s*of\s*expiry|valid\s*(until|upto|up\s*to|till|thru|to)|validity|due\s*date|renew)\b""")
    private val DOCUMENT_WORDS = Regex("""\b(issue|issued|date\s*of\s*issue|d\.?o\.?i|invoice\s*date|bill\s*date|dated|date|issued\s*on|service\s*date|purchase)\b""")
    private val BIRTH_WORDS = Regex("""\b(birth|dob|d\.o\.b|born)\b""")
    // Nepali words: Devanagari has no reliable word boundaries here, so these match anywhere in the line.
    private val DOCUMENT_NP = Regex("जारी|मिति")
    private val EXPIRY_NP = Regex("म्याद|वैध|समाप्त")
    private val BIRTH_NP = Regex("जन्म")
    private val BS_MARK = Regex("""(?i)(?<![A-Za-z])(bs|b\.s)(?![A-Za-z])|विक्रम|वि\.\s*सं|बि\.\s*सं|साल|गते""")
    private val NEPALI_WRITTEN = Regex("""(\d{4})\s*(?:साल|sal|saal)?\s*([\p{L}\p{M}]{3,10})\s*(\d{1,2})\s*(?:गते|gate)?""")
    private val STRONG_AMOUNT_WORDS = Regex("""\b(grand\s*total|total|net\s*payable|amount\s*payable|amount\s*due|balance\s*due|payable|amount\s*paid|paid|balance)\b""")
    private val MONEY_WORDS = Regex("""\b(total|amount|net|payable|paid|due|balance|grand|subtotal|fee|fees|price|mrp|cost|charges|rs|inr|usd|eur|rupees)\b""")

    private val NUMERIC_DATE = Regex("""\b(\d{1,2})[/\-.](\d{1,2})[/\-.](\d{4}|\d{2})\b""")
    private val ISO_DATE = Regex("""\b(\d{4})[/\-.](\d{1,2})[/\-.](\d{1,2})\b""")
    private val DAY_MONTH_YEAR = Regex("""\b(\d{1,2})(?:st|nd|rd|th)?[\s\-.,]*([A-Za-z]{3,9})\.?[\s\-.,]*(\d{4}|\d{2})\b""")
    private val MONTH_DAY_YEAR = Regex("""\b([A-Za-z]{3,9})\.?\s+(\d{1,2})(?:st|nd|rd|th)?,?\s+(\d{4})\b""")

    private val MONEY = Regex("""(?:(?:rs\.?|inr|usd|eur|₹|\$|€)\s*)?(\d{1,3}(?:,\d{2,3})+(?:\.\d{1,2})?|\d+\.\d{1,2}|\d{2,9})""", RegexOption.IGNORE_CASE)
    private val CURRENCY_BEFORE = Regex("""(rs\.?|inr|usd|eur|₹|\$|€)\s*$""", RegexOption.IGNORE_CASE)

    fun parse(rawText: String, today: LocalDate): ParsedText {
        val text = normalizeDigits(rawText)
        val nepaliDoc = text.any { it in '\u0900'..'\u097F' }
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val dates = LinkedHashSet<DateHit>()
        val amounts = LinkedHashMap<Long, Boolean>()
        val codes = LinkedHashMap<String, CodeHit>()
        lines.forEachIndexed { i, line ->
            val previous = lines.getOrNull(i - 1).orEmpty()
            val (blanked, found) = extractDates(line, today, nepaliDoc)
            // The line above only lends its meaning to a lone date when it is a label, not another date line.
            val label = if (previous.isNotEmpty() && extractDates(previous, today, nepaliDoc).second.isNotEmpty()) "" else previous
            found.forEach { (date, bs) ->
                val kind = classifyDate(line, label, date, today)
                // A document or birth date cannot be far in the future (e.g. a Bikram Sambat year read as AD).
                if ((kind == DateKind.Document || kind == DateKind.Birth) && date.isAfter(today.plusYears(1))) return@forEach
                dates += DateHit(date, kind, bs)
            }
            collectAmounts(line, previous, blanked, amounts)
            collectCodes(blanked, previous, codes)
        }
        val orderedAmounts = amounts.entries
            .sortedWith(compareByDescending<Map.Entry<Long, Boolean>> { it.value }.thenByDescending { it.key })
            .take(MAX_AMOUNTS)
            .map { AmountHit(it.key, it.value) }
        return ParsedText(dates.toList(), orderedAmounts, codes.values.take(MAX_CODES), labelledValues(lines))
    }

    private val PAIR = Regex("""^\s*([\p{L}\p{M}][\p{L}\p{M}.\s]{0,23}?)\s*[:\-]\s*(\S.{0,60})$""")

    /** Lines shaped like "Label: value", the way licences and cards print their fields. */
    private fun labelledValues(lines: List<String>): List<LabelledValue> =
        lines.mapNotNull { line ->
            val m = PAIR.find(line) ?: return@mapNotNull null
            val label = m.groupValues[1].trim().lowercase(Locale.ROOT)
            val value = m.groupValues[2].trim().trimEnd('.', ',')
            if (label.length < 2 || value.isEmpty()) null else LabelledValue(label, value)
        }.distinct()

    /** Devanagari digits (०-९) as ASCII digits, so Nepali printing parses like any other. */
    internal fun normalizeDigits(text: String): String =
        if (text.none { it in '\u0966'..'\u096F' }) text
        else buildString(text.length) { text.forEach { c -> append(if (c in '\u0966'..'\u096F') '0' + (c - '\u0966') else c) } }

    private val NEPALI_MONTHS: List<List<String>> = listOf(
        listOf("बैशाख", "बैसाख", "baisakh", "baishakh", "baisak", "vaishakh"),
        listOf("जेठ", "जेष्ठ", "jestha", "jeth", "jyestha", "jesth"),
        listOf("असार", "आषाढ", "ashar", "asar", "asadh", "ashad"),
        listOf("श्रावण", "साउन", "shrawan", "srawan", "saun", "sawan"),
        listOf("भदौ", "भाद्र", "bhadra", "bhado", "bhadau"),
        listOf("असोज", "आश्विन", "asoj", "ashoj", "ashwin", "asuj"),
        listOf("कार्तिक", "कात्तिक", "kartik", "kattik", "kartick"),
        listOf("मंसिर", "मार्ग", "mangsir", "mangshir", "marga"),
        listOf("पौष", "पुष", "poush", "paush", "push"),
        listOf("माघ", "magh"),
        listOf("फाल्गुन", "फागुन", "falgun", "phalgun", "fagun"),
        listOf("चैत्र", "चैत", "chaitra", "chait"),
    )

    private fun nepaliMonth(word: String): Int? {
        val w = word.lowercase(Locale.ROOT)
        val index = NEPALI_MONTHS.indexOfFirst { names -> names.any { it == w } }
        return if (index < 0) null else index + 1
    }

    /** A date of a BS year ([BsCalendar.MIN_YEAR]..) as the Gregorian date plus the printed BS text. */
    private fun bsDate(year: Int, month: Int, day: Int): Pair<LocalDate, String>? =
        BsCalendar.toGregorian(year, month, day)?.let { it to "%04d-%02d-%02d".format(year, month, day) }

    /**
     * All dates in [line] (with the printed BS text when converted from Bikram Sambat) and the line with those
     * spans blanked, so their digits are not read as amounts or codes. A 4-digit year above what the Gregorian
     * range allows can only be BS; in a Nepali-script document (or next to a BS marker) a year that fits both
     * is offered in both readings.
     */
    private fun extractDates(line: String, today: LocalDate, nepaliDoc: Boolean): Pair<String, List<Pair<LocalDate, String?>>> {
        var work = line
        val out = mutableListOf<Pair<LocalDate, String?>>()
        val explicitBs = BS_MARK.containsMatchIn(line)
        fun blank(range: IntRange) {
            work = work.replaceRange(range, " ".repeat(range.last - range.first + 1))
        }
        /** Adds the readings of year/month/day: BS only when it cannot be AD or is marked, both when a Nepali document makes it ambiguous. */
        fun addReadings(year: Int, month: Int, day: Int, range: IntRange): Boolean {
            val ad = toDate(year, month, day, today)
            val bs = if (BsCalendar.isValidYear(year)) bsDate(year, month, day) else null
            // BS only when AD is impossible for the year, the line says BS, or a Nepali page has no valid AD reading.
            val bsOnly = bs != null && (explicitBs || year > today.year + 30 || (nepaliDoc && ad == null))
            val readings = when {
                bs != null && bsOnly -> listOf(bs.first to bs.second)
                ad != null && bs != null && nepaliDoc -> listOf(ad to null, bs.first to bs.second)
                ad != null -> listOf(ad to null)
                else -> emptyList()
            }
            if (readings.isEmpty()) return false
            out += readings
            blank(range)
            return true
        }
        // "२०७५ साल श्रावण ६ गते"
        for (m in NEPALI_WRITTEN.findAll(work).toList()) {
            val month = nepaliMonth(m.groupValues[2]) ?: continue
            val year = m.groupValues[1].toInt()
            bsDate(year, month, m.groupValues[3].toInt())?.let { out += it.first to it.second; blank(m.range) }
        }
        for (m in ISO_DATE.findAll(work).toList()) {
            addReadings(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt(), m.range)
        }
        for (m in MONTH_DAY_YEAR.findAll(work).toList()) {
            val month = monthNumber(m.groupValues[1]) ?: continue
            toDate(fullYear(m.groupValues[3], today), month, m.groupValues[2].toInt(), today)?.let { out += it to null; blank(m.range) }
        }
        for (m in DAY_MONTH_YEAR.findAll(work).toList()) {
            val month = monthNumber(m.groupValues[2]) ?: continue
            toDate(fullYear(m.groupValues[3], today), month, m.groupValues[1].toInt(), today)?.let { out += it to null; blank(m.range) }
        }
        for (m in NUMERIC_DATE.findAll(work).toList()) {
            val a = m.groupValues[1].toInt()
            val b = m.groupValues[2].toInt()
            val yearText = m.groupValues[3]
            val year = fullYear(yearText, today)
            // Day first, unless the second number cannot be a month.
            val (day, month) = if (b > 12 && a <= 12) b to a else a to b
            if (yearText.length == 4) addReadings(year, month, day, m.range)
            else toDate(year, month, day, today)?.let { out += it to null; blank(m.range) }
        }
        return work to out
    }

    private fun toDate(year: Int, month: Int, day: Int, today: LocalDate): LocalDate? = try {
        LocalDate.of(year, month, day).takeIf { it.year in 1950..(today.year + 30) }
    } catch (_: DateTimeException) {
        null
    }

    private fun fullYear(raw: String, today: LocalDate): Int {
        val y = raw.toInt()
        if (raw.length == 4) return y
        return if (y <= (today.year % 100) + 30) 2000 + y else 1900 + y
    }

    private fun monthNumber(word: String): Int? {
        val w = word.lowercase(Locale.ROOT)
        val index = MONTHS.indexOfFirst { w.startsWith(it) }
        if (index < 0) return null
        // "march" and "mar" are fine; "marching" is not a month.
        val full = listOf("january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december")[index]
        return if (w.length <= 4 || full.startsWith(w) || w == "sept") index + 1 else null
    }

    private fun classifyDate(line: String, previous: String, date: LocalDate, today: LocalDate): DateKind {
        val here = line.lowercase(Locale.ROOT)
        // A line that is only the date takes its meaning from the line above ("Valid until" / "02/07/2030").
        val context = if (here.length < 24) "$previous $here".lowercase(Locale.ROOT) else here
        return when {
            BIRTH_WORDS.containsMatchIn(context) || BIRTH_NP.containsMatchIn(context) -> DateKind.Birth
            EXPIRY_WORDS.containsMatchIn(context) || EXPIRY_NP.containsMatchIn(context) -> DateKind.Expiry
            DOCUMENT_WORDS.containsMatchIn(context) || DOCUMENT_NP.containsMatchIn(context) -> DateKind.Document
            else -> DateKind.Other
        }.let { if (it == DateKind.Other && date.isAfter(today.plusYears(1))) DateKind.Expiry else it }
    }

    private fun collectAmounts(line: String, previous: String, blanked: String, into: MutableMap<Long, Boolean>) {
        val lower = blanked.lowercase(Locale.ROOT)
        val prevLower = previous.lowercase(Locale.ROOT)
        val lineHasMoneyWord = MONEY_WORDS.containsMatchIn(lower) || lower.contains('₹') || lower.contains('$') || lower.contains('€')
        val onlyNumber = blanked.trim().matches(Regex("""[\p{Sc}A-Za-z.\s]{0,5}[\d,.]+"""))
        val prevIsMoney = onlyNumber && MONEY_WORDS.containsMatchIn(prevLower)
        if (!lineHasMoneyWord && !prevIsMoney) return
        val strong = STRONG_AMOUNT_WORDS.containsMatchIn(lower) || (prevIsMoney && STRONG_AMOUNT_WORDS.containsMatchIn(prevLower))
        for (m in MONEY.findAll(blanked)) {
            val raw = m.groupValues[1]
            val hasCurrency = CURRENCY_BEFORE.containsMatchIn(blanked.substring(0, m.range.first).takeLast(6)) ||
                m.value.firstOrNull()?.let { !it.isDigit() } == true
            // A bare integer is only an amount with a currency marker; plain decimals or grouped numbers are fine.
            if (!hasCurrency && !raw.contains('.') && !raw.contains(',')) continue
            val minor = toMinor(raw) ?: continue
            into[minor] = (into[minor] ?: false) || strong
        }
    }

    private fun toMinor(raw: String): Long? {
        val clean = raw.replace(",", "")
        val minor = runCatching { BigDecimal(clean).movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong() }.getOrNull()
        return minor?.takeIf { it in 1..MAX_AMOUNT_MINOR }
    }

    private fun collectCodes(blanked: String, previous: String, into: MutableMap<String, CodeHit>) {
        val words = blanked.split(Regex("""\s+""")).filter { it.isNotEmpty() }
        var i = 0
        while (i < words.size) {
            if (!isCodePart(words[i])) { i++; continue }
            var j = i
            val run = StringBuilder(words[i])
            while (j + 1 < words.size && isCodePart(words[j + 1]) && j - i < 2) {
                j++
                run.append(' ').append(words[j])
            }
            val value = run.toString().trim('-', '/', ':', '.', ',')
            val digits = value.count { it.isDigit() }
            if (value.length >= 7 && digits >= 5 && value.none { it == ':' }) {
                val before = words.take(i).joinToString(" ").lowercase(Locale.ROOT)
                val context = (if (before.length < 4) "$previous $before" else before).lowercase(Locale.ROOT)
                into.putIfAbsent(value, CodeHit(value, context))
            }
            i = j + 1
        }
    }

    private fun isCodePart(word: String): Boolean {
        val w = word.trim(',', ':', ';', '.')
        return w.length >= 2 && w.all { it.isLetterOrDigit() || it == '-' || it == '/' } && w.any { it.isDigit() }
    }
}
