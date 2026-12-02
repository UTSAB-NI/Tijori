package com.mjolnir.tijori.domain

import com.mjolnir.tijori.domain.model.EntryValidationError
import com.mjolnir.tijori.domain.rules.EntryRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EntryRulesTest {
    @Test fun offersForNonArchivedSameOwner() =
        assertTrue(EntryRules.needsSupersedeOffer(true, "p1", listOf(entry("p1"))))
    @Test fun archivedOnlyDoesNotOffer() =
        assertFalse(EntryRules.needsSupersedeOffer(true, "p1", listOf(entry("p1", archived = true))))
    @Test fun otherOwnerDoesNotOffer() =
        assertFalse(EntryRules.needsSupersedeOffer(true, "p1", listOf(entry("p2"))))
    @Test fun keepsOneFalseDoesNotOffer() =
        assertFalse(EntryRules.needsSupersedeOffer(false, "p1", listOf(entry("p1"))))
    @Test fun editingNeverOffers() =
        assertFalse(EntryRules.needsSupersedeOffer(true, "p1", listOf(entry("p1")), isNew = false))
    @Test fun noExistingDoesNotOffer() =
        assertFalse(EntryRules.needsSupersedeOffer(true, "p1", emptyList()))

    @Test fun titleValidation() {
        assertEquals(EntryValidationError.TitleEmpty, EntryRules.validateTitle("  "))
        assertEquals(EntryValidationError.TitleTooLong, EntryRules.validateTitle("a".repeat(81)))
        assertNull(EntryRules.validateTitle("a".repeat(80)))
    }
    @Test fun noteValidation() {
        assertNull(EntryRules.validateNote("a".repeat(2000)))
        assertEquals(EntryValidationError.NoteTooLong, EntryRules.validateNote("a".repeat(2001)))
    }
}
