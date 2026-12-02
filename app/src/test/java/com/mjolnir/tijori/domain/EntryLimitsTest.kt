package com.mjolnir.tijori.domain

import com.mjolnir.tijori.domain.model.DraftFile
import com.mjolnir.tijori.domain.model.EntryValidationError
import com.mjolnir.tijori.domain.rules.EntryRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class EntryLimitsTest {
    private val mb = 1024L * 1024
    private fun files(n: Int, size: Long = 1) = (1..n).map { DraftFile("f$it", null, "image/jpeg", size) }

    @Test fun zeroFilesRejected() = assertEquals(EntryValidationError.TooFewFiles, EntryRules.validateFiles(files(0)))
    @Test fun twentyOneFilesRejected() = assertEquals(EntryValidationError.TooManyFiles, EntryRules.validateFiles(files(21)))
    @Test fun oneAndTwentyAccepted() {
        assertNull(EntryRules.validateFiles(files(1)))
        assertNull(EntryRules.validateFiles(files(20)))
    }
    @Test fun perFileLimit() {
        assertNull(EntryRules.validateFiles(files(1, 25 * mb)))
        assertEquals(EntryValidationError.FileTooLarge, EntryRules.validateFiles(files(1, 25 * mb + 1)))
    }
    @Test fun perEntryLimit() {
        assertNull(EntryRules.validateFiles(files(6, 25 * mb)))
        assertEquals(EntryValidationError.EntryTooLarge, EntryRules.validateFiles(files(6, 25 * mb) + files(1, 1)))
    }
}
