package com.mjolnir.tijori.domain

import com.mjolnir.tijori.domain.rules.NameCheck
import com.mjolnir.tijori.domain.rules.NameRules
import org.junit.Assert.assertEquals
import org.junit.Test

class NameRulesTest {
    @Test fun trims() = assertEquals(NameCheck.Valid("Scooter"), NameRules.validate("  Scooter ", emptyList()))
    @Test fun rejectsEmpty() = assertEquals(NameCheck.Empty, NameRules.validate("   ", emptyList()))
    @Test fun rejectsTooLong() = assertEquals(NameCheck.TooLong, NameRules.validate("a".repeat(41), emptyList()))
    @Test fun acceptsMaxLength() = assertEquals(NameCheck.Valid("a".repeat(40)), NameRules.validate("a".repeat(40), emptyList()))
    @Test fun caseInsensitiveDuplicate() =
        assertEquals(NameCheck.Duplicate, NameRules.validate("license", listOf("License")))
    @Test fun renamingToOwnNameIsAllowed() =
        assertEquals(NameCheck.Valid("License"), NameRules.validate("License", listOf("License"), ignoring = "License"))
}
