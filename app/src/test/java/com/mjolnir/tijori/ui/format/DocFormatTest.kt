package com.mjolnir.tijori.ui.format

import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DocFormatTest {
    private val instant = Instant.parse("2026-01-02T03:04:05Z")
    private val utc = ZoneId.of("UTC")

    @Test
    fun fileSize() {
        val expected = listOf(
            -1L to "unknown size",
            0L to "0 B",
            1023L to "1023 B",
            1024L to "1 KB",
            1536L to "1 KB",
            1048576L to "1.0 MB",
            26214400L to "25.0 MB",
        )
        for ((bytes, text) in expected) {
            assertEquals("bytes=$bytes", text, formatFileSize(bytes, Locale.US))
        }
    }

    @Test
    fun date() {
        assertEquals("Jan 2, 2026", formatDate(instant, utc, Locale.US))
    }

    @Test
    fun dateTime() {
        val text = formatDateTime(instant, utc, Locale.US)
        assertTrue(text, text.contains("2026"))
        assertTrue(text, text.contains("Jan"))
    }
}
