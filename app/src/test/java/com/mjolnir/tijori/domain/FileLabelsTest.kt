package com.mjolnir.tijori.domain

import com.mjolnir.tijori.domain.rules.FileLabels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FileLabelsTest {
    @Test fun keepsOneOffersFrontBack() =
        assertEquals(listOf("Front", "Back"), FileLabels.presets(category(keepsOne = true), 3))
    @Test fun otherOffersPages() =
        assertEquals(listOf("Page 1", "Page 2", "Page 3"), FileLabels.presets(category(), 3))
    @Test fun otherWithZeroFilesOffersOnePage() =
        assertEquals(listOf("Page 1"), FileLabels.presets(category(), 0))
    @Test fun customTrimmed() = assertEquals("Front", FileLabels.sanitize("  Front  "))
    @Test fun customLimitedTo40() = assertEquals(40, FileLabels.sanitize("a".repeat(60))!!.length)
    @Test fun blankIsNull() = assertNull(FileLabels.sanitize("   "))
}
