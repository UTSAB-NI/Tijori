package com.mjolnir.tijori.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LegacyDataCleanerTest {
    @Test
    fun cleansOnlyBelowCurrentGeneration() {
        assertTrue(LegacyDataCleaner.needsCleanup(0))
        assertTrue(LegacyDataCleaner.needsCleanup(1))
        assertFalse(LegacyDataCleaner.needsCleanup(LegacyDataCleaner.CURRENT_GENERATION))
        assertFalse(LegacyDataCleaner.needsCleanup(3))
    }
}
