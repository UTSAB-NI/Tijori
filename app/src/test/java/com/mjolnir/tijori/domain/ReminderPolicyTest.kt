package com.mjolnir.tijori.domain

import com.mjolnir.tijori.domain.rules.ReminderPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class ReminderPolicyTest {
    private val today = LocalDate.of(2026, 12, 2)
    private fun daysLeft(expiry: String) = ChronoUnit.DAYS.between(today, LocalDate.parse(expiry))

    @Test fun thresholdsAreFixed() = assertEquals(listOf(30, 7, 0), ReminderPolicy.thresholds)
    @Test fun thirtyDaysFirstTime() {
        assertEquals(30L, daysLeft("2027-01-01"))
        assertEquals(30, ReminderPolicy.nextThreshold(30, null))
    }
    @Test fun thirtyDaysAgainNoRepeat() = assertNull(ReminderPolicy.nextThreshold(30, 30))
    @Test fun sevenAfterThirty() = assertEquals(7, ReminderPolicy.nextThreshold(7, 30))
    @Test fun sixDaysAfterSevenNoRepeat() = assertNull(ReminderPolicy.nextThreshold(6, 7))
    @Test fun eightDaysMapsTo30() = assertEquals(30, ReminderPolicy.nextThreshold(8, null))
    @Test fun zeroDays() = assertEquals(0, ReminderPolicy.nextThreshold(0, 7))
    @Test fun expiredAfterSeven() = assertEquals(0, ReminderPolicy.nextThreshold(-5, 7))
    @Test fun expiredAfterZeroNone() = assertNull(ReminderPolicy.nextThreshold(-5, 0))
    @Test fun thirtyOneNone() = assertNull(ReminderPolicy.nextThreshold(31, null))
    @Test fun expiryChangedResetsAndRenotifies() {
        assertNull(ReminderPolicy.nextThreshold(30, 30))
        assertEquals(30, ReminderPolicy.nextThreshold(30, null))
    }
}
