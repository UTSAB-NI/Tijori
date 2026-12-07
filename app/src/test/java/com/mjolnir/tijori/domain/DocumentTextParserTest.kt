package com.mjolnir.tijori.domain

import com.mjolnir.tijori.domain.model.CategoryField
import com.mjolnir.tijori.domain.model.FieldKind
import com.mjolnir.tijori.domain.rules.AmountHit
import com.mjolnir.tijori.domain.rules.DateHit
import com.mjolnir.tijori.domain.rules.DateKind
import com.mjolnir.tijori.domain.rules.DocumentTextParser
import com.mjolnir.tijori.domain.rules.ParsedText
import com.mjolnir.tijori.domain.rules.SuggestionTarget
import com.mjolnir.tijori.domain.rules.Suggestions
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentTextParserTest {
    private val today = LocalDate.of(2026, 12, 3)
    private fun parse(text: String) = DocumentTextParser.parse(text, today)
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    @Test fun numericDatesAreDayFirstUnlessTheNumbersSayOtherwise() {
        assertEquals(d(2027, 7, 2), parse("Date: 02/07/2027").dates.single().date)
        assertEquals(d(2027, 7, 13), parse("Date: 07/13/2027").dates.single().date)
        assertEquals(d(2027, 7, 2), parse("2027-07-02").dates.single().date)
        assertEquals(d(2027, 7, 2), parse("2.7.27").dates.single().date)
    }

    @Test fun writtenMonthsWork() {
        assertEquals(d(2027, 7, 2), parse("2 Jul 2027").dates.single().date)
        assertEquals(d(2027, 7, 2), parse("2nd July, 2027").dates.single().date)
        assertEquals(d(2027, 7, 2), parse("July 2, 2027").dates.single().date)
        assertEquals(d(2027, 9, 5), parse("5 Sept 2027").dates.single().date)
    }

    @Test fun impossibleOrOutOfRangeDatesAreIgnored() {
        assertTrue(parse("31/02/2027").dates.isEmpty())
        assertTrue(parse("01/01/1900").dates.isEmpty())
        assertTrue(parse("Marching 2 2027 is not a date").dates.isEmpty())
    }

    @Test fun keywordsClassifyDates() {
        val p = parse("Date of Issue: 02/07/2020\nValid until 01/07/2030\nDOB 15/08/1990\n05/05/2024")
        val kinds = p.dates.associate { it.date to it.kind }
        assertEquals(DateKind.Document, kinds[d(2020, 7, 2)])
        assertEquals(DateKind.Expiry, kinds[d(2030, 7, 1)])
        assertEquals(DateKind.Birth, kinds[d(1990, 8, 15)])
        assertEquals(DateKind.Other, kinds[d(2024, 5, 5)])
    }

    @Test fun aLoneDateTakesItsMeaningFromTheLineAbove() {
        val p = parse("Valid upto\n01/07/2031")
        assertEquals(DateKind.Expiry, p.dates.single().kind)
    }

    @Test fun datesFarInTheFutureWithoutAnyWordLookLikeExpiry() {
        assertEquals(DateKind.Expiry, parse("01/01/2031").dates.single().kind)
    }

    @Test fun totalsBeatOtherAmounts() {
        val p = parse("Oil change  Rs. 450.00\nParts  1,200.00\nGrand Total  1,850.00")
        assertEquals(AmountHit(185_000, true), p.amounts.first())
        assertTrue(p.amounts.any { it.minor == 45_000L })
    }

    @Test fun amountOnItsOwnLineUsesTheLabelAbove() {
        val p = parse("Total payable\n₹ 2,499.00")
        assertEquals(AmountHit(249_900, true), p.amounts.single())
    }

    @Test fun dateDigitsPhoneNumbersAndBareIntegersAreNotAmounts() {
        assertTrue(parse("Total visits 12\nInvoice no 4567").amounts.isEmpty())
        assertTrue(parse("Date 12/07/2026").amounts.isEmpty())
    }

    @Test fun findsLicenceLikeNumbersWithContext() {
        val p = parse("Driving Licence No. MH12 20110034567\nName: Asha")
        val code = p.codes.single()
        assertEquals("MH12 20110034567", code.value)
        assertTrue(code.context.contains("licence"))
    }

    @Test fun shortOrDigitlessWordsAreNotCodes() {
        assertTrue(parse("Name Asha Kumar\nClass LMV\nAB12").codes.isEmpty())
    }

    @Test fun nothingReadableGivesNothing() {
        assertTrue(parse("").isEmpty)
        assertTrue(parse("hello world").isEmpty)
    }

    @Test fun mergeKeepsStrongestAmountsAndDistinctDates() {
        val a = ParsedText(dates = listOf(DateHit(d(2027, 1, 1), DateKind.Expiry)), amounts = listOf(AmountHit(100, false)))
        val b = ParsedText(dates = listOf(DateHit(d(2027, 1, 1), DateKind.Expiry)), amounts = listOf(AmountHit(100, true), AmountHit(500, false)))
        val m = ParsedText.merge(listOf(a, b))
        assertEquals(1, m.dates.size)
        assertEquals(AmountHit(100, true), m.amounts.first())
        assertEquals(2, m.amounts.size)
    }

    // ---- suggestions ----

    private fun field(id: String, label: String, kind: FieldKind) = CategoryField(id, "c", label, kind, 0)

    @Test fun suggestionsMapDatesAmountsAndLabelledCodes() {
        val parsed = parse("Driving Licence No. MH12 20110034567\nDate of Issue: 02/07/2020\nValid until 01/07/2030")
        val fields = listOf(
            field("num", "Licence number", FieldKind.Number),
            field("until", "Valid until", FieldKind.Date),
        )
        val targets = Suggestions.build(parsed, fields).map { it.target }
        assertTrue(SuggestionTarget.DocDate(d(2020, 7, 2)) in targets)
        assertTrue(SuggestionTarget.ExpiryDate(d(2030, 7, 1)) in targets)
        assertTrue(targets.any { it is SuggestionTarget.Field && it.fieldId == "num" && it.value == "MH12 20110034567" })
        assertTrue(targets.any { it is SuggestionTarget.Field && it.fieldId == "until" && it.isDate && it.value == "2030-07-01" })
    }

    @Test fun unlabelledCodeOnlyGoesToANumberField() {
        val parsed = ParsedText(codes = listOf(com.mjolnir.tijori.domain.rules.CodeHit("AB123456", "")))
        val number = Suggestions.build(parsed, listOf(field("n", "ID number", FieldKind.Number)))
        assertEquals(1, number.size)
        val text = Suggestions.build(parsed, listOf(field("t", "Doctor or hospital", FieldKind.Text)))
        assertTrue(text.isEmpty())
    }

    @Test fun anAlreadyUsedCodeIsNotOfferedToASecondUnlabelledField() {
        val parsed = ParsedText(codes = listOf(com.mjolnir.tijori.domain.rules.CodeHit("AB123456", "")))
        val s = Suggestions.build(parsed, listOf(field("a", "ID number", FieldKind.Number), field("b", "Policy number", FieldKind.Number)))
        assertEquals(1, s.count { it.target is SuggestionTarget.Field })
        assertNull(s.firstOrNull { (it.target as? SuggestionTarget.Field)?.fieldId == "b" })
        assertFalse(s.isEmpty())
    }
}

class NepaliLicenceTest {
    private val today = LocalDate.of(2026, 12, 3)
    private fun parse(text: String) = DocumentTextParser.parse(text, today)
    private fun field(id: String, label: String, kind: FieldKind) = CategoryField(id, "cat_license", label, kind, 0)

    private val card = """
        Driving License
        D.L.No: 01-06-00123456
        Name: ASHA KUMARI
        D.O.B: 12-03-1990
        D.O.I: 05-04-2020
        D.O.E: 04-04-2030
        B.G: AB+
        Category: A
    """.trimIndent()

    private val fields = listOf(
        field("num", "Licence number", FieldKind.Number),
        field("bg", "Blood group", FieldKind.Text),
        field("cat", "Category", FieldKind.Text),
    )

    @Test fun datesAreClassifiedFromTheAbbreviations() {
        val kinds = parse(card).dates.associate { it.date to it.kind }
        assertEquals(DateKind.Birth, kinds[LocalDate.of(1990, 3, 12)])
        assertEquals(DateKind.Document, kinds[LocalDate.of(2020, 4, 5)])
        assertEquals(DateKind.Expiry, kinds[LocalDate.of(2030, 4, 4)])
    }

    @Test fun suggestionsFillTheLicenceFieldsFromTheirAbbreviations() {
        val targets = Suggestions.build(parse(card), fields).map { it.target }
        assertTrue(SuggestionTarget.DocDate(LocalDate.of(2020, 4, 5)) in targets)
        assertTrue(SuggestionTarget.ExpiryDate(LocalDate.of(2030, 4, 4)) in targets)
        fun valueOf(id: String) = targets.filterIsInstance<SuggestionTarget.Field>().firstOrNull { it.fieldId == id }?.value
        assertEquals("01-06-00123456", valueOf("num"))
        assertEquals("AB+", valueOf("bg"))
        assertEquals("A", valueOf("cat"))
    }

    @Test fun bloodGroupMustLookLikeOne() {
        val p = parse("B.G: Kathmandu")
        assertTrue(Suggestions.build(p, listOf(field("bg", "Blood group", FieldKind.Text))).isEmpty())
    }

    @Test fun bikramSambatIssueDateIsConvertedNotMisreadAsTheFuture() {
        val p = parse("D.O.I: 2078-05-12")
        val hit = p.dates.single()
        assertEquals(DateKind.Document, hit.kind)
        assertEquals(LocalDate.of(2021, 8, 28), hit.date)
        assertEquals("2078-05-12", hit.bs)
    }
}


class NepaliCitizenshipTest {
    private val today = LocalDate.of(2026, 12, 3)
    private fun parse(text: String) = DocumentTextParser.parse(text, today)
    private fun field(id: String, label: String, kind: FieldKind) = CategoryField(id, "cat_citizenship", label, kind, 0)
    private val fields = listOf(field("num", "Citizenship certificate number", FieldKind.Number))

    @Test fun devanagariDigitsAreReadLikeAsciiDigits() {
        assertEquals("55-01-71-01234", DocumentTextParser.normalizeDigits("\u096B\u096B-\u0966\u0967-\u096D\u0967-\u0966\u0967\u0968\u0969\u096A"))
    }

    @Test fun writtenNepaliDateIsConverted() {
        // "२०५५ साल असार २२ गते" = 2055 Ashar 22 BS = 6 Jul 1998
        val hit = parse("\u0968\u0966\u096B\u096B \u0938\u093E\u0932 \u0905\u0938\u093E\u0930 \u0968\u0968 \u0917\u0924\u0947").dates.single()
        assertEquals(LocalDate.of(1998, 7, 6), hit.date)
        assertEquals("2055-03-22", hit.bs)
    }

    @Test fun latinRomanisedNepaliDateIsConverted() {
        val hit = parse("Issued: 2075 Bhadra 6 gate").dates.single()
        assertEquals(LocalDate.of(2018, 8, 22), hit.date)
        assertEquals("2075-05-06", hit.bs)
    }

    @Test fun issueDateOnANepaliPageIsReadAsBsWhenTheAdReadingIsInTheFuture() {
        // "जारी मिति: 2055/03/22": as AD that is in the future, so only the BS reading (6 Jul 1998) is kept.
        val dates = parse("\u091C\u093E\u0930\u0940 \u092E\u093F\u0924\u093F: 2055/03/22").dates
        assertEquals(1, dates.size)
        assertEquals("2055-03-22", dates.single().bs)
        assertEquals(LocalDate.of(1998, 7, 6), dates.single().date)
        assertEquals(DateKind.Document, dates.single().kind)
    }

    @Test fun plainEnglishPageKeepsTwentyFiftyAsAd() {
        val dates = parse("Valid until 2050-03-22").dates
        assertEquals(LocalDate.of(2050, 3, 22), dates.single().date)
        assertNull(dates.single().bs)
    }

    @Test fun certificateNumberIsReadFromADevanagariLabel() {
        val text = "\u0928\u093E\u0917\u0930\u093F\u0915\u0924\u093E \u092A\u094D\u0930\u092E\u093E\u0923\u092A\u0924\u094D\u0930 \u0928\u0902.: \u096B\u096B-\u0966\u0967-\u096D\u0967-\u0966\u0967\u0968\u0969\u096A"
        val value = Suggestions.build(parse(text), fields).map { it.target }
            .filterIsInstance<SuggestionTarget.Field>().firstOrNull { it.fieldId == "num" }?.value
        assertEquals("55-01-71-01234", value)
    }

    @Test fun certificateNumberAlsoComesFromAnEnglishLabel() {
        val value = Suggestions.build(parse("Citizenship Certificate No.: 55-01-71-01234"), fields).map { it.target }
            .filterIsInstance<SuggestionTarget.Field>().firstOrNull { it.fieldId == "num" }?.value
        assertEquals("55-01-71-01234", value)
    }

    @Test fun issueDateSuggestionCarriesTheBsText() {
        val t = Suggestions.build(parse("Date of issue: 2075-05-06"), fields).map { it.target }
        val doc = t.filterIsInstance<SuggestionTarget.DocDate>().single()
        assertEquals(LocalDate.of(2018, 8, 22), doc.date)
        assertEquals("2075-05-06", doc.bs)
    }
}
