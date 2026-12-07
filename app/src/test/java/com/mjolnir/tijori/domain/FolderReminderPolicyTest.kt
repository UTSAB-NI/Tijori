package com.mjolnir.tijori.domain

import com.mjolnir.tijori.domain.rules.FolderReminderPolicy
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderReminderPolicyTest {
    private val jul5 = LocalDate.of(2027, 7, 5)

    @Test fun dueOnAndAfterTheDayOncePerMonth() {
        assertFalse(FolderReminderPolicy.isDue(LocalDate.of(2027, 7, 4), 5, null))
        assertTrue(FolderReminderPolicy.isDue(jul5, 5, null))
        assertTrue(FolderReminderPolicy.isDue(LocalDate.of(2027, 7, 20), 5, null))
        assertFalse(FolderReminderPolicy.isDue(jul5, 5, FolderReminderPolicy.monthIndex(jul5)))
        assertTrue(FolderReminderPolicy.isDue(LocalDate.of(2027, 8, 5), 5, FolderReminderPolicy.monthIndex(jul5)))
    }

    @Test fun day31FallsBackToMonthEnd() {
        assertEquals(30, FolderReminderPolicy.effectiveDay(31, LocalDate.of(2027, 6, 1)))
        assertEquals(28, FolderReminderPolicy.effectiveDay(31, LocalDate.of(2027, 2, 1)))
        assertTrue(FolderReminderPolicy.isDue(LocalDate.of(2027, 6, 30), 31, null))
    }

    @Test fun monthIndexIsConsecutiveAcrossYears() {
        assertEquals(1, FolderReminderPolicy.monthIndex(LocalDate.of(2028, 1, 1)) - FolderReminderPolicy.monthIndex(LocalDate.of(2027, 12, 31)))
    }

    @Test fun settingAPassedDayWaitsForNextMonth() {
        assertEquals(FolderReminderPolicy.monthIndex(jul5), FolderReminderPolicy.markOnSave(jul5, 3))
        assertNull(FolderReminderPolicy.markOnSave(jul5, 20))
        assertNull(FolderReminderPolicy.markOnSave(jul5, null))
    }
}
