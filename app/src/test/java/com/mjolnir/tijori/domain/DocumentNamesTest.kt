package com.mjolnir.tijori.domain

import com.mjolnir.tijori.domain.rules.DocumentNames
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentNamesTest {
    private val day = LocalDate.of(2027, 7, 2)

    @Test fun nameIsPrefixPlusIsoDate() {
        assertEquals("Servicing invoice 2027-07-02", DocumentNames.generate("Servicing invoice", day, emptySet()))
    }

    @Test fun blankPrefixGivesNoName() {
        assertEquals("", DocumentNames.generate("  ", day, emptySet()))
    }

    @Test fun sameDayGetsCounter() {
        val taken = setOf("Servicing invoice 2027-07-02", "servicing invoice 2027-07-02 (2)")
        assertEquals("Servicing invoice 2027-07-02 (3)", DocumentNames.generate("Servicing invoice", day, taken))
    }

    @Test fun folderPrefixWinsOverCategoryPrefix() {
        assertEquals("Scooter", DocumentNames.effectivePrefix("Scooter", "Invoice"))
        assertEquals("Invoice", DocumentNames.effectivePrefix("", "Invoice"))
        assertEquals("Invoice", DocumentNames.effectivePrefix(null, " Invoice "))
        assertEquals("", DocumentNames.effectivePrefix(null, null))
    }

    @Test fun parsesPlainAndFormattedAmounts() {
        assertEquals(123_450L, DocumentNames.parseAmountMinor("1,234.50"))
        assertEquals(123_400L, DocumentNames.parseAmountMinor("1234"))
        assertEquals(45_050L, DocumentNames.parseAmountMinor("450.5"))
        assertEquals(0L, DocumentNames.parseAmountMinor("0"))
    }

    @Test fun rejectsBadAmounts() {
        assertNull(DocumentNames.parseAmountMinor(""))
        assertNull(DocumentNames.parseAmountMinor("abc"))
        assertNull(DocumentNames.parseAmountMinor("-5"))
        assertNull(DocumentNames.parseAmountMinor("1.234"))
        assertNull(DocumentNames.parseAmountMinor("1.2.3"))
        assertTrue(DocumentNames.isAmountInputValid(""))
        assertFalse(DocumentNames.isAmountInputValid("12x"))
    }

    @Test fun amountInputRoundTrips() {
        assertEquals("1234.5", DocumentNames.amountToInput(123_450))
        assertEquals("1234", DocumentNames.amountToInput(123_400))
        assertEquals("0.05", DocumentNames.amountToInput(5))
        assertEquals(123_450L, DocumentNames.parseAmountMinor(DocumentNames.amountToInput(123_450)))
    }

    @Test fun formatsInTheLocalesCurrency() {
        assertEquals("$1,234.50", DocumentNames.format(123_450, Locale.US))
        assertEquals("$1,234", DocumentNames.format(123_400, Locale.US))
    }

    @Test fun dateTokenPlacesTheDate() {
        assertEquals("Food 2027-07-02 lunch", DocumentNames.generate("Food {date} lunch", day, emptySet()))
        assertEquals("2027-07-02 Food", DocumentNames.generate("{DATE} Food", day, emptySet()))
        assertEquals("Food 2027-07-02 (2)", DocumentNames.generate("Food {date}", day, setOf("food 2027-07-02")))
    }
}
