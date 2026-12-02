package com.mjolnir.tijori.ui.entries

import com.mjolnir.tijori.ui.entries.shared.ExpiryTone
import com.mjolnir.tijori.ui.entries.shared.expiryLabel
import com.mjolnir.tijori.ui.entries.shared.expiryTone
import java.time.LocalDate
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull

class ExpiryFormatTest {
    private val today = LocalDate.of(2026, 12, 2)

    @Test
    fun labels() {
        assertEquals("Expires today", expiryLabel(today, today))
        assertEquals("Expires tomorrow", expiryLabel(today, today.plusDays(1)))
        assertEquals("Expires in 7 days", expiryLabel(today, today.plusDays(7)))
        assertEquals("Expired yesterday", expiryLabel(today, today.minusDays(1)))
        assertEquals("Expired 12 days ago", expiryLabel(today, today.minusDays(12)))
        assertNull(expiryLabel(today, null))
    }

    @Test
    fun tones() {
        assertEquals(ExpiryTone.Soon, expiryTone(today, today))
        assertEquals(ExpiryTone.Soon, expiryTone(today, today.plusDays(30)))
        assertEquals(ExpiryTone.None, expiryTone(today, today.plusDays(31)))
        assertEquals(ExpiryTone.Expired, expiryTone(today, today.minusDays(1)))
        assertEquals(ExpiryTone.None, expiryTone(today, null))
    }
}
