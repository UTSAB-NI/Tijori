package com.mjolnir.tijori.reminders

import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ReminderTimingTest {
    private val utc = ZoneId.of("UTC")
    private fun at(h: Int, m: Int = 0) = ZonedDateTime.of(LocalDateTime.of(2026, 12, 2, h, m), utc)

    @Test fun beforeNine() = assertEquals(Duration.ofHours(1), nextRunDelay(at(8)))
    @Test fun exactlyNineIsTomorrow() = assertEquals(Duration.ofHours(24), nextRunDelay(at(9)))
    @Test fun lateEvening() = assertEquals(Duration.ofMinutes(570), nextRunDelay(at(23, 30)))

    @Test fun dstDayUsesWallClock() {
        val zone = ZoneId.of("Europe/Berlin")
        // 2026-03-29 spring forward at 02:00; 01:00 local -> 09:00 local is 7 real hours.
        val now = ZonedDateTime.of(LocalDateTime.of(2026, 3, 29, 1, 0), zone)
        assertEquals(Duration.ofHours(7), nextRunDelay(now))
        // 2026-03-28 10:00 -> 09:00 next day is 23 wall hours, 22 real hours across the jump.
        val before = ZonedDateTime.of(LocalDateTime.of(2026, 3, 28, 10, 0), zone)
        assertEquals(Duration.ofHours(22), nextRunDelay(before))
    }

    @Test fun summaryText() {
        assertEquals("1 document needs attention", ReminderNotifier.summaryText(1))
        assertEquals("3 documents need attention", ReminderNotifier.summaryText(3))
    }

    @Test fun summaryTextHasNoDetails() {
        val text = ReminderNotifier.summaryText(2)
        assertFalse(text.contains("Passport", ignoreCase = true))
        assertFalse(text.contains("Me"))
    }
}
