package com.mjolnir.tijori.domain

import com.mjolnir.tijori.domain.rules.BsCalendar
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BsCalendarTest {
    // Nepali New Year (Baisakh 1) on well-known Gregorian dates; they pin the month-length table across 80 years.
    private val newYears = mapOf(
        2000 to LocalDate.of(1943, 4, 14),
        2020 to LocalDate.of(1963, 4, 14),
        2050 to LocalDate.of(1993, 4, 13),
        2060 to LocalDate.of(2003, 4, 14),
        2070 to LocalDate.of(2013, 4, 14),
        2073 to LocalDate.of(2016, 4, 13),
        2075 to LocalDate.of(2018, 4, 14),
        2077 to LocalDate.of(2020, 4, 13),
        2078 to LocalDate.of(2021, 4, 14),
        2080 to LocalDate.of(2023, 4, 14),
        2081 to LocalDate.of(2024, 4, 13),
        2082 to LocalDate.of(2025, 4, 14),
        2083 to LocalDate.of(2026, 4, 14),
    )

    @Test fun newYearsMatchKnownDates() {
        newYears.forEach { (bs, ad) -> assertEquals("BS $bs", ad, BsCalendar.toGregorian(bs, 1, 1)) }
    }

    @Test fun midYearDateConverts() {
        // 2075 Baisakh 1 is 14 Apr 2018, so 2075 Baisakh 18 is 1 May 2018.
        assertEquals(LocalDate.of(2018, 5, 1), BsCalendar.toGregorian(2075, 1, 18))
    }

    @Test fun invalidBsDatesAreRejected() {
        assertNull(BsCalendar.toGregorian(1999, 1, 1))
        assertNull(BsCalendar.toGregorian(2091, 1, 1))
        assertNull(BsCalendar.toGregorian(2075, 13, 1))
        assertNull(BsCalendar.toGregorian(2075, 1, 0))
        assertNull(BsCalendar.toGregorian(2075, 1, 33))
    }

    @Test fun roundTripsEveryDayOfSomeYears() {
        for (year in listOf(2000, 2037, 2075, 2090)) {
            for (month in 1..12) for (day in 1..BsCalendar.daysInMonth(year, month)) {
                val ad = BsCalendar.toGregorian(year, month, day)!!
                assertEquals(Triple(year, month, day), BsCalendar.fromGregorian(ad))
            }
        }
    }

    @Test fun everyMonthLengthIsPlausible() {
        for (y in BsCalendar.MIN_YEAR..BsCalendar.MAX_YEAR) for (m in 1..12) {
            assertTrue("$y-$m", BsCalendar.daysInMonth(y, m) in 29..32)
        }
    }

    @Test fun consecutiveDaysStayConsecutive() {
        var prev = BsCalendar.toGregorian(2075, 12, BsCalendar.daysInMonth(2075, 12))!!
        assertEquals(prev.plusDays(1), BsCalendar.toGregorian(2076, 1, 1))
        prev = BsCalendar.toGregorian(2000, 1, 1)!!
        assertEquals(LocalDate.of(1943, 4, 14), prev)
    }
}
